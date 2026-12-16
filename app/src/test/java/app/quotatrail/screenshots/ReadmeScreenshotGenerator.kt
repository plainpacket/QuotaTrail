package app.quotatrail.screenshots

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.os.Looper
import android.view.View
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import app.quotatrail.domain.account.AccountListResult
import app.quotatrail.domain.model.AccountStatus
import app.quotatrail.domain.model.LocalAccountId
import app.quotatrail.domain.model.ProviderAccount
import app.quotatrail.domain.model.ProviderAccountId
import app.quotatrail.domain.model.ProviderId
import app.quotatrail.domain.model.QuotaWindowId
import app.quotatrail.domain.model.SnapshotId
import app.quotatrail.domain.quota.CurrentQuotaState
import app.quotatrail.domain.quota.CurrentQuotaStateFactory
import app.quotatrail.domain.quota.QuotaSnapshot
import app.quotatrail.domain.quota.QuotaSnapshotSource
import app.quotatrail.domain.quota.QuotaWindow
import app.quotatrail.domain.quota.QuotaWindowAvailability
import app.quotatrail.domain.theme.ThemeMode
import app.quotatrail.presentation.home.HomeAccountQuotaStates
import app.quotatrail.presentation.home.HomeTrendPointUi
import app.quotatrail.presentation.home.HomeTrendQuery
import app.quotatrail.presentation.navigation.QuotaTrailDestination
import app.quotatrail.presentation.navigation.QuotaTrailRouter
import app.quotatrail.presentation.theme.QuotaTrailFontScheme
import app.quotatrail.presentation.theme.QuotaTrailTheme
import app.quotatrail.providers.ProviderRegistry
import app.quotatrail.surfaces.widget.LocalWidgetDisplayOptions
import app.quotatrail.surfaces.widget.QuotaTrailWidgetContent
import app.quotatrail.surfaces.widget.WidgetClickTarget
import app.quotatrail.surfaces.widget.WidgetDisplayOptions
import app.quotatrail.surfaces.widget.WidgetField
import app.quotatrail.surfaces.widget.WidgetLayoutVariant
import app.quotatrail.surfaces.widget.WidgetQuotaState
import app.quotatrail.surfaces.widget.WidgetQuotaStatus
import app.quotatrail.surfaces.widget.WidgetQuotaTone
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit
import kotlin.math.max
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders the README screenshots from demo data. Skipped unless the Gradle property
 * `quotatrail.screenshots` names the output directory:
 *
 *     ./gradlew testDebugUnitTest --tests '*ReadmeScreenshotGenerator*' \
 *         -Pquotatrail.screenshots=$PWD/docs/screenshots
 *
 * Every name, account and number here is made up; nothing comes from a real account.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ReadmeScreenshotGenerator {
    private lateinit var outputDir: File

    @Before
    fun setUp() {
        val dir = System.getProperty(OUTPUT_PROPERTY)
        assumeTrue("Set -P$OUTPUT_PROPERTY=<dir> to render README screenshots", !dir.isNullOrBlank())
        outputDir = File(dir!!).apply { mkdirs() }
    }

    /** One test for all app screens: a second test in the same sandbox never finishes loading. */
    @Test
    fun appScreens() {
        renderApp("home-light.png", ThemeMode.LIGHT, QuotaTrailDestination.Home.route, claude.localAccountId)
        renderApp("home-dark.png", ThemeMode.DARK, QuotaTrailDestination.Home.route, claude.localAccountId)
        renderApp("home-codex-light.png", ThemeMode.LIGHT, QuotaTrailDestination.Home.route, codex.localAccountId)
        renderApp("home-codex-dark.png", ThemeMode.DARK, QuotaTrailDestination.Home.route, codex.localAccountId)
        renderApp("accounts-light.png", ThemeMode.LIGHT, QuotaTrailDestination.Account.route, claude.localAccountId)
        renderApp("accounts-dark.png", ThemeMode.DARK, QuotaTrailDestination.Account.route, claude.localAccountId)
    }

    @Config(qualifiers = "w412dp-h915dp-night-420dpi")
    @OptIn(ExperimentalGlanceRemoteViewsApi::class)
    @Test
    fun widget() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val density = context.resources.displayMetrics.density
        val widthDp = 380
        val heightDp = 228
        val size = DpSize(widthDp.dp, heightDp.dp)
        val fields = listOf(
            widgetField("five_hour", 100, Duration.ofMinutes(290), "Codex"),
            widgetField("weekly", 61, Duration.ofDays(4).plusHours(3), "Codex"),
            widgetField("claude_5h_window", 74, Duration.ofMinutes(170), "Work"),
            widgetField("claude_7d_window", 12, Duration.ofHours(15), "Work"),
            widgetField("claude_5h_window", 98, Duration.ofMinutes(250), "Personal"),
            widgetField("claude_7d_window", 81, Duration.ofDays(5), "Personal"),
        )
        val state = WidgetQuotaState(
            status = WidgetQuotaStatus.Fresh,
            providerName = "QuotaTrail",
            providerId = null,
            localAccountId = null,
            accountName = null,
            tone = WidgetQuotaTone.Danger,
            clickTarget = WidgetClickTarget.Home,
            fields = fields,
            lastUpdatedAt = now,
        )
        val remoteViews = GlanceRemoteViews().compose(context, size) {
            CompositionLocalProvider(LocalWidgetDisplayOptions provides WidgetDisplayOptions()) {
                QuotaTrailWidgetContent(context, state, size, WidgetLayoutVariant.FourByTwo)
            }
        }.remoteViews
        val view = remoteViews.apply(context, FrameLayout(context))
        val widgetWidth = (widthDp * density).toInt()
        val widgetHeight = (heightDp * density).toInt()
        view.measure(
            View.MeasureSpec.makeMeasureSpec(widgetWidth, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(widgetHeight, View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, widgetWidth, widgetHeight)

        val canvasWidth = context.resources.displayMetrics.widthPixels
        val margin = (canvasWidth - widgetWidth) / 2
        val canvasHeight = widgetHeight + margin * 4
        val bitmap = Bitmap.createBitmap(canvasWidth, canvasHeight, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {
            drawRect(
                0f, 0f, canvasWidth.toFloat(), canvasHeight.toFloat(),
                Paint().apply {
                    shader = LinearGradient(
                        0f, 0f, 0f, canvasHeight.toFloat(),
                        WALLPAPER_TOP, WALLPAPER_BOTTOM, Shader.TileMode.CLAMP,
                    )
                },
            )
            save()
            translate(margin.toFloat(), margin * 2f)
            view.draw(this)
            restore()
        }
        save(bitmap, "widget.png")
    }

    private fun renderApp(fileName: String, themeMode: ThemeMode, route: String, selected: LocalAccountId) {
        // Animations off: values render at their final state instead of mid-tween.
        android.animation.ValueAnimator::class.java
            .getMethod("setDurationScale", Float::class.javaPrimitiveType)
            .invoke(null, 0f)
        val activity = Robolectric.buildActivity(ComponentActivity::class.java).setup().get()
        val states = listOf(claudeState(), codexState())
        activity.setContent {
            QuotaTrailTheme(themeMode = themeMode, fontScheme = QuotaTrailFontScheme.GeistHybrid) {
                QuotaTrailRouter(
                    startDestination = route,
                    accountListUseCase = {
                        AccountListResult(
                            accounts = listOf(claude, codex),
                            currentAccountId = selected,
                            latestQuotaSnapshots = states.associate { it.account!!.localAccountId to it.snapshot!! },
                        )
                    },
                    accountDeleteUseCase = { _, _ -> },
                    homeCurrentQuotaStateLoader = { states.first { it.account?.localAccountId == selected } },
                    homeAccountQuotaStatesLoader = { HomeAccountQuotaStates(selected, states) },
                    homeRefreshUseCase = { states.first { it.account?.localAccountId == selected } },
                    homeTrendHistoryLoader = { _, query -> trend(query) },
                )
            }
        }
        // Let view models load and entry animations settle.
        repeat(SETTLE_STEPS) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(SETTLE_STEP_MS))
            // Some loads finish on background dispatchers; give them real time too.
            Thread.sleep(SETTLE_REAL_MS)
        }
        val root = activity.window.decorView
        val bitmap = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bitmap))
        save(bitmap, fileName)
    }

    private fun save(bitmap: Bitmap, fileName: String) {
        File(outputDir, fileName).outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun widgetField(windowId: String, remaining: Int, resetIn: Duration, name: String) = WidgetField(
        windowId = windowId,
        isBalance = false,
        percent = remaining,
        balanceAmount = null,
        balanceCurrency = null,
        resetAt = now.plus(resetIn),
        tone = when {
            remaining <= 15 -> WidgetQuotaTone.Danger
            remaining <= 30 -> WidgetQuotaTone.Warning
            else -> WidgetQuotaTone.Success
        },
        providerName = name,
        localAccountId = "demo-${name.lowercase()}",
    )

    private fun claudeState(): CurrentQuotaState = state(
        account = claude,
        planType = "Pro",
        windows = listOf(
            window("claude_5h_window", used = 26, resetIn = Duration.ofMinutes(170), seconds = FIVE_HOURS, primary = true),
            window("claude_7d_window", used = 43, resetIn = Duration.ofDays(4).plusHours(6), seconds = SEVEN_DAYS),
        ),
    )

    private fun codexState(): CurrentQuotaState = state(
        account = codex,
        planType = "plus",
        windows = listOf(
            window("five_hour", used = 0, resetIn = Duration.ofMinutes(290), seconds = FIVE_HOURS, primary = true),
            window("weekly", used = 39, resetIn = Duration.ofDays(4).plusHours(3), seconds = SEVEN_DAYS),
        ),
    )

    private fun state(account: ProviderAccount, planType: String, windows: List<QuotaWindow>): CurrentQuotaState =
        CurrentQuotaStateFactory().create(
            account = account,
            latestSnapshot = QuotaSnapshot(
                snapshotId = SnapshotId("demo-${account.localAccountId.value}"),
                providerId = account.providerId,
                localAccountId = account.localAccountId,
                providerAccountId = account.providerAccountId,
                fetchedAt = now.minusSeconds(120),
                source = QuotaSnapshotSource.BackgroundRefresh,
                planType = planType,
                windows = windows,
                credits = null,
                responseDigest = null,
            ),
            latestAttempt = null,
            now = now,
            primaryWindowId = windows.first().windowId,
        )

    private fun window(id: String, used: Int, resetIn: Duration, seconds: Int, primary: Boolean = false) = QuotaWindow(
        windowId = QuotaWindowId(id),
        titleKey = id,
        usedPercent = used,
        resetAt = now.plus(resetIn),
        limitWindowSeconds = seconds,
        isPrimaryCandidate = primary,
        availability = QuotaWindowAvailability.Available,
    )

    /** Remaining-percent history: the 5-hour window drains and refills, the weekly one drifts down. */
    private fun trend(query: HomeTrendQuery): List<HomeTrendPointUi> {
        val span = query.range.duration
        val start = now.minus(span)
        val step = Duration.ofMinutes(30)
        val fiveHour = query.windowId == "five_hour" || query.windowId == "claude_5h_window"
        val points = mutableListOf<HomeTrendPointUi>()
        var at = start
        while (!at.isAfter(now)) {
            val elapsed = Duration.between(start, at).toMinutes().toDouble()
            val value = if (fiveHour) {
                val cycle = (elapsed % 720.0) / 300.0
                if (cycle <= 1.0) 100.0 - 34.0 * cycle else 100.0
            } else {
                max(0.0, 88.0 - 31.0 * elapsed / span.toMinutes())
            }
            points += HomeTrendPointUi(capturedAt = at, usageValue = value)
            at = at.plus(step)
        }
        return points
    }

    private companion object {
        const val OUTPUT_PROPERTY = "quotatrail.screenshots"
        const val SETTLE_STEPS = 60
        const val SETTLE_REAL_MS = 25L
        const val SETTLE_STEP_MS = 100L
        const val FIVE_HOURS = 5 * 3_600
        const val SEVEN_DAYS = 7 * 86_400
        const val WALLPAPER_TOP = 0xFF24344A.toInt()
        const val WALLPAPER_BOTTOM = 0xFF1A2433.toInt()

        val now: Instant = Instant.now().truncatedTo(ChronoUnit.MINUTES)

        val claude = demoAccount("demo-claude", ProviderRegistry.CLAUDE, "Personal", "P", Duration.ofDays(20))
        val codex = demoAccount("demo-codex", ProviderRegistry.CODEX, "Codex", "C", Duration.ofDays(10))

        fun demoAccount(id: String, provider: ProviderId, name: String, initial: String, age: Duration) = ProviderAccount(
            localAccountId = LocalAccountId(id),
            providerId = provider,
            providerAccountId = ProviderAccountId("$id-remote"),
            displayName = name,
            avatarInitial = initial,
            avatarColorKey = id,
            status = AccountStatus.Active,
            createdAt = now.minus(age),
            updatedAt = now.minusSeconds(120),
            lastSuccessfulRefreshAt = now.minusSeconds(120),
            providerIconResId = ProviderRegistry.iconFor(provider),
        )
    }
}
