package app.sobran

import android.os.Bundle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import app.sobran.ui.AppTheme
import app.sobran.ui.LockScreen
import app.sobran.ui.MainScreen

// FragmentActivity: needed for the fingerprint / face prompt (Sobran Ultra's app lock)
class MainActivity : FragmentActivity() {
    private val vm: AppVm by viewModels()
    private var locked by mutableStateOf(false)
    private var stoppedAt = 0L
    private fun lockOn() = BuildConfig.ULTRA && vm.store.value.settings.lockOn

    override fun onResume() {
        super.onResume()
        Hub.init(this)
        Hub.newDay()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Notifier.schedule(this)
        if (!BuildConfig.PLAY && PcServer.alwaysOn(this)) PcServer.start(this)
        locked = lockOn()
        setContent {
            AppTheme {
                if (locked && lockOn()) LockScreen(vm.store.value.settings.lockPin) { locked = false } else MainScreen(vm)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (lockOn() && stoppedAt > 0 && System.currentTimeMillis() - stoppedAt > 30_000) locked = true
    }

    override fun onStop() {
        super.onStop()
        stoppedAt = System.currentTimeMillis()
        vm.flush()
    }
}
