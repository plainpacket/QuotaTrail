package app.quotatrail.surfaces.widget

import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.appwidget.ExperimentalGlanceRemoteViewsApi
import androidx.glance.appwidget.GlanceRemoteViews
import app.quotatrail.domain.model.ProviderId
import app.quotatrail.providers.ProviderRegistry
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WidgetGlanceCompositionTest {
    @OptIn(ExperimentalGlanceRemoteViewsApi::class)
    @Test
    fun `all widget sizes compose and measure with last updated timestamp`() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val density = context.resources.displayMetrics.density
        val state = WidgetQuotaState(
            status = WidgetQuotaStatus.Fresh,
            providerName = "Codex",
            providerId = "codex",
            localAccountId = "acc-1",
            accountName = "Private account alias",
            tone = WidgetQuotaTone.Success,
            clickTarget = WidgetClickTarget.Home,
            fields = listOf(
                WidgetField(
                    windowId = "five_hour",
                    isBalance = false,
                    percent = 87,
                    balanceAmount = null,
                    balanceCurrency = null,
                    resetAt = Instant.parse("2026-08-24T05:00:00Z"),
                    tone = WidgetQuotaTone.Success,
                ),
            ),
            lastUpdatedAt = Instant.parse("2026-08-24T00:15:00Z"),
            providerIconRes = ProviderRegistry.iconFor(ProviderId("codex")),
        )
        val specs = listOf(
            Triple(WidgetLayoutVariant.ThreeByOne, 252, 110),
            Triple(WidgetLayoutVariant.FourByOne, 340, 110),
            Triple(WidgetLayoutVariant.ThreeByTwo, 252, 210),
            Triple(WidgetLayoutVariant.FourByTwo, 340, 210),
        )

        specs.forEach { (variant, widthDp, heightDp) ->
            val size = DpSize(widthDp.dp, heightDp.dp)
            val remoteViews = GlanceRemoteViews().compose(context, size) {
                QuotaTrailWidgetContent(context, state, size, variant)
            }.remoteViews
            val parent = FrameLayout(context)
            val view = remoteViews.apply(context, parent)
            val widthPx = (widthDp * density).toInt()
            val heightPx = (heightDp * density).toInt()
            view.measure(
                View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY),
            )
            view.layout(0, 0, widthPx, heightPx)

            assertEquals(widthPx, view.measuredWidth)
            assertEquals(heightPx, view.measuredHeight)
            val refreshControl = view.findByContentDescription("Refresh widget")
            assertNotNull("$variant should expose a refresh control", refreshControl)
            assertTrue(
                "$variant refresh control should be clickable",
                refreshControl!!.isClickable || (refreshControl.parent as? View)?.isClickable == true,
            )
        }
    }

    @OptIn(ExperimentalGlanceRemoteViewsApi::class)
    @Test
    fun `compact grid composes six slots with usage bars and enlarged text`() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val density = context.resources.displayMetrics.density
        val reset = Instant.now().plusSeconds(3 * 3_600)
        val fields = List(6) { index ->
            WidgetField(
                windowId = if (index % 2 == 0) "five_hour" else "weekly",
                isBalance = false,
                percent = 90 - index * 10,
                balanceAmount = null,
                balanceCurrency = null,
                resetAt = reset,
                tone = WidgetQuotaTone.Success,
                providerName = "Claude #${index / 2 + 1}",
            )
        }
        val state = WidgetQuotaState(
            status = WidgetQuotaStatus.Fresh,
            providerName = "QuotaTrail",
            providerId = null,
            localAccountId = null,
            accountName = null,
            tone = WidgetQuotaTone.Success,
            clickTarget = WidgetClickTarget.Home,
            fields = fields,
            lastUpdatedAt = Instant.parse("2026-12-16T00:15:00Z"),
        )
        val options = WidgetDisplayOptions(labelScalePercent = 150, valueScalePercent = 120, resetScalePercent = 150)
        listOf(
            Triple(WidgetLayoutVariant.FourByTwo, 340, 210),
            Triple(WidgetLayoutVariant.ThreeByThree, 252, 330),
        ).forEach { (variant, widthDp, heightDp) ->
            assertTrue(variant.usesCompactGrid(fields.size))
            val size = DpSize(widthDp.dp, heightDp.dp)
            val remoteViews = GlanceRemoteViews().compose(context, size) {
                CompositionLocalProvider(LocalWidgetDisplayOptions provides options) {
                    QuotaTrailWidgetContent(context, state, size, variant)
                }
            }.remoteViews
            val view = remoteViews.apply(context, FrameLayout(context))
            val widthPx = (widthDp * density).toInt()
            val heightPx = (heightDp * density).toInt()
            view.measure(
                View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY),
            )
            view.layout(0, 0, widthPx, heightPx)
            assertEquals("$variant should draw one usage bar per slot", 6, view.countUsageBars())
            val label = view.findTextView("Claude #1 · 5-hour limit")
            assertNotNull("$variant should show the first slot label", label)
            assertEquals(9f * 1.5f * context.resources.displayMetrics.scaledDensity, label!!.textSize, 0.5f)
        }
    }

    private fun View.countUsageBars(): Int {
        val own = if (this is android.widget.ImageView &&
            (drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap?.let { it.height < it.width } == true
        ) 1 else 0
        if (this !is ViewGroup) return own
        return own + (0 until childCount).sumOf { getChildAt(it).countUsageBars() }
    }

    private fun View.findTextView(text: String): android.widget.TextView? {
        if (this is android.widget.TextView && this.text?.toString() == text) return this
        if (this !is ViewGroup) return null
        repeat(childCount) { index -> getChildAt(index).findTextView(text)?.let { return it } }
        return null
    }

    private fun View.findByContentDescription(description: String): View? {
        if (contentDescription?.toString() == description) return this
        if (this !is ViewGroup) return null
        repeat(childCount) { index ->
            getChildAt(index).findByContentDescription(description)?.let { return it }
        }
        return null
    }
}
