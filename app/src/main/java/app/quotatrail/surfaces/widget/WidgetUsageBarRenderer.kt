package app.quotatrail.surfaces.widget

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Usage bar for a widget slot, drawn as a bitmap because RemoteViews cannot size a child to a
 * fraction of its parent. The fill is the used share of the quota (full = all used); the tick marks
 * the elapsed share of the window, where usage would sit at an even pace. Fill past the tick means
 * the quota is being spent faster than an even pace, and the fill turns orange.
 */
internal object WidgetUsageBarRenderer {
    fun render(
        context: Context,
        usedPercent: Int,
        elapsedFraction: Float?,
        widthDp: Float,
    ): Bitmap {
        val density = context.resources.displayMetrics.density.coerceAtLeast(1f)
        val width = max(1, (widthDp * density).roundToInt())
        val height = max(1, (HEIGHT_DP * density).roundToInt())
        val night = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        val used = usedPercent.coerceIn(0, 100) / 100f
        val overPace = elapsedFraction != null && used > elapsedFraction + PACE_TOLERANCE
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
            val canvas = Canvas(bitmap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val barHeight = BAR_HEIGHT_DP * density
            val top = (height - barHeight) / 2f
            val radius = barHeight / 2f
            paint.color = if (night) TRACK_NIGHT else TRACK_DAY
            canvas.drawRoundRect(RectF(0f, top, width.toFloat(), top + barHeight), radius, radius, paint)
            if (used > 0f) {
                paint.color = if (overPace) FILL_OVER_PACE else FILL
                val right = max(barHeight, width * used)
                canvas.drawRoundRect(RectF(0f, top, right, top + barHeight), radius, radius, paint)
            }
            if (elapsedFraction != null) {
                val tickWidth = TICK_WIDTH_DP * density
                val center = (width * elapsedFraction).coerceIn(tickWidth / 2f, width - tickWidth / 2f)
                paint.color = if (night) TICK_NIGHT else TICK_DAY
                canvas.drawRoundRect(
                    RectF(center - tickWidth / 2f, 0f, center + tickWidth / 2f, height.toFloat()),
                    tickWidth / 2f,
                    tickWidth / 2f,
                    paint,
                )
            }
        }
    }

    /** Displayed height of the bar image, tick included. */
    const val HEIGHT_DP = 10f
    private const val BAR_HEIGHT_DP = 5f
    private const val TICK_WIDTH_DP = 2f

    /** Used share may run this far past the tick before the fill reads as over pace. */
    private const val PACE_TOLERANCE = 0.02f

    private const val TRACK_DAY = 0x33616166
    private const val TRACK_NIGHT = 0x40B8B5AE
    private const val FILL = 0xFF4F8CF0.toInt()
    private const val FILL_OVER_PACE = 0xFFE58A3A.toInt()
    private const val TICK_DAY = 0xFF2B2C30.toInt()
    private const val TICK_NIGHT = 0xFFF0EEE8.toInt()
}
