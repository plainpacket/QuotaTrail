package app.quotatrail.surfaces.widget

import android.content.Context
import android.content.Intent
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionSendBroadcast
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.RowScope
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.color.ColorProvider
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider as UnitColorProvider
import app.quotatrail.QuotaTrailActivity
import app.quotatrail.R
import app.quotatrail.presentation.quota.QuotaWindowPace
import app.quotatrail.presentation.quota.ResetUrgency
import app.quotatrail.presentation.navigation.QuotaTrailLaunchDestination
import app.quotatrail.presentation.navigation.QuotaTrailDestination
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class QuotaTrailWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Responsive(WidgetLayoutVariant.referenceSizes)
    override val stateDefinition = PreferencesGlanceStateDefinition

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            val preferences = currentState<Preferences>()
            val widgetSize = LocalSize.current
            CompositionLocalProvider(LocalWidgetDisplayOptions provides preferences.toWidgetDisplayOptions()) {
                QuotaTrailWidgetContent(
                    context = context,
                    state = preferences.toWidgetQuotaState(),
                    widgetSize = widgetSize,
                    layoutVariant = WidgetLayoutVariant.fromSize(widgetSize),
                )
            }
        }
    }
}

@Composable
internal fun QuotaTrailWidgetContent(
    context: Context,
    state: WidgetQuotaState,
    widgetSize: DpSize,
    layoutVariant: WidgetLayoutVariant,
) {
    val launchIntent = state.launchIntent(context)
    Box(
        modifier = GlanceModifier.fillMaxSize().clickable(actionStartActivity(launchIntent)),
        contentAlignment = Alignment.CenterStart,
    ) {
        Image(
            provider = ImageProvider(R.drawable.widget_instrument_panel),
            contentDescription = null,
            modifier = GlanceModifier.fillMaxSize(),
            contentScale = ContentScale.FillBounds,
        )
        Box(
            modifier = GlanceModifier.fillMaxSize().padding(
                start = layoutVariant.horizontalContentPadding(),
                top = layoutVariant.verticalContentPadding(),
                end = layoutVariant.horizontalContentPadding(),
                bottom = layoutVariant.verticalContentPadding(),
            ),
            contentAlignment = Alignment.CenterStart,
        ) {
            when {
                state.isUnconfigured -> UnconfiguredWidgetContent(context, state)
                layoutVariant.usesCompactGrid(state.fields.size) -> CompactGridContent(context, state, layoutVariant)
                else -> when (layoutVariant) {
                    WidgetLayoutVariant.ThreeByOne -> ThreeByOneContent(context, state)
                    WidgetLayoutVariant.FourByOne -> FourByOneContent(context, state)
                    WidgetLayoutVariant.ThreeByTwo,
                    WidgetLayoutVariant.ThreeByThree,
                    WidgetLayoutVariant.ThreeByFour,
                    -> NarrowGridContent(context, state, layoutVariant)
                    WidgetLayoutVariant.FourByTwo,
                    WidgetLayoutVariant.FourByThree,
                    WidgetLayoutVariant.FourByFour,
                    -> WideGridContent(context, state, layoutVariant)
                }
            }
        }
    }
}

/** Returns the configured fields that fit the current widget size. */
private fun WidgetQuotaState.displayedFields(variant: WidgetLayoutVariant): List<WidgetField> =
    fields.take(variant.visibleFieldCount(fields.size))

// ---------- Compact: header + tightly packed rows, for more slots than the regular grid holds ----------
// Cells keep the regular grid's text sizes; only the vertical whitespace between rows is removed.
@Composable
private fun CompactGridContent(context: Context, state: WidgetQuotaState, variant: WidgetLayoutVariant) {
    val fields = state.displayedFields(variant)
    val columns = variant.compactColumns
    val rows = (fields.size + columns - 1) / columns
    Column(modifier = GlanceModifier.fillMaxSize()) {
        WidgetHeaderRow(context, state, GlanceModifier.padding(horizontal = 4.dp))
        for (row in 0 until rows) {
            Row(
                modifier = GlanceModifier.fillMaxWidth().defaultWeight(),
                verticalAlignment = Alignment.Vertical.CenterVertically,
            ) {
                for (column in 0 until columns) {
                    if (column > 0) CompactColumnDivider()
                    val field = fields.getOrNull(row * columns + column)
                    if (variant.isWide) {
                        CompactWideCell(context, field, GlanceModifier.defaultWeight())
                    } else {
                        CompactStackedCell(context, field, GlanceModifier.defaultWeight())
                    }
                }
            }
        }
    }
}

/** Wide compact cell: label over reset time on the left, the value on the right, one line tall. */
@Composable
private fun CompactWideCell(context: Context, field: WidgetField?, modifier: GlanceModifier) {
    Column(
        modifier = modifier.padding(horizontal = 8.dp),
        verticalAlignment = Alignment.Vertical.CenterVertically,
    ) {
        if (field == null) return@Column
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Vertical.CenterVertically) {
            Column(modifier = GlanceModifier.defaultWeight()) {
                CompactCellLabel(field.titleText(context))
                CompactCellLabel(field.cellResetText(context).orEmpty(), field.resetTextProvider(), isReset = true)
            }
            Spacer(GlanceModifier.width(4.dp))
            CompactCellValue(context, field)
        }
        WidgetUsageBar(context, field)
    }
}

/** Narrow compact cell: label, value and reset time stacked and centered, with no gaps between. */
@Composable
private fun CompactStackedCell(context: Context, field: WidgetField?, modifier: GlanceModifier) {
    Column(
        modifier = modifier.padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.Horizontal.CenterHorizontally,
    ) {
        if (field == null) return@Column
        CompactCellLabel(field.titleText(context))
        CompactCellValue(context, field)
        WidgetUsageBar(context, field)
        CompactCellLabel(field.cellResetText(context).orEmpty(), field.resetTextProvider(), isReset = true)
    }
}

@Composable
private fun CompactCellLabel(
    text: String,
    color: UnitColorProvider = WidgetMutedTextProvider,
    isReset: Boolean = false,
) {
    Text(
        text = text,
        style = TextStyle(color = color, fontSize = if (isReset) resetSp(9f) else labelSp(9f), fontWeight = FontWeight.Medium),
        maxLines = 1,
    )
}

@Composable
private fun CompactCellValue(context: Context, field: WidgetField) {
    Text(
        text = field.valueText(context),
        style = TextStyle(color = field.tone.percentProvider(), fontSize = valueSp(28f), fontWeight = FontWeight.Bold),
        maxLines = 1,
    )
}

@Composable
private fun CompactColumnDivider() {
    Box(
        modifier = GlanceModifier.width(1.dp).height(30.dp).background(WidgetDividerSoftProvider),
    ) {}
}

@Composable
private fun ThreeByOneContent(context: Context, state: WidgetQuotaState) {
    val statusRail = WidgetStatusRailRenderer.render(context, state.tone)
    val field = state.displayedFields(WidgetLayoutVariant.ThreeByOne).firstOrNull()
    Row(
        modifier = GlanceModifier.fillMaxWidth(),
        verticalAlignment = Alignment.Vertical.CenterVertically,
    ) {
        Image(
            provider = ImageProvider(statusRail),
            contentDescription = null,
            modifier = GlanceModifier.width(9.dp).height(44.dp),
            contentScale = ContentScale.FillBounds,
        )
        Spacer(GlanceModifier.width(9.dp))
        WidgetBrandIcon(state, sizeDp = 18)
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(
                text = state.privacySafeTitle(),
                style = TextStyle(color = WidgetTextProvider, fontSize = labelSp(13f), fontWeight = FontWeight.Medium),
                maxLines = 1,
            )
            Text(
                text = state.headerStatusResetLine(context, field),
                modifier = GlanceModifier.padding(top = 2.dp),
                style = TextStyle(color = WidgetMutedTextProvider, fontSize = labelSp(10f), fontWeight = FontWeight.Medium),
                maxLines = 1,
            )
            Text(
                text = state.lastUpdatedLabel(context, compact = true),
                modifier = GlanceModifier.padding(top = 1.dp),
                style = TextStyle(color = WidgetPercentMutedProvider, fontSize = labelSp(8f), fontWeight = FontWeight.Medium),
                maxLines = 1,
            )
        }
        WidgetRefreshControl(context, state)
        Spacer(GlanceModifier.width(6.dp))
        if (field == null) {
            EmptyFieldsHint(context, modifier = GlanceModifier.padding(end = 6.dp))
        } else {
            FieldValueColumn(
                context, field, valueSizeSp = 30, alignment = Alignment.Horizontal.End,
                modifier = GlanceModifier.padding(end = 10.dp),
            )
        }
    }
}

@Composable
private fun FourByOneContent(context: Context, state: WidgetQuotaState) {
    val fields = state.displayedFields(WidgetLayoutVariant.FourByOne)
    Column(modifier = GlanceModifier.fillMaxWidth()) {
        WidgetHeaderRow(context, state)
        Row(
            modifier = GlanceModifier.fillMaxWidth().padding(top = 2.dp),
            verticalAlignment = Alignment.Vertical.CenterVertically,
        ) {
            FieldCellOrHint(context, fields.getOrNull(0))
            Spacer(GlanceModifier.width(8.dp))
            VerticalDivider()
            Spacer(GlanceModifier.width(8.dp))
            FieldCellOrHint(context, fields.getOrNull(1))
        }
    }
}

/**
 * Rows to draw for a multi-row variant. Two-row sizes always keep their familiar 2-row grid; taller
 * sizes add rows only as configured fields need them, so a large widget with few slots shows
 * roomier cells instead of a column of "no more fields" hints.
 */
internal fun WidgetLayoutVariant.rowsToDraw(fieldCount: Int): Int {
    val neededRows = if (isWide) {
        (fieldCount + 1) / 2
    } else {
        // The first narrow row holds the header next to one field; later rows hold two.
        1 + fieldCount / 2
    }
    return neededRows.coerceIn(minOf(2, rows), rows)
}

// ---------- Narrow (3 columns): header + 1 field on the first row, then 2 fields per row ----------
@Composable
private fun NarrowGridContent(context: Context, state: WidgetQuotaState, variant: WidgetLayoutVariant) {
    val fields = state.displayedFields(variant)
    val rows = variant.rowsToDraw(fields.size)
    Column(modifier = GlanceModifier.fillMaxSize()) {
        Row(
            modifier = GlanceModifier.fillMaxWidth().defaultWeight(),
            verticalAlignment = Alignment.Vertical.CenterVertically,
        ) {
            QuadrantHeader(context, state, GlanceModifier.defaultWeight())
            SoftColumnDivider()
            GridFieldCell(context, fields.getOrNull(0), GlanceModifier.defaultWeight(), stacked = true)
        }
        for (row in 1 until rows) {
            val first = 1 + (row - 1) * 2
            SoftRowDivider()
            Row(
                modifier = GlanceModifier.fillMaxWidth().defaultWeight(),
                verticalAlignment = Alignment.Vertical.CenterVertically,
            ) {
                GridFieldCell(context, fields.getOrNull(first), GlanceModifier.defaultWeight(), stacked = true)
                SoftColumnDivider()
                GridFieldCell(context, fields.getOrNull(first + 1), GlanceModifier.defaultWeight(), stacked = true)
            }
        }
    }
}

// ---------- Wide (4 columns): full-width header + 2 fields per row ----------
@Composable
private fun WideGridContent(context: Context, state: WidgetQuotaState, variant: WidgetLayoutVariant) {
    val fields = state.displayedFields(variant)
    val rows = variant.rowsToDraw(fields.size)
    Column(modifier = GlanceModifier.fillMaxSize()) {
        // Grid uses a small outer inset to fill, but the header sits in the top rounded corners,
        // so give it extra horizontal + top inset to keep account/status inside the card.
        WidgetHeaderRow(context, state, GlanceModifier.padding(horizontal = 8.dp).padding(top = 6.dp))
        Spacer(GlanceModifier.height(6.dp))
        for (row in 0 until rows) {
            if (row > 0) SoftRowDivider()
            Row(
                modifier = GlanceModifier.fillMaxWidth().defaultWeight(),
                verticalAlignment = Alignment.Vertical.CenterVertically,
            ) {
                GridFieldCell(context, fields.getOrNull(row * 2), GlanceModifier.defaultWeight())
                SoftColumnDivider()
                GridFieldCell(context, fields.getOrNull(row * 2 + 1), GlanceModifier.defaultWeight())
            }
        }
    }
}

/** Short, low-contrast vertical hairline between two columns — echoes the 4x1 divider. */
@Composable
private fun SoftColumnDivider() {
    Box(
        modifier = GlanceModifier.width(1.dp).height(46.dp).background(WidgetDividerSoftProvider),
    ) {}
}

/** Inset, low-contrast horizontal hairline between two rows — suggests the split without boxing. */
@Composable
private fun SoftRowDivider() {
    Box(modifier = GlanceModifier.fillMaxWidth().padding(horizontal = 28.dp)) {
        Box(
            modifier = GlanceModifier.fillMaxWidth().height(1.dp).background(WidgetDividerSoftProvider),
        ) {}
    }
}

@Composable
private fun WidgetHeaderRow(
    context: Context,
    state: WidgetQuotaState,
    modifier: GlanceModifier = GlanceModifier,
) {
    Row(
        // Inset from the card's rounded corners so the account name / status don't hug the edge.
        modifier = modifier.fillMaxWidth().padding(horizontal = 6.dp),
        verticalAlignment = Alignment.Vertical.CenterVertically,
    ) {
        WidgetBrandIcon(state, sizeDp = 18)
        Text(
            text = state.privacySafeTitle(),
            modifier = GlanceModifier.defaultWeight(),
            style = TextStyle(color = WidgetTextProvider, fontSize = headerSp(12f), fontWeight = FontWeight.Medium),
            maxLines = 1,
        )
        Text(
            text = state.statusLabel(context),
            style = TextStyle(color = state.tone.statusAccentProvider(), fontSize = headerSp(10f), fontWeight = FontWeight.Medium),
            maxLines = 1,
        )
        Spacer(GlanceModifier.width(8.dp))
        Text(
            text = state.lastUpdatedLabel(context),
            style = TextStyle(color = WidgetPercentMutedProvider, fontSize = headerSp(8f), fontWeight = FontWeight.Medium),
            maxLines = 1,
        )
        Spacer(GlanceModifier.width(3.dp))
        WidgetRefreshControl(context, state)
    }
}

@Composable
private fun QuadrantHeader(context: Context, state: WidgetQuotaState, modifier: GlanceModifier) {
    // Centered to match the stacked field cells; account name stays single-line (ellipsized) so a
    // long name can't wrap and shove the layout around.
    Box(
        modifier = modifier.fillMaxHeight().padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.Horizontal.CenterHorizontally) {
            Row(verticalAlignment = Alignment.Vertical.CenterVertically) {
                WidgetBrandIcon(state, sizeDp = 16)
                Text(
                    text = state.privacySafeTitle(),
                    style = TextStyle(color = WidgetTextProvider, fontSize = headerSp(12f), fontWeight = FontWeight.Medium),
                    maxLines = 1,
                )
            }
            Text(
                text = state.statusLabel(context),
                modifier = GlanceModifier.padding(top = 4.dp),
                style = TextStyle(color = state.tone.statusAccentProvider(), fontSize = headerSp(10f), fontWeight = FontWeight.Medium),
                maxLines = 1,
            )
            Text(
                text = state.lastUpdatedLabel(context),
                modifier = GlanceModifier.padding(top = 2.dp),
                style = TextStyle(color = WidgetPercentMutedProvider, fontSize = headerSp(8f), fontWeight = FontWeight.Medium),
                maxLines = 1,
            )
            WidgetRefreshControl(context, state)
        }
    }
}

@Composable
private fun WidgetRefreshControl(context: Context, state: WidgetQuotaState) {
    val accountIds = state.refreshAccountIds.filter(String::isNotBlank).distinct()
    if (accountIds.isEmpty()) return
    Image(
        provider = ImageProvider(R.drawable.ic_action_refresh),
        contentDescription = context.getString(R.string.widget_refresh),
        modifier = GlanceModifier
            .width(24.dp)
            .height(24.dp)
            .padding(5.dp)
            .clickable(
                actionSendBroadcast(WidgetRefreshReceiver.refreshIntent(context, accountIds)),
            ),
        colorFilter = ColorFilter.tint(WidgetMutedTextProvider),
    )
}

internal fun WidgetQuotaState.privacySafeTitle(): String = providerName

/**
 * Grid field cell mirroring the 4x1 card: label/reset on the left, the big value pushed to the
 * right edge so the cell fills its width instead of leaving the right side empty.
 */
@Composable
private fun GridFieldCell(
    context: Context,
    field: WidgetField?,
    modifier: GlanceModifier,
    stacked: Boolean = false,
) {
    if (field == null) {
        Box(
            modifier = modifier.fillMaxHeight().padding(horizontal = 12.dp),
            contentAlignment = Alignment.Center,
        ) {
            EmptyFieldsHint(context)
        }
        return
    }
    if (stacked) {
        // Narrow (3-col) cells: label / big value / reset stacked and centered, so the value
        // fills the cell width instead of leaving the right side empty. Use the bare reset time
        // (no "Reset" prefix) and minimal padding so the label/time aren't ellipsized.
        Box(
            modifier = modifier.fillMaxHeight().padding(horizontal = 4.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.Horizontal.CenterHorizontally) {
                Text(
                    text = field.titleText(context),
                    style = TextStyle(color = WidgetMutedTextProvider, fontSize = labelSp(9f), fontWeight = FontWeight.Medium),
                    maxLines = 1,
                )
                Text(
                    text = field.valueText(context),
                    modifier = GlanceModifier.padding(top = 2.dp),
                    style = TextStyle(color = field.tone.percentProvider(), fontSize = valueSp(30f), fontWeight = FontWeight.Bold),
                    maxLines = 1,
                )
                WidgetUsageBar(context, field)
                Text(
                    text = field.compactResetTime(context).orEmpty(),
                    modifier = GlanceModifier.padding(top = 1.dp),
                    style = TextStyle(color = field.resetTextProvider(), fontSize = resetSp(9f), fontWeight = FontWeight.Medium),
                    maxLines = 1,
                )
            }
        }
        return
    }
    Column(
        modifier = modifier.fillMaxHeight().padding(horizontal = 12.dp),
        verticalAlignment = Alignment.Vertical.CenterVertically,
    ) {
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Vertical.CenterVertically) {
            Column(modifier = GlanceModifier.defaultWeight(), verticalAlignment = Alignment.Vertical.CenterVertically) {
                Text(
                    text = field.titleText(context),
                    style = TextStyle(color = WidgetMutedTextProvider, fontSize = labelSp(9f), fontWeight = FontWeight.Medium),
                    maxLines = 1,
                )
                // Blank reset slot kept for height parity so big numbers line up across cells.
                Text(
                    text = field.resetLine(context).orEmpty(),
                    modifier = GlanceModifier.padding(top = 1.dp),
                    style = TextStyle(color = field.resetTextProvider(), fontSize = resetSp(9f), fontWeight = FontWeight.Medium),
                    maxLines = 1,
                )
            }
            Spacer(GlanceModifier.width(6.dp))
            Text(
                text = field.valueText(context),
                style = TextStyle(color = field.tone.percentProvider(), fontSize = valueSp(28f), fontWeight = FontWeight.Bold),
                maxLines = 1,
            )
        }
        WidgetUsageBar(context, field)
    }
}

/** 4×1 / 4×2 中一格：左标题/重置 + 右大数字；无字段则提示。 */
@Composable
private fun RowScope.FieldCellOrHint(context: Context, field: WidgetField?) {
    if (field == null) {
        Box(modifier = GlanceModifier.defaultWeight(), contentAlignment = Alignment.Center) {
            EmptyFieldsHint(context)
        }
        return
    }
    Row(
        modifier = GlanceModifier.defaultWeight(),
        verticalAlignment = Alignment.Vertical.CenterVertically,
    ) {
        Column(modifier = GlanceModifier.defaultWeight()) {
            Text(
                text = field.titleText(context),
                style = TextStyle(color = WidgetMutedTextProvider, fontSize = labelSp(9f), fontWeight = FontWeight.Medium),
                maxLines = 1,
            )
            // Blank reset slot kept for height parity so big numbers line up across cells.
            Text(
                text = field.resetLine(context).orEmpty(),
                modifier = GlanceModifier.padding(top = 1.dp),
                style = TextStyle(color = field.resetTextProvider(), fontSize = resetSp(9f), fontWeight = FontWeight.Medium),
                maxLines = 1,
            )
        }
        Spacer(GlanceModifier.width(4.dp))
        Text(
            text = field.valueText(context),
            style = TextStyle(color = field.tone.percentProvider(), fontSize = valueSp(28f), fontWeight = FontWeight.Bold),
            maxLines = 1,
        )
    }
}

@Composable
private fun FieldValueColumn(
    context: Context,
    field: WidgetField,
    valueSizeSp: Int,
    alignment: Alignment.Horizontal,
    modifier: GlanceModifier = GlanceModifier,
) {
    Column(modifier = modifier, horizontalAlignment = alignment, verticalAlignment = Alignment.Vertical.CenterVertically) {
        Text(
            text = field.titleText(context),
            style = TextStyle(color = WidgetMutedTextProvider, fontSize = labelSp(8f), fontWeight = FontWeight.Medium),
            maxLines = 1,
        )
        Text(
            text = field.valueText(context),
            style = TextStyle(color = field.tone.percentProvider(), fontSize = valueSp(valueSizeSp.toFloat()), fontWeight = FontWeight.Bold),
            maxLines = 1,
        )
    }
}

@Composable
private fun VerticalDivider() {
    Box(modifier = GlanceModifier.width(1.dp).height(34.dp).background(WidgetDividerProvider)) {}
}

@Composable
private fun EmptyFieldsHint(context: Context, modifier: GlanceModifier = GlanceModifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.Horizontal.CenterHorizontally) {
        Text(
            text = context.getString(R.string.widget_no_more_fields),
            style = TextStyle(color = WidgetMutedTextProvider, fontSize = 8.sp, fontWeight = FontWeight.Medium),
            maxLines = 2,
        )
        Text(
            text = context.getString(R.string.widget_no_more_fields_hint),
            style = TextStyle(color = WidgetPercentMutedProvider, fontSize = 8.sp, fontWeight = FontWeight.Medium),
            maxLines = 2,
        )
    }
}

@Composable
private fun UnconfiguredWidgetContent(context: Context, state: WidgetQuotaState) {
    Column(
        modifier = GlanceModifier.fillMaxSize(),
        verticalAlignment = Alignment.Vertical.CenterVertically,
        horizontalAlignment = Alignment.Horizontal.CenterHorizontally,
    ) {
        WidgetBrandIcon(state, sizeDp = 22)
        Spacer(GlanceModifier.height(6.dp))
        Text(
            text = context.getString(R.string.widget_unconfigured_title),
            style = TextStyle(color = WidgetTextProvider, fontSize = 12.sp, fontWeight = FontWeight.Bold),
            maxLines = 1,
        )
        Spacer(GlanceModifier.height(2.dp))
        Text(
            text = context.getString(
                if (state.hasAccounts) R.string.widget_unconfigured_hint else R.string.widget_no_accounts_hint,
            ),
            style = TextStyle(color = WidgetMutedTextProvider, fontSize = 9.sp, fontWeight = FontWeight.Medium),
            maxLines = 1,
        )
        // Always tell users the configure gesture. Keeps the same two-sub-line height budget as the old
        // maxLines=2 hint (context line + this line), so it doesn't overflow short widgets.
        Text(
            text = context.getString(R.string.widget_long_press_to_configure),
            style = TextStyle(color = WidgetPercentMutedProvider, fontSize = 9.sp, fontWeight = FontWeight.Medium),
            maxLines = 1,
        )
    }
}

@Composable
private fun WidgetBrandIcon(state: WidgetQuotaState, sizeDp: Int) {
    val iconRes = state.providerIconRes ?: return
    Image(
        provider = ImageProvider(iconRes),
        contentDescription = null,
        modifier = GlanceModifier.width(sizeDp.dp).height(sizeDp.dp),
        colorFilter = ColorFilter.tint(WidgetTextProvider),
    )
    Spacer(modifier = GlanceModifier.width(6.dp))
}

private fun WidgetField.titleResId(): Int =
    app.quotatrail.presentation.quota.quotaWindowLabelRes(windowId)

private fun WidgetField.titleText(context: Context): String {
    val limit = context.getString(titleResId())
    return providerName?.takeIf(String::isNotBlank)?.let { "$it · $limit" } ?: limit
}

private fun WidgetField.valueText(context: Context): String =
    if (isBalance) {
        app.quotatrail.presentation.quota.formatProviderBalance(balanceAmount, balanceCurrency)
            ?: context.getString(R.string.widget_percent_unavailable)
    } else {
        percent?.let { context.getString(R.string.widget_percent_format, it) }
            ?: context.getString(R.string.widget_percent_unavailable)
    }

private fun WidgetField.resetLine(context: Context): String? =
    resetAt?.let { context.getString(R.string.widget_reset_at_compact_format, it.formatShortDateTime(context)) }

/** Bare reset stamp (short date + time) without the "Reset" prefix — for the narrow header/grid cells. */
private fun WidgetField.compactResetTime(context: Context): String? =
    resetAt?.formatShortDateTime(context)

/** Display options of the widget being drawn; read through [labelSp], [valueSp], [resetSp]. */
internal val LocalWidgetDisplayOptions = staticCompositionLocalOf { WidgetDisplayOptions() }

@Composable
private fun labelSp(base: Float): TextUnit = (base * LocalWidgetDisplayOptions.current.labelScale).sp

/** Header text follows the label size but grows at most 20%, so the header row keeps its title. */
@Composable
private fun headerSp(base: Float): TextUnit =
    (base * LocalWidgetDisplayOptions.current.labelScale.coerceAtMost(HEADER_MAX_SCALE)).sp

private const val HEADER_MAX_SCALE = 1.2f

@Composable
private fun valueSp(base: Float): TextUnit = (base * LocalWidgetDisplayOptions.current.valueScale).sp

@Composable
private fun resetSp(base: Float): TextUnit = (base * LocalWidgetDisplayOptions.current.resetScale).sp

/**
 * Usage bar under a slot's value: fill = used share, tick = elapsed share of the window. Hidden
 * for balances, unknown values and when turned off in the widget settings.
 */
@Composable
private fun WidgetUsageBar(context: Context, field: WidgetField) {
    if (!LocalWidgetDisplayOptions.current.showUsageBar || field.isBalance) return
    val remaining = field.percent ?: return
    // Two slots per row in every layout that draws a bar; the bitmap is scaled to the cell width.
    val widthDp = (LocalSize.current.width.value / 2f - USAGE_BAR_CELL_INSET_DP).coerceAtLeast(40f)
    Image(
        provider = ImageProvider(
            WidgetUsageBarRenderer.render(
                context = context,
                usedPercent = 100 - remaining,
                elapsedFraction = QuotaWindowPace.elapsedFraction(field.windowId, field.resetAt),
                widthDp = widthDp,
            ),
        ),
        contentDescription = null,
        modifier = GlanceModifier.fillMaxWidth().height(WidgetUsageBarRenderer.HEIGHT_DP.dp).padding(top = 1.dp),
        contentScale = ContentScale.FillBounds,
    )
}

private const val USAGE_BAR_CELL_INSET_DP = 24f

/** Reset text tint: muted until the reset is under 3 days away, then yellow, orange and red. */
private fun WidgetField.resetTextProvider(now: Instant = Instant.now()): UnitColorProvider =
    when (ResetUrgency.of(windowId, resetAt, now)) {
        ResetUrgency.None -> WidgetMutedTextProvider
        ResetUrgency.Soon -> ColorProvider(day = Color(0xFF8A6D00), night = Color(0xFFFFD866))
        ResetUrgency.Sooner -> ColorProvider(day = Color(0xFFB96517), night = Color(0xFFFFB86A))
        ResetUrgency.Imminent -> ColorProvider(day = Color(0xFFB54444), night = Color(0xFFFF8A84))
    }

/** Shortest reset text for compact cells: the time when it is within a day, else the date. */
private fun WidgetField.cellResetText(context: Context, now: Instant = Instant.now()): String? {
    val reset = resetAt ?: return null
    if (reset.isBefore(now.plus(java.time.Duration.ofHours(24)))) return reset.formatShortTime(context)
    val locale = context.resources.configuration.locales[0]
    return DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "Md"), locale)
        .withZone(ZoneId.systemDefault())
        .format(reset)
}

private fun WidgetQuotaState.headerStatusResetLine(context: Context, field: WidgetField?): String {
    val status = context.getString(statusLabelResId())
    // Bare reset time (no "Reset" prefix) so the enlarged 3x1 secondary line stays on one line.
    val reset = field?.compactResetTime(context)
    return if (reset != null) context.getString(R.string.widget_provider_status_line_format, status, reset) else status
}

private fun WidgetQuotaState.statusLabel(context: Context): String = context.getString(statusLabelResId())

internal fun WidgetQuotaState.lastUpdatedLabel(context: Context, compact: Boolean = false): String {
    val formatted = lastUpdatedAt?.let { updatedAt ->
        if (compact) updatedAt.formatShortTime(context) else updatedAt.formatShortDateTime(context)
    }
    return formatted?.let { context.getString(R.string.widget_last_updated_format, it) }
        ?: context.getString(R.string.widget_last_updated_unavailable)
}

private fun WidgetQuotaState.launchIntent(context: Context): Intent =
    Intent(context, QuotaTrailActivity::class.java).apply {
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        val launchDestination = when (clickTarget) {
            WidgetClickTarget.Home -> QuotaTrailLaunchDestination.Home
            WidgetClickTarget.AddAccount -> QuotaTrailLaunchDestination.AddAccount
        }
        putExtra(QuotaTrailDestination.EXTRA_LAUNCH_DESTINATION, launchDestination.value)
    }

internal fun WidgetQuotaState.statusLabelResId(): Int =
    when (status) {
        WidgetQuotaStatus.NoAccount -> R.string.widget_connect_codex
        WidgetQuotaStatus.Fresh -> when (tone) {
            WidgetQuotaTone.Danger -> R.string.home_quota_status_warning
            WidgetQuotaTone.Warning -> R.string.home_quota_status_caution
            WidgetQuotaTone.Success -> R.string.home_quota_status_normal
            WidgetQuotaTone.Neutral -> R.string.home_quota_status_unavailable
        }
        WidgetQuotaStatus.PossiblyStale -> R.string.widget_status_possibly_stale
        WidgetQuotaStatus.Expired -> R.string.widget_status_expired
        WidgetQuotaStatus.AuthRequired -> R.string.widget_status_auth_required
        WidgetQuotaStatus.ErrorWithLastKnownGood -> R.string.widget_status_refresh_failed
        WidgetQuotaStatus.NoData -> R.string.widget_status_no_data
    }

// Status label accent per tone (day = readable-on-light, night = pastel-on-dark).
internal fun WidgetQuotaTone.statusAccentProvider(): UnitColorProvider = when (this) {
    WidgetQuotaTone.Neutral -> ColorProvider(day = Color(0xFF3154D5), night = Color(0xFFAFC6FF))
    WidgetQuotaTone.Success -> ColorProvider(day = Color(0xFF1F7A63), night = Color(0xFF62D4B3))
    WidgetQuotaTone.Warning -> ColorProvider(day = Color(0xFFB96517), night = Color(0xFFFFB86A))
    WidgetQuotaTone.Danger  -> ColorProvider(day = Color(0xFFB54444), night = Color(0xFFFF8A84))
}

// Big value color per tone: Neutral follows muted ink, Success follows ink, Warning/Danger keep hue.
internal fun WidgetQuotaTone.percentProvider(): UnitColorProvider = when (this) {
    WidgetQuotaTone.Neutral -> WidgetPercentMutedProvider
    WidgetQuotaTone.Success -> WidgetTextProvider
    WidgetQuotaTone.Warning -> ColorProvider(day = Color(0xFFB96517), night = Color(0xFFFFB86A))
    WidgetQuotaTone.Danger  -> ColorProvider(day = Color(0xFFB54444), night = Color(0xFFFF8A84))
}

internal fun WidgetQuotaTone.statusAccentArgb(): Int = when (this) {
    WidgetQuotaTone.Neutral -> 0xFF3154D5.toInt()
    WidgetQuotaTone.Success -> 0xFF1F7A63.toInt()
    WidgetQuotaTone.Warning -> 0xFFE7852F.toInt()
    WidgetQuotaTone.Danger  -> 0xFFB54444.toInt()
}

private fun Instant.formatShortDateTime(context: Context): String {
    val locale = context.resources.configuration.locales[0]
    // Short month/day + time, without the year — a quota reset is always near-term, so the year is
    // noise. getBestDateTimePattern keeps the date-field order and 12/24h hour cycle locale-correct.
    val pattern = DateFormat.getBestDateTimePattern(locale, "Mdjm")
    return DateTimeFormatter.ofPattern(pattern, locale)
        .withZone(ZoneId.systemDefault())
        .format(this)
}

private fun Instant.formatShortTime(context: Context): String {
    val locale = context.resources.configuration.locales[0]
    val pattern = DateFormat.getBestDateTimePattern(locale, "jm")
    return DateTimeFormatter.ofPattern(pattern, locale)
        .withZone(ZoneId.systemDefault())
        .format(this)
}

private fun WidgetLayoutVariant.horizontalContentPadding() = when (this) {
    WidgetLayoutVariant.ThreeByOne -> 16.dp
    WidgetLayoutVariant.FourByOne -> 16.dp
    // Grid variants: small outer inset (cells supply their own inner padding) so the
    // 田字格 dividers reach close to the card edges and the grid fills the space.
    WidgetLayoutVariant.ThreeByTwo,
    WidgetLayoutVariant.ThreeByThree,
    WidgetLayoutVariant.ThreeByFour,
    -> 6.dp
    WidgetLayoutVariant.FourByTwo,
    WidgetLayoutVariant.FourByThree,
    WidgetLayoutVariant.FourByFour,
    -> 8.dp
}

private fun WidgetLayoutVariant.verticalContentPadding() = when (this) {
    WidgetLayoutVariant.ThreeByOne -> 8.dp
    WidgetLayoutVariant.FourByOne -> 9.dp
    WidgetLayoutVariant.ThreeByTwo,
    WidgetLayoutVariant.FourByTwo,
    WidgetLayoutVariant.ThreeByThree,
    WidgetLayoutVariant.FourByThree,
    WidgetLayoutVariant.ThreeByFour,
    WidgetLayoutVariant.FourByFour,
    -> 8.dp
}

// Day/night text + divider providers. Glance auto-swaps the matching value host-side on API 31+
private val WidgetTextProvider = ColorProvider(day = Color(0xFF1A1C1E), night = Color(0xFFF0EEE8))
private val WidgetMutedTextProvider = ColorProvider(day = Color(0xFF5F6065), night = Color(0xFFB8B5AE))
private val WidgetPercentMutedProvider = ColorProvider(day = Color(0xFF7A797F), night = Color(0xFF8B8984))
private val WidgetDividerProvider = ColorProvider(day = Color(0xFFD1CBC0), night = Color(0xFF4A4A51))
private val WidgetDividerSoftProvider = ColorProvider(day = Color(0xFFE8E3D9), night = Color(0xFF303138))
