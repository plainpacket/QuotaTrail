package app.quotatrail.providers.claude.auth

import app.quotatrail.domain.quota.CurrentQuotaState
import app.quotatrail.providers.ProviderRegistry
import app.quotatrail.storage.secure.SecureSessionStore
import app.quotatrail.surfaces.notification.SignInExpiryReader
import java.time.Duration
import java.time.Instant

/**
 * Claude sign-ins have a fixed lifetime that token refreshes do not extend: about four weeks after
 * the interactive login, refresh fails with invalid_grant and a new sign-in is required. The session
 * envelope's createdAt is that login (refreshes keep it), so the end can be estimated from it.
 */
class ClaudeSignInExpiryReader(
    private val sessionStore: SecureSessionStore,
) : SignInExpiryReader {
    override suspend fun signInExpiresAt(state: CurrentQuotaState): Instant? {
        val account = state.account ?: return null
        if (account.providerId != ProviderRegistry.CLAUDE) return null
        val envelope = sessionStore.load(account.providerId.value, account.localAccountId.value) ?: return null
        val signedInAt = runCatching { Instant.parse(envelope.createdAt) }.getOrNull() ?: return null
        return signedInAt.plus(ESTIMATED_SIGN_IN_LIFETIME)
    }

    companion object {
        /** Observed lifetimes are 27.5–28.4 days; use the low end so the warning is never late. */
        val ESTIMATED_SIGN_IN_LIFETIME: Duration = Duration.ofHours(27 * 24 + 12)
    }
}
