package app.waterreminder

import java.util.Locale
import kotlin.math.roundToInt

enum class VolumeUnit { ML, OZ }

object HydrationUnits {
    const val ML_PER_OZ = 29.5735

    fun mlToOz(ml: Int): Double = ml / ML_PER_OZ

    fun formatVolume(ml: Int, unit: VolumeUnit): String = when (unit) {
        VolumeUnit.ML -> "$ml ml"
        VolumeUnit.OZ -> {
            val oz = mlToOz(ml)
            if (oz >= 10.0) "${oz.roundToInt()} oz"
            else String.format(Locale.US, "%.1f oz", oz)
        }
    }

    fun formatTotal(ml: Long, unit: VolumeUnit): String = when (unit) {
        VolumeUnit.ML -> String.format(Locale.US, "%.1f L", ml / 1000.0)
        VolumeUnit.OZ -> String.format(Locale.US, "%.0f oz", ml / ML_PER_OZ)
    }
}
