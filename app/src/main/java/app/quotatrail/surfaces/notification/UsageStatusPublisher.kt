package app.quotatrail.surfaces.notification

import app.quotatrail.storage.currency.ExchangeRateReader
import app.quotatrail.domain.currency.CurrencyPreferenceReader
import app.quotatrail.domain.currency.CurrencyPreferences
import app.quotatrail.domain.currency.ExchangeRates
import app.quotatrail.domain.currency.withConvertedBalance
import app.quotatrail.domain.model.LocalAccountId
import app.quotatrail.domain.model.ProviderId
import app.quotatrail.domain.model.QuotaWindowId
import app.quotatrail.domain.quota.CurrentQuotaState
import app.quotatrail.domain.quota.CurrentQuotaStatus
import app.quotatrail.domain.settings.NotificationPreferenceReader
import app.quotatrail.sync.CurrentQuotaStatePublisher
import java.time.Clock
import java.time.Duration
import java.time.Instant

class UsageStatusPublisher(
    private val notificationSink: NotificationSink,
    private val alertStateStore: NotificationAlertStateStore,
    private val optionsReader: NotificationRequestOptionsReader,
    private val alertThresholdsReader: AlertThresholdsReader,
    private val orchestrator: NotificationCoordinator = NotificationCoordinator(),
    private val alertPolicy: AlertPolicy = AlertPolicy(),
    private val alertWindowPreferenceReader: QuotaAlertWindowPreferenceReader =
        PrimaryQuotaAlertWindowPreferenceReader,
    private val statusNotificationStatesLoader: StatusNotificationStatesLoader =
        PassthroughStatusNotificationStatesLoader,
    private val accountErrorEventReader: AccountErrorEventReader = NoopAccountErrorEventReader,
    private val clock: Clock,
    private val currencyPreferenceReader: CurrencyPreferenceReader = NoopCurrencyPreferenceReader,
    private val exchangeRateReader: ExchangeRateReader = NoopExchangeRateReader,
    private val signInExpiryReader: SignInExpiryReader = NoopSignInExpiryReader,
) : CurrentQuotaStatePublisher {
    override suspend fun publish(state: CurrentQuotaState) {
        val now = clock.instant()
        val options = optionsReader.currentOptions()
        if (!options.notificationPermissionAvailable || !options.statusNotificationEnabled) {
            notificationSink.cancel(NotificationCoordinator.STATUS_NOTIFICATION_ID)
        }
        val thresholds = alertThresholdsReader.currentThresholds()
        val convertedState = run {
            val currency = currencyPreferenceReader.currencyPreferences()
            val rates = exchangeRateReader.currentRates()
            if (rates != null && state.snapshot != null) {
                state.copy(
                    snapshot = state.snapshot.copy(
                        windows = state.snapshot.windows.map {
                            it.withConvertedBalance(currency.targetCurrency, rates)
                        },
                    ),
                    primaryWindow = state.primaryWindow
                        ?.withConvertedBalance(currency.targetCurrency, rates),
                )
            } else {
                state
            }
        }
        val alertEvents = if (options.notificationPermissionAvailable && options.quotaAlertsEnabled) {
            alertPolicy.evaluate(
                state = convertedState,
                thresholds = thresholds,
                enabledWindowIds = alertWindowPreferenceReader.enabledWindowIds(convertedState),
            )
                // One alert per level per window cycle, and at most one alert per window per hour:
                // an escalation inside the hour waits for a later refresh instead of piling up.
                .filterNot { alertStateStore.hasNotified(it.key) }
                .filter { event -> isOutsideCooldown(event.key, now) }
        } else {
            emptyList()
        }
        val statusStates = if (options.notificationPermissionAvailable && options.statusNotificationEnabled) {
            statusNotificationStatesLoader.loadStatusNotificationStates(refreshedState = state)
        } else {
            listOf(state)
        }
        val hasStatusAccount = statusStates.any { it.account != null }
        if (!hasStatusAccount) {
            notificationSink.cancel(NotificationCoordinator.STATUS_NOTIFICATION_ID)
        }
        val statusRequests = orchestrator.buildRequests(
            state = statusStates.firstOrNull() ?: state,
            statusStates = statusStates,
            options = options.copy(
                quotaAlertsEnabled = false,
                accountErrorsEnabled = false,
                statusNotificationEnabled = options.statusNotificationEnabled && hasStatusAccount,
            ),
        )
        val alertRequests = alertEvents.mapNotNull { event ->
            val request = orchestrator.buildRequests(
                state = state,
                alertEvents = listOf(event),
                options = options.copy(
                    statusNotificationEnabled = false,
                    accountErrorsEnabled = false,
                ),
            ).firstOrNull { it.channelId == NotificationChannels.QUOTA_ALERTS_CHANNEL_ID }
            request?.let { it to event }
        }
        val accountErrorEvent = if (options.notificationPermissionAvailable && options.accountErrorsEnabled) {
            accountErrorEventReader.accountErrorEvent(state)
        } else {
            null
        }
        val accountErrorRequests = orchestrator.buildRequests(
            state = state,
            options = options.copy(
                statusNotificationEnabled = false,
                quotaAlertsEnabled = false,
            ),
            accountErrorEvent = accountErrorEvent,
        )
        val accountErrorKey = state.account?.let { account ->
            AlertDedupeKey(account.providerId, account.localAccountId, ACCOUNT_ERROR_WINDOW_ID, resetAt = null, threshold = 0.0)
        }
        // An unresolved error is reported once and then re-reported at most once a day, instead of
        // on every refresh. A successful refresh ends the episode so the next error alerts at once.
        val postAccountError = accountErrorRequests.isNotEmpty() && accountErrorKey != null &&
            alertStateStore.lastNotifiedAt(accountErrorKey.providerId, accountErrorKey.localAccountId, ACCOUNT_ERROR_WINDOW_ID)
                ?.let { last -> !last.isAfter(now.minus(ACCOUNT_ERROR_REMINDER_INTERVAL)) } != false
        if (accountErrorKey != null && state.status == CurrentQuotaStatus.Fresh) {
            alertStateStore.clear(accountErrorKey.providerId, accountErrorKey.localAccountId, ACCOUNT_ERROR_WINDOW_ID)
        }
        val signInExpiry = signInExpiryEvent(state, options, now)

        statusRequests.forEach(notificationSink::post)

        if (options.notificationPermissionAvailable && options.quotaAlertsEnabled) {
            alertRequests.forEach { (request, event) ->
                notificationSink.post(request)
                alertStateStore.markNotified(event = event, notifiedAt = now)
            }
        }
        if (postAccountError) {
            accountErrorRequests.forEach(notificationSink::post)
            accountErrorKey?.let { alertStateStore.markNotified(it, now) }
        }
        signInExpiry?.let { (request, key) ->
            notificationSink.post(request)
            alertStateStore.markNotified(key, now)
        }
    }

    private suspend fun isOutsideCooldown(key: AlertDedupeKey, now: Instant): Boolean {
        val last = alertStateStore.lastNotifiedAt(key.providerId, key.localAccountId, key.windowId)
            ?: return true
        return !last.isAfter(now.minus(QUOTA_ALERT_COOLDOWN))
    }

    /** Warns once per sign-in, a few days before a provider's fixed sign-in lifetime runs out. */
    private suspend fun signInExpiryEvent(
        state: CurrentQuotaState,
        options: NotificationRequestOptions,
        now: Instant,
    ): Pair<NotificationRequest, AlertDedupeKey>? {
        if (!options.notificationPermissionAvailable || !options.accountErrorsEnabled) return null
        if (state.status == CurrentQuotaStatus.AuthRequired) return null
        val account = state.account ?: return null
        val expiresAt = signInExpiryReader.signInExpiresAt(state) ?: return null
        if (now.isBefore(expiresAt.minus(SIGN_IN_EXPIRY_WARNING_LEAD))) return null
        val key = AlertDedupeKey(account.providerId, account.localAccountId, SIGN_IN_EXPIRY_WINDOW_ID, expiresAt, 0.0)
        if (alertStateStore.hasNotified(key)) return null
        return orchestrator.signInExpiryRequest(state, expiresAt, now)?.let { it to key }
    }

    companion object {
        val QUOTA_ALERT_COOLDOWN: Duration = Duration.ofHours(1)
        val ACCOUNT_ERROR_REMINDER_INTERVAL: Duration = Duration.ofHours(24)
        val SIGN_IN_EXPIRY_WARNING_LEAD: Duration = Duration.ofDays(3)
        private val ACCOUNT_ERROR_WINDOW_ID = QuotaWindowId("account_error")
        private val SIGN_IN_EXPIRY_WINDOW_ID = QuotaWindowId("sign_in_expiry")
    }
}

/** Estimated end of an account's current sign-in, for providers whose sign-ins expire (Claude). */
fun interface SignInExpiryReader {
    suspend fun signInExpiresAt(state: CurrentQuotaState): Instant?
}

object NoopSignInExpiryReader : SignInExpiryReader {
    override suspend fun signInExpiresAt(state: CurrentQuotaState): Instant? = null
}

fun interface NotificationSink {
    fun post(request: NotificationRequest)

    fun cancel(notificationId: Int) = Unit
}

fun interface NotificationRequestOptionsReader {
    suspend fun currentOptions(): NotificationRequestOptions
}

class StaticNotificationRequestOptionsReader(
    private val options: NotificationRequestOptions,
) : NotificationRequestOptionsReader {
    override suspend fun currentOptions(): NotificationRequestOptions = options
}

fun interface AlertThresholdsReader {
    suspend fun currentThresholds(): AlertThresholds
}

class StaticAlertThresholdsReader(
    private val thresholds: AlertThresholds,
) : AlertThresholdsReader {
    override suspend fun currentThresholds(): AlertThresholds = thresholds
}

interface NotificationAlertStateStore {
    suspend fun hasNotified(key: AlertDedupeKey): Boolean

    suspend fun markNotified(event: QuotaAlertEvent, notifiedAt: Instant)

    suspend fun markNotified(key: AlertDedupeKey, notifiedAt: Instant) = Unit

    /** When anything was last posted for this account window (any level or cycle), or null. */
    suspend fun lastNotifiedAt(
        providerId: ProviderId,
        localAccountId: LocalAccountId,
        windowId: QuotaWindowId,
    ): Instant? = null

    suspend fun clear(
        providerId: ProviderId,
        localAccountId: LocalAccountId,
        windowId: QuotaWindowId,
    ) = Unit
}

fun interface QuotaAlertWindowPreferenceReader {
    suspend fun enabledWindowIds(state: CurrentQuotaState): Set<QuotaWindowId>
}

object PrimaryQuotaAlertWindowPreferenceReader : QuotaAlertWindowPreferenceReader {
    override suspend fun enabledWindowIds(state: CurrentQuotaState): Set<QuotaWindowId> =
        state.primaryWindow?.windowId?.let(::setOf).orEmpty()
}

class NotificationPreferenceQuotaAlertWindowReader(
    private val notificationPreferenceReader: NotificationPreferenceReader,
) : QuotaAlertWindowPreferenceReader {
    override suspend fun enabledWindowIds(state: CurrentQuotaState): Set<QuotaWindowId> {
        val account = state.account ?: return emptySet()
        val preferences = notificationPreferenceReader.notificationPreferences()
        return state.snapshot?.windows.orEmpty()
            .map { it.windowId }
            .filter { windowId ->
                preferences.isQuotaAlertEnabled(
                    providerId = account.providerId,
                    localAccountId = account.localAccountId,
                    windowId = windowId,
                )
            }
            .toSet()
    }
}

fun interface StatusNotificationStatesLoader {
    suspend fun loadStatusNotificationStates(refreshedState: CurrentQuotaState): List<CurrentQuotaState>
}

object PassthroughStatusNotificationStatesLoader : StatusNotificationStatesLoader {
    override suspend fun loadStatusNotificationStates(
        refreshedState: CurrentQuotaState,
    ): List<CurrentQuotaState> = listOf(refreshedState)
}

fun interface AccountErrorEventReader {
    suspend fun accountErrorEvent(state: CurrentQuotaState): AccountErrorNotificationEvent?
}

object NoopAccountErrorEventReader : AccountErrorEventReader {
    override suspend fun accountErrorEvent(state: CurrentQuotaState): AccountErrorNotificationEvent? = null
}

private object NoopCurrencyPreferenceReader : CurrencyPreferenceReader {
    override suspend fun currencyPreferences(): CurrencyPreferences = CurrencyPreferences()
}

private object NoopExchangeRateReader : ExchangeRateReader {
    override suspend fun currentRates(): ExchangeRates? = null
}
