package app.quotatrail.presentation.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.quotatrail.R
import app.quotatrail.presentation.motion.TrailMotion
import app.quotatrail.presentation.motion.TrendUsagePoint
import app.quotatrail.presentation.motion.rememberQuotaTrailAnimatorsEnabled
import app.quotatrail.presentation.theme.QuotaTrailShapes
import app.quotatrail.presentation.theme.TrailSpacing
import app.quotatrail.presentation.theme.QuotaTrailTheme

@Composable
internal fun RemainingPercentHistoryChart(trend: HomeTrendUi) {
    val chartDescription = if (trend.points.isEmpty()) {
        stringResource(trend.descriptionResId)
    } else {
        stringResource(
            R.string.home_trend_chart_content_description,
            trend.points.maxBy { it.capturedAt }.remainingPercent.toInt(),
        )
    }
    Column(
        modifier = Modifier.semantics { contentDescription = chartDescription },
        verticalArrangement = Arrangement.spacedBy(TrailSpacing.xs),
    ) {
        if (trend.comparisonPoints.isNotEmpty()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                HistoryLegendItem(
                    labelResId = R.string.home_trend_legend_seven_day,
                    color = QuotaTrailTheme.colors.accent,
                )
                HistoryLegendItem(
                    labelResId = R.string.home_trend_legend_five_hour,
                    color = QuotaTrailTheme.colors.signalAmber,
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp),
        ) {
            Column(
                modifier = Modifier
                    .width(40.dp)
                    .fillMaxHeight()
                    .padding(vertical = TrailSpacing.xs),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End,
            ) {
                WeeklyAxisText(R.string.home_trend_axis_100_percent)
                WeeklyAxisText(R.string.home_trend_axis_50_percent)
                WeeklyAxisText(R.string.home_trend_axis_0_percent)
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(start = TrailSpacing.xs)
                    .clip(QuotaTrailShapes.sm)
                    .background(QuotaTrailTheme.colors.surfaceSunken),
                contentAlignment = Alignment.Center,
            ) {
                if (trend.points.isEmpty()) {
                    Text(
                        text = stringResource(trend.descriptionResId),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    RemainingPercentLineChart(
                        points = trend.points,
                        comparisonPoints = trend.comparisonPoints,
                        range = trend.range,
                    )
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 48.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val axis = trend.range.axis()
            for (tick in axis.tickCount downTo 1) {
                WeeklyAxisLabel(
                    text = stringResource(axis.labelResId, tick * axis.unitsPerTick),
                )
            }
            WeeklyAxisText(R.string.home_trend_axis_now)
        }
    }
}

@Composable
private fun HistoryLegendItem(
    @androidx.annotation.StringRes labelResId: Int,
    color: androidx.compose.ui.graphics.Color,
) {
    Row(
        modifier = Modifier.padding(start = TrailSpacing.md),
        horizontalArrangement = Arrangement.spacedBy(TrailSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(18.dp)
                .height(3.dp)
                .clip(QuotaTrailShapes.pill)
                .background(color),
        )
        WeeklyAxisText(labelResId)
    }
}

@Composable
private fun RemainingPercentLineChart(
    points: List<HomeTrendPointUi>,
    comparisonPoints: List<HomeTrendPointUi>,
    range: HomeTrendRange,
) {
    val weeklyLineColor = QuotaTrailTheme.colors.accent
    val fiveHourLineColor = QuotaTrailTheme.colors.signalAmber
    val gridColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    val animatorsEnabled = rememberQuotaTrailAnimatorsEnabled()
    val revealFraction = remember { Animatable(TrailMotion.initialTrendRevealTarget(animatorsEnabled)) }
    var hasRevealed by remember { mutableStateOf(false) }
    LaunchedEffect(points.size, comparisonPoints.size, animatorsEnabled) {
        if (!animatorsEnabled || hasRevealed || points.isEmpty()) {
            revealFraction.snapTo(1f)
        } else {
            hasRevealed = true
            revealFraction.snapTo(0f)
            revealFraction.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = TrailMotion.TrendRedrawDurationMillis,
                    easing = FastOutSlowInEasing,
                ),
            )
        }
    }
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(),
    ) {
        val horizontalInset = 10.dp.toPx()
        val verticalInset = 10.dp.toPx()
        val plotWidth = (size.width - horizontalInset * 2f).coerceAtLeast(0f)
        val plottedPoints = points.mapIndexed { index, point ->
            TrendUsagePoint(
                x = (point.xPositionInWindow ?: fallbackX(index, points.size)).coerceIn(0f, 1f),
                value = point.remainingPercent.toFloat().coerceIn(0f, 100f),
            )
        }
        val plottedComparisonPoints = comparisonPoints.mapIndexed { index, point ->
            TrendUsagePoint(
                x = (point.xPositionInWindow ?: fallbackX(index, comparisonPoints.size)).coerceIn(0f, 1f),
                value = point.remainingPercent.toFloat().coerceIn(0f, 100f),
            )
        }
        val maximumGapFraction = range.maximumGapFraction()
        drawChartGrid(horizontalInset, verticalInset, plotWidth, gridColor, range.axis().tickCount)
        clipRect(right = size.width * revealFraction.value.coerceIn(0f, 1f)) {
            drawRemainingSegments(
                plottedComparisonPoints,
                horizontalInset,
                verticalInset,
                plotWidth,
                fiveHourLineColor,
                maximumGapFraction,
            )
            drawRemainingSegments(
                plottedPoints,
                horizontalInset,
                verticalInset,
                plotWidth,
                weeklyLineColor,
                maximumGapFraction,
            )
        }
    }
}

private fun fallbackX(index: Int, pointCount: Int): Float =
    if (pointCount <= 1) 0.5f else index.toFloat() / (pointCount - 1)

/** Vertical grid and axis labels for one chart range: [tickCount] equal intervals ending at now. */
internal data class TrendAxis(
    val tickCount: Int,
    val unitsPerTick: Int,
    @androidx.annotation.StringRes val labelResId: Int,
)

internal fun HomeTrendRange.axis(): TrendAxis = when (this) {
    HomeTrendRange.OneDay -> TrendAxis(tickCount = 4, unitsPerTick = 6, labelResId = R.string.home_trend_axis_hours)
    HomeTrendRange.ThreeDays -> TrendAxis(tickCount = 3, unitsPerTick = 1, labelResId = R.string.home_trend_axis_days)
    HomeTrendRange.SevenDays -> TrendAxis(tickCount = 7, unitsPerTick = 1, labelResId = R.string.home_trend_axis_days)
}

/**
 * Consecutive checks closer than this are joined by a line; a longer silence (phone off, no network,
 * Android deferring background work) leaves a visible gap instead of a misleading straight line.
 */
internal fun HomeTrendRange.maximumGapFraction(): Float =
    (MAXIMUM_CONNECTED_GAP.toMillis().toDouble() / duration.toMillis().toDouble()).toFloat()

private val MAXIMUM_CONNECTED_GAP: java.time.Duration = java.time.Duration.ofHours(3)

@Composable
private fun WeeklyAxisLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun WeeklyAxisText(resId: Int) {
    Text(
        text = stringResource(resId),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawChartGrid(
    horizontalInset: Float,
    verticalInset: Float,
    plotWidth: Float,
    gridColor: androidx.compose.ui.graphics.Color,
    verticalIntervals: Int,
) {
    listOf(0f, 0.5f, 1f).forEach { fraction ->
        val y = verticalInset + (size.height - verticalInset * 2f) * fraction
        drawLine(
            color = gridColor,
            start = Offset(horizontalInset, y),
            end = Offset(size.width - horizontalInset, y),
            strokeWidth = 1.dp.toPx(),
        )
    }
    (0..verticalIntervals).forEach { index ->
        val x = horizontalInset + plotWidth * (index.toFloat() / verticalIntervals)
        drawLine(
            color = gridColor,
            start = Offset(x, verticalInset),
            end = Offset(x, size.height - verticalInset),
            strokeWidth = 1.dp.toPx(),
        )
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawRemainingSegments(
    points: List<TrendUsagePoint>,
    horizontalInset: Float,
    verticalInset: Float,
    plotWidth: Float,
    lineColor: androidx.compose.ui.graphics.Color,
    maximumGapFraction: Float,
) {
    // Every stored check is drawn as a dot; shrink the dots when a long range packs many together.
    val dotRadius = when {
        points.size <= 120 -> 2.75.dp.toPx()
        points.size <= 400 -> 2.dp.toPx()
        else -> 1.5.dp.toPx()
    }
    TrailMotion.remainingHistorySegments(
        points = points,
        maximumGapFraction = maximumGapFraction,
    ).forEach { segment ->
        if (segment.size > 1) {
            val path = Path().apply {
                segment.forEachIndexed { index, point ->
                    val position = chartOffset(point, horizontalInset, verticalInset, plotWidth)
                    if (index == 0) moveTo(position.x, position.y) else lineTo(position.x, position.y)
                }
            }
            drawPath(
                path = path,
                color = lineColor,
                style = Stroke(
                    width = 2.5.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                ),
            )
        }
        segment.forEach { point ->
            drawCircle(
                color = lineColor,
                radius = dotRadius,
                center = chartOffset(point, horizontalInset, verticalInset, plotWidth),
            )
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.chartOffset(
    point: TrendUsagePoint,
    horizontalInset: Float,
    verticalInset: Float,
    plotWidth: Float,
): Offset = Offset(
    x = horizontalInset + plotWidth * point.x,
    y = TrailMotion.remainingPercentY(
        remainingPercent = point.value,
        height = size.height,
        topInset = verticalInset,
        bottomInset = verticalInset,
    ),
)
