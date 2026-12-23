package app.waterreminder

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import java.time.LocalDate

class WaterTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refreshTile()
    }

    override fun onClick() {
        super.onClick()
        if (Scheduler.isEnabled(this)) {
            Scheduler.disable(this)
        } else {
            if (Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
            ) {
                qsTile?.apply {
                    state = Tile.STATE_INACTIVE
                    if (Build.VERSION.SDK_INT >= 29) {
                        subtitle = getString(R.string.tile_needs_permission)
                    }
                    updateTile()
                }
                return
            }
            Scheduler.enable(this)
        }
        refreshTile()
    }

    private fun refreshTile() {
        val tile = qsTile ?: return
        val on = Scheduler.isEnabled(this)
        val settings = SettingsStore(this).load()
        val today = LocalDate.now()
        val todayMl = HydrationStore(this).load(today)[today]?.ml ?: 0

        tile.icon = Icon.createWithResource(this, R.drawable.ic_drop)
        tile.label = getString(R.string.app_name)
        tile.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= 29) {
            val status = getString(if (on) R.string.pill_on else R.string.pill_off)
            tile.subtitle = "$status • ${HydrationUnits.formatVolume(todayMl, settings.unit)}"
        }
        tile.updateTile()
    }
}
