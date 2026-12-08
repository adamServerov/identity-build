package app.sobran.ultra

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import app.sobran.Hub
import app.sobran.MainActivity
import app.sobran.data.Engine
import app.sobran.data.HabitType
import app.sobran.data.L
import app.sobran.data.Mark
import java.time.LocalDate

/** Home-screen widget: streak, today's anchors and tasks, focus minutes, the running timer. Tap opens the app. */
class SobranWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        Hub.init(context)
        val s = Hub.state.value
        val eng = Engine(s)
        val today = LocalDate.now()
        val day = eng.day(today)
        val anchors = eng.habits.filter { it.type == HabitType.ANCHOR }
        val tasks = eng.habits.filter { it.type != HabitType.ANCHOR }
        val done = { list: List<app.sobran.data.Habit> -> list.count { day?.marks?.get(it.id) == Mark.DONE } }
        val t = s.tracker.timer
        val white = ColorProvider(Color(0xFFECEDF2))
        val muted = ColorProvider(Color(0xFF9AA0AD))
        val pro = app.sobran.data.License.pro(s)
        provideContent {
            if (!pro) {
                Column(GlanceModifier.fillMaxSize().cornerRadius(22.dp).background(Color(0xFF1C1F27)).padding(14.dp).clickable(actionStartActivity<MainActivity>())) {
                    Text(L("Собран Ultra", "Sobran Ultra"), style = TextStyle(color = ColorProvider(Color(0xFFB8F34A)), fontWeight = FontWeight.Bold, fontSize = 13.sp))
                    Text(L("Виджет работает в Собран Ultra. Нажмите, чтобы открыть.", "The widget is part of Sobran Ultra. Tap to open the app."), style = TextStyle(color = white, fontSize = 13.sp))
                }
                return@provideContent
            }
            Column(
                GlanceModifier.fillMaxSize().cornerRadius(22.dp).background(Color(0xFF1C1F27)).padding(14.dp)
                    .clickable(actionStartActivity<MainActivity>()),
            ) {
                Text(L("Собран", "Sobran"), style = TextStyle(color = ColorProvider(Color(0xFFB8F34A)), fontWeight = FontWeight.Bold, fontSize = 13.sp))
                Spacer(GlanceModifier.height(4.dp))
                Text(L("Серия: ${eng.streak()} дн.", "Streak: ${eng.streak()} days"), style = TextStyle(color = white, fontWeight = FontWeight.Bold, fontSize = 18.sp))
                Text(L("Якоря ${done(anchors)}/${anchors.size} · задачи ${done(tasks)}/${tasks.size}", "Anchors ${done(anchors)}/${anchors.size} · tasks ${done(tasks)}/${tasks.size}"), style = TextStyle(color = white, fontSize = 13.sp))
                Text("${s.tracker.focusName}: ${day?.focusMin ?: 0} " + L("мин", "min"), style = TextStyle(color = muted, fontSize = 13.sp))
                if (t != null) {
                    val name = t.habitId?.let { hid -> s.habits.firstOrNull { it.id == hid }?.name } ?: s.tracker.focusName
                    Text((if (t.running) "● " else "‖ ") + name, style = TextStyle(color = ColorProvider(Color(0xFF9C84FF)), fontWeight = FontWeight.Bold, fontSize = 13.sp))
                }
            }
        }
    }
}

class SobranWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = SobranWidget()
}
