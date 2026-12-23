package app.waterreminder

import org.junit.Assert.assertEquals
import org.junit.Test

class HydrationUnitsTest {

    @Test
    fun formatVolumeMetricAndOz() {
        assertEquals("250 ml", HydrationUnits.formatVolume(250, VolumeUnit.ML))
        assertEquals("8.5 oz", HydrationUnits.formatVolume(250, VolumeUnit.OZ))
        assertEquals("17 oz", HydrationUnits.formatVolume(500, VolumeUnit.OZ))
    }

    @Test
    fun formatTotalMetricAndOz() {
        assertEquals("2.5 L", HydrationUnits.formatTotal(2500L, VolumeUnit.ML))
        assertEquals("85 oz", HydrationUnits.formatTotal(2500L, VolumeUnit.OZ))
    }
}
