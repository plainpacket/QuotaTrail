package app.quotatrail.surfaces.widget

import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetLayoutVariantTest {
    @Test
    fun `each reference size round-trips to its own variant`() {
        // The SizeMode.Responsive reference set and fromSize() must agree: whichever
        // reference Glance hands back, fromSize() must resolve to that same variant.
        WidgetLayoutVariant.entries.forEach { variant ->
            assertEquals(variant, WidgetLayoutVariant.fromSize(variant.referenceSize))
        }
    }

    @Test
    fun `overflowing slots switch to a two column compact grid so two rows show six`() {
        WidgetLayoutVariant.entries.forEach { assertEquals(2, it.compactColumns) }
        assertEquals(false, WidgetLayoutVariant.FourByTwo.usesCompactGrid(4))
        assertEquals(true, WidgetLayoutVariant.FourByTwo.usesCompactGrid(5))
        assertEquals(6, WidgetLayoutVariant.FourByTwo.visibleFieldCount(8))
        assertEquals(6, WidgetLayoutVariant.ThreeByTwo.visibleFieldCount(8))
        assertEquals(false, WidgetLayoutVariant.FourByOne.usesCompactGrid(6))
        assertEquals(2, WidgetLayoutVariant.FourByOne.visibleFieldCount(6))
        assertEquals(8, WidgetLayoutVariant.FourByThree.visibleFieldCount(8))
        assertEquals(8, WidgetLayoutVariant.ThreeByThree.compactCapacity)
        assertEquals(8, WidgetLayoutVariant.ThreeByThree.visibleFieldCount(8))
        assertEquals(false, WidgetLayoutVariant.ThreeByOne.usesCompactGrid(6))
        assertEquals(1, WidgetLayoutVariant.ThreeByOne.visibleFieldCount(6))
    }

    @Test
    fun `field capacity matches variant`() {
        assertEquals(1, WidgetLayoutVariant.ThreeByOne.fieldCapacity)
        assertEquals(2, WidgetLayoutVariant.FourByOne.fieldCapacity)
        assertEquals(3, WidgetLayoutVariant.ThreeByTwo.fieldCapacity)
        assertEquals(4, WidgetLayoutVariant.FourByTwo.fieldCapacity)
        assertEquals(5, WidgetLayoutVariant.ThreeByThree.fieldCapacity)
        assertEquals(6, WidgetLayoutVariant.FourByThree.fieldCapacity)
        assertEquals(7, WidgetLayoutVariant.ThreeByFour.fieldCapacity)
        assertEquals(8, WidgetLayoutVariant.FourByFour.fieldCapacity)
        assertEquals(WIDGET_MAX_FIELDS, WidgetLayoutVariant.entries.maxOf { it.fieldCapacity })
    }

    @Test
    fun `taller references sit above the box of one row fewer`() {
        // A 2-row box can reach ~240dp and a 3-row box ~360dp on roomy launchers; the next
        // reference must stay above those so a widget is never given more rows than it has.
        assertTrue(WidgetLayoutVariant.FourByThree.referenceSize.height > 240.dp)
        assertTrue(WidgetLayoutVariant.FourByFour.referenceSize.height > 360.dp)
    }

    @Test
    fun `tall widgets draw only the rows their configured fields need`() {
        assertEquals(2, WidgetLayoutVariant.FourByFour.rowsToDraw(fieldCount = 2))
        assertEquals(3, WidgetLayoutVariant.FourByFour.rowsToDraw(fieldCount = 6))
        assertEquals(4, WidgetLayoutVariant.FourByFour.rowsToDraw(fieldCount = 8))
        assertEquals(2, WidgetLayoutVariant.FourByTwo.rowsToDraw(fieldCount = 1))
        assertEquals(2, WidgetLayoutVariant.ThreeByFour.rowsToDraw(fieldCount = 3))
        assertEquals(3, WidgetLayoutVariant.ThreeByFour.rowsToDraw(fieldCount = 4))
        assertEquals(4, WidgetLayoutVariant.ThreeByFour.rowsToDraw(fieldCount = 7))
    }

    @Test
    fun `four column reference is wide enough to exclude a roomy three column widget`() {
        // Regression: a 3-column widget's available width can comfortably exceed 250dp
        // (cells are often 80-90dp). The 4-column reference must sit above that so a
        // 3-column box is not matched to a 4-column layout (the "squished 4x1/4x2" bug).
        assertTrue(WidgetLayoutVariant.FourByOne.referenceSize.width >= 290.dp)
        assertTrue(WidgetLayoutVariant.FourByTwo.referenceSize.width >= 290.dp)
    }

    @Test
    fun `two row reference is tall enough to exclude a tall one row widget`() {
        // Same idea vertically: a single-row widget can be ~100dp tall, so the 2-row
        // reference must sit clearly above that.
        assertTrue(WidgetLayoutVariant.ThreeByTwo.referenceSize.height >= 140.dp)
        assertTrue(WidgetLayoutVariant.FourByTwo.referenceSize.height >= 140.dp)
    }

}
