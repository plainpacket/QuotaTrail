package app.quotatrail.surfaces.widget

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp

enum class WidgetLayoutVariant(
    /**
     * Reference size handed to [androidx.glance.appwidget.SizeMode.Responsive]. Glance picks the
     * largest reference that still fits the available space, so these must be spaced to the actual
     * rendered sizes of each cell span — not the declared minimums. A 3-column box on a typical
     * launcher is ~250-280dp wide, so the 4-column references sit well above that (300dp) to avoid
     * a roomy 3-column widget being matched to a 4-column layout. Likewise a 1-row box is ~100dp
     * tall and each extra row adds ~100-120dp (2 rows ~200-240dp, 3 rows ~300-360dp, 4 rows
     * ~400-480dp), so the 2/3/4-row references sit at 150/270/390dp: just above the largest box
     * of the row count below.
     */
    val referenceSize: DpSize,
    /** Number of field rows below the header (wide) or including the header row (narrow). */
    val rows: Int,
    /** Maximum number of fields this size shows, taken in configured order. */
    val fieldCapacity: Int,
) {
    ThreeByOne(DpSize(width = 180.dp, height = 60.dp), rows = 1, fieldCapacity = 1),
    FourByOne(DpSize(width = 300.dp, height = 60.dp), rows = 1, fieldCapacity = 2),
    ThreeByTwo(DpSize(width = 180.dp, height = 150.dp), rows = 2, fieldCapacity = 3),
    FourByTwo(DpSize(width = 300.dp, height = 150.dp), rows = 2, fieldCapacity = 4),
    ThreeByThree(DpSize(width = 180.dp, height = 270.dp), rows = 3, fieldCapacity = 5),
    FourByThree(DpSize(width = 300.dp, height = 270.dp), rows = 3, fieldCapacity = 6),
    ThreeByFour(DpSize(width = 180.dp, height = 390.dp), rows = 4, fieldCapacity = 7),
    FourByFour(DpSize(width = 300.dp, height = 390.dp), rows = 4, fieldCapacity = 8);

    val isWide: Boolean get() = referenceSize.width >= WIDE_THRESHOLD

    /**
     * Compact grid used when more slots are configured than [fieldCapacity] shows. Cells keep the
     * regular grid's text sizes; the grid fits more by dropping the vertical whitespace between
     * rows, so a two-row widget holds three rows of slots and taller widgets four. It always has
     * two columns, even when wide, so slots configured as pairs (one account's 5-hour and weekly
     * windows) stay side by side on one row. A two-row widget then shows six slots.
     */
    val compactColumns: Int get() = COMPACT_COLUMNS

    val compactRows: Int
        get() = when (rows) {
            1 -> 1
            2 -> 3
            else -> 4
        }

    val compactCapacity: Int get() = minOf(WIDGET_MAX_FIELDS, compactColumns * compactRows)

    /**
     * The 3×1 size has no room for a grid; every other size switches once slots overflow, as long
     * as the grid actually holds more than the regular layout.
     */
    fun usesCompactGrid(fieldCount: Int): Boolean =
        this != ThreeByOne && fieldCount > fieldCapacity && compactCapacity > fieldCapacity

    fun visibleFieldCount(fieldCount: Int): Int =
        minOf(fieldCount, if (usesCompactGrid(fieldCount)) compactCapacity else fieldCapacity)

    companion object {
        private const val COMPACT_COLUMNS = 2

        /** Reference set for SizeMode.Responsive: one per variant. */
        val referenceSizes: Set<DpSize> = entries.map { it.referenceSize }.toSet()

        // Thresholds sit between neighbouring reference widths/heights so fromSize() maps every
        // reference size back to its own variant.
        private val WIDE_THRESHOLD = 250.dp
        private val TWO_ROW_THRESHOLD = 110.dp
        private val THREE_ROW_THRESHOLD = 210.dp
        private val FOUR_ROW_THRESHOLD = 330.dp

        fun fromSize(size: DpSize): WidgetLayoutVariant {
            val wide = size.width >= WIDE_THRESHOLD
            val rows = when {
                size.height >= FOUR_ROW_THRESHOLD -> 4
                size.height >= THREE_ROW_THRESHOLD -> 3
                size.height >= TWO_ROW_THRESHOLD -> 2
                else -> 1
            }
            return entries.first { it.rows == rows && (it.referenceSize.width >= WIDE_THRESHOLD) == wide }
        }
    }
}
