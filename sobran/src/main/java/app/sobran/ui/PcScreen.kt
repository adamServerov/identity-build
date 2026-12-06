package app.sobran.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.sobran.PcServer
import kotlinx.coroutines.delay

@Composable
fun PcScreen() {
    val ctx = LocalContext.current
    val running by PcServer.running.collectAsState()
    val lastSeen by PcServer.lastSeen.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(running) { while (running) { now = System.currentTimeMillis(); delay(2000) } }
    val addresses = remember(running) { PcServer.addresses() }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            HeroCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("ПК-версия", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black)
                    Text(
                        "Таблица как в Excel на большом экране. Телефон и компьютер должны быть в одной Wi-Fi сети. " +
                            "Изменения видны в обе стороны примерно за секунду. Данные не уходят в интернет.",
                        color = Color.White,
                    )
                }
            }
        }
        if (!running) {
            item {
                Button(
                    onClick = { PcServer.start(ctx) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Palette.lime, contentColor = Color(0xFF14161B)),
                ) { Text("Включить ПК-версию", fontWeight = FontWeight.Bold) }
            }
        } else {
            item {
                Card(shape = RoundedCornerShape(22.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("1. На компьютере откройте в браузере:", style = MaterialTheme.typography.labelLarge)
                        if (addresses.isEmpty()) Text("Телефон не подключён к Wi-Fi.", color = Palette.red)
                        addresses.forEach { a -> Text(a, fontFamily = FontFamily.Monospace, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Palette.violet) }
                        Text("2. Введите код:", style = MaterialTheme.typography.labelLarge)
                        Box(Modifier.clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 16.dp, vertical = 8.dp)) {
                            Text(PcServer.pin, fontFamily = FontFamily.Monospace, fontSize = 32.sp, fontWeight = FontWeight.Black, letterSpacing = 6.sp)
                        }
                        val ago = (now - lastSeen) / 1000
                        Text(
                            if (lastSeen == 0L) "Компьютер ещё не подключался" else if (ago < 40) "Компьютер подключён" else "Последнее подключение $ago с назад",
                            color = if (lastSeen != 0L && ago < 40) Palette.green else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item {
                Text(
                    "Пока ПК-версия включена, в шторке висит уведомление. Новый код создаётся при каждом включении.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            item { OutlinedButton(onClick = { PcServer.stop(ctx) }, modifier = Modifier.fillMaxWidth()) { Text("Выключить") } }
        }
    }
}
