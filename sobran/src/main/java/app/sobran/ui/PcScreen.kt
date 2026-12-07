package app.sobran.ui

import app.sobran.data.L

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
    val paired by PcServer.paired.collectAsState()
    var always by remember { androidx.compose.runtime.mutableStateOf(PcServer.alwaysOn(ctx)) }
    LaunchedEffect(Unit) { PcServer.refreshPaired(ctx) }

    LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            HeroCard {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(L("ПК-версия", "PC version"), color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black)
                    Text(
                        L("Таблица как в Excel на большом экране. Телефон и компьютер должны быть в одной Wi-Fi сети. ", "A spreadsheet-style view on a big screen. The phone and the computer must be on the same Wi-Fi. ") +
                            L("Изменения видны в обе стороны примерно за секунду. Данные не уходят в интернет.", "Changes show up both ways in about a second. Your data never goes to the internet."),
                        color = Color.White,
                    )
                }
            }
        }
        item {
            Card(shape = RoundedCornerShape(22.dp)) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(L("Программа для Windows", "Windows app"), fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    Text(
                        L("Установите «Собран» на компьютер (файл Sobran-Setup.exe). Он сам найдёт телефон в Wi-Fi. Код нужен только один раз, при первом подключении.",
                            "Install Sobran on the computer (the Sobran-Setup.exe file). It finds the phone on the Wi-Fi by itself. The code is needed only once, the first time."),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    SwitchRow(L("Включать вместе с приложением", "Turn on whenever the app opens"), always) { always = it; PcServer.setAlwaysOn(ctx, it) }
                    if (paired > 0) {
                        Text(L("Подключённых компьютеров: $paired", "Paired computers: $paired"), color = Palette.green, fontWeight = FontWeight.SemiBold)
                        androidx.compose.material3.TextButton(onClick = { PcServer.forgetComputers(ctx) }) { Text(L("Забыть все компьютеры", "Forget all computers")) }
                    }
                }
            }
        }
        if (!running) {
            item {
                Button(
                    onClick = { PcServer.start(ctx) },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = Palette.lime, contentColor = Color(0xFF14161B)),
                ) { Text(L("Включить ПК-версию", "Turn on the PC version"), fontWeight = FontWeight.Bold) }
            }
        } else {
            item {
                Card(shape = RoundedCornerShape(22.dp)) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(L("1. На компьютере откройте в браузере:", "1. On the computer, open in a browser:"), style = MaterialTheme.typography.labelLarge)
                        if (addresses.isEmpty()) Text(L("Телефон не подключён к Wi-Fi.", "The phone is not connected to Wi-Fi."), color = Palette.red)
                        addresses.forEach { a -> Text(a, fontFamily = FontFamily.Monospace, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Palette.violet) }
                        Text(L("2. Введите код:", "2. Enter the code:"), style = MaterialTheme.typography.labelLarge)
                        Box(Modifier.clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 16.dp, vertical = 8.dp)) {
                            Text(PcServer.pin, fontFamily = FontFamily.Monospace, fontSize = 32.sp, fontWeight = FontWeight.Black, letterSpacing = 6.sp)
                        }
                        val ago = (now - lastSeen) / 1000
                        Text(
                            if (lastSeen == 0L) L("Компьютер ещё не подключался", "No computer has connected yet") else if (ago < 40) L("Компьютер подключён", "Computer connected") else L("Последнее подключение $ago с назад", "Last seen $ago s ago"),
                            color = if (lastSeen != 0L && ago < 40) Palette.green else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item {
                Text(
                    L("Пока ПК-версия включена, в шторке висит уведомление. Код нужен только для нового компьютера; подключённые входят сами.", "While the PC version is on, a notification stays in the shade. The code is only for a new computer; paired ones sign in by themselves."),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            item { OutlinedButton(onClick = { PcServer.stop(ctx) }, modifier = Modifier.fillMaxWidth()) { Text(L("Выключить", "Turn off")) } }
        }
    }
}
