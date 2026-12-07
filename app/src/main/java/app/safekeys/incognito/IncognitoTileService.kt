package app.safekeys.incognito

import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import app.safekeys.R
import app.safekeys.data.AppState

/**
 * Quick Settings tile: one tap pauses monitoring for an hour, another tap resumes it.
 * Add it from the Quick Settings edit screen ("SafeKeys Incognito").
 */
class IncognitoTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        updateTile()
    }

    override fun onClick() {
        super.onClick()
        if (Incognito.isOn()) Incognito.stop(this) else Incognito.start(this, ONE_HOUR)
        updateTile()
    }

    private fun updateTile() {
        val tile = qsTile ?: return
        val on = Incognito.isOn()
        tile.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.icon = Icon.createWithResource(this, R.drawable.ic_incognito)
        tile.label = "Incognito"
        if (Build.VERSION.SDK_INT >= 29) {
            tile.subtitle = if (on) Incognito.untilText(AppState.settings.value.incognitoUntil) else "כבוי"
        }
        tile.updateTile()
    }

    private companion object {
        const val ONE_HOUR = 60 * 60_000L
    }
}
