package app.sobran.ultra

import android.app.Application
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import app.sobran.AppVm
import app.sobran.Hub
import app.sobran.data.L

/** Quick-settings tile: start or stop the focus timer without opening the app. */
class FocusTile : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        refresh()
    }

    override fun onClick() {
        super.onClick()
        Hub.init(this)
        if (!app.sobran.data.License.pro(Hub.state.value)) { refresh(); return }
        val vm = AppVm(application as Application)
        val t = Hub.state.value.tracker.timer
        if (t != null && t.running) vm.timerStop() else vm.timerStart(t?.habitId, if (t == null) Hub.state.value.tracker.focusPlanMin else null)
        Hub.flush()
        refresh()
    }

    private fun refresh() {
        Hub.init(this)
        val t = Hub.state.value.tracker.timer
        qsTile?.apply {
            state = if (t != null && t.running) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            label = if (!app.sobran.data.License.pro(Hub.state.value)) L("Фокус · Ultra", "Focus · Ultra") else if (t != null && t.running) L("Фокус идёт", "Focus on") else L("Фокус", "Focus")
            updateTile()
        }
    }
}
