package app.papka

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import app.papka.ui.AppTheme
import app.papka.ui.MainScreen

class MainActivity : ComponentActivity() {
    private val vm: PapkaVm by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Notifier.schedule(this)
        setContent {
            AppTheme { MainScreen(vm) }
        }
    }

    override fun onStop() {
        super.onStop()
        vm.flush()
    }
}
