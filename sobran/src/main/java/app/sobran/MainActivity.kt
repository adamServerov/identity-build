package app.sobran

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import app.sobran.ui.AppTheme
import app.sobran.ui.MainScreen

class MainActivity : ComponentActivity() {
    private val vm: AppVm by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Notifier.schedule(this)
        if (PcServer.alwaysOn(this)) PcServer.start(this)
        setContent {
            AppTheme { MainScreen(vm) }
        }
    }

    override fun onStop() {
        super.onStop()
        vm.flush()
    }
}
