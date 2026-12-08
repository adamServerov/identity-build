package app.sobran

import app.sobran.data.L

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.sobran.data.Alert
import app.sobran.data.Logic
import app.sobran.data.Repo
import java.util.concurrent.TimeUnit

class ReminderWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val store = Repo(applicationContext).load()
        if (store.settings.remindersOn) {
            val alerts = Logic.alerts(store)
            if (alerts.isNotEmpty()) Notifier.show(applicationContext, alerts)
            // Ultra: on Sunday, a nudge to write the weekly review
            val today = java.time.LocalDate.now()
            if (app.sobran.data.License.pro(store) && today.dayOfWeek == java.time.DayOfWeek.SUNDAY && store.reviews.none { it.weekEnd == today.toString() }) {
                Notifier.simple(applicationContext, 5, L("Обзор недели", "Weekly review"), L("Подведите итоги недели и выберите фокус на следующую.", "Sum up the week and pick the focus for the next one."))
            }
        }
        return Result.success()
    }
}

object Notifier {
    private const val CHANNEL = "sobran_reminders"

    fun schedule(ctx: Context) {
        val req = PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS).build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("sobran-reminders", ExistingPeriodicWorkPolicy.KEEP, req)
    }

    private fun ensureChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, L("Напоминания", "Reminders"), NotificationManager.IMPORTANCE_DEFAULT))
    }

    fun canNotify(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    fun show(ctx: Context, alerts: List<Alert>) {
        if (!canNotify(ctx)) return
        ensureChannel(ctx)
        val intent = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pi = PendingIntent.getActivity(ctx, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val first = alerts.first()
        val title = if (alerts.size == 1) Logic.displayTitle(first.rec) else L("Требуют внимания: ${alerts.size}", "Need attention: ${alerts.size}")
        val body = alerts.take(6).joinToString("\n") { "${Logic.displayTitle(it.rec)}: ${it.text}" }
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(title)
            .setContentText(if (alerts.size == 1) first.text else body.lineSequence().first())
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(ctx).notify(1, n)
    }

    @SuppressLint("MissingPermission")
    fun simple(ctx: Context, id: Int, title: String, text: String) {
        if (!canNotify(ctx)) return
        ensureChannel(ctx)
        val intent = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pi = PendingIntent.getActivity(ctx, id, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, CHANNEL).setSmallIcon(R.drawable.ic_notify).setContentTitle(title).setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text)).setContentIntent(pi).setAutoCancel(true).build()
        NotificationManagerCompat.from(ctx).notify(id, n)
    }
}

/** Fires a notification when a task's time is up. */
class TaskDoneWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    @SuppressLint("MissingPermission")
    override suspend fun doWork(): Result {
        if (!Notifier.canNotify(applicationContext)) return Result.success()
        val name = inputData.getString("name") ?: ""
        val nm = applicationContext.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("sobran_done", app.sobran.data.L("Время вышло", "Time is up"), NotificationManager.IMPORTANCE_HIGH))
        val pi = PendingIntent.getActivity(
            applicationContext, 2,
            Intent(applicationContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        TimerNotice.clear(applicationContext)
        val n = NotificationCompat.Builder(applicationContext, "sobran_done")
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(app.sobran.data.L("Время вышло: $name", "Time is up: $name"))
            .setContentText(app.sobran.data.L("Откройте приложение — время сохранится, задача отметится.", "Open the app: the time is saved and the task gets ticked off."))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(applicationContext).notify(2, n)
        return Result.success()
    }
}

object TaskAlarm {
    fun schedule(ctx: Context, name: String, delayMs: Long) {
        val req = androidx.work.OneTimeWorkRequestBuilder<TaskDoneWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .setInputData(androidx.work.workDataOf("name" to name))
            .build()
        WorkManager.getInstance(ctx).enqueueUniqueWork("sobran-task-timer", androidx.work.ExistingWorkPolicy.REPLACE, req)
    }

    fun cancel(ctx: Context) {
        WorkManager.getInstance(ctx).cancelUniqueWork("sobran-task-timer")
    }
}


/** The live countdown in the notification shade while a timer runs. */
object TimerNotice {
    private const val CHANNEL = "sobran_timer"
    private const val ID = 3

    private fun channel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, app.sobran.data.L("Идущий таймер", "Running timer"), NotificationManager.IMPORTANCE_LOW))
    }

    private fun open(ctx: Context): PendingIntent = PendingIntent.getActivity(
        ctx, 3, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    @SuppressLint("MissingPermission")
    fun show(ctx: Context, name: String, t: app.sobran.data.RunningTimer) {
        if (!Notifier.canNotify(ctx)) return
        channel(ctx)
        val now = System.currentTimeMillis()
        val b = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(name)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open(ctx))
            .setUsesChronometer(true)
        if (t.targetMin > 0) {
            b.setChronometerCountDown(true).setWhen(now + t.remainingMs(now).coerceAtLeast(0))
                .setContentText(app.sobran.data.L("Осталось — цель ${t.targetMin} мин", "Remaining · target ${t.targetMin} min"))
        } else {
            b.setWhen(now - t.elapsedMs(now)).setContentText(app.sobran.data.L("Идёт отсчёт", "Counting up"))
        }
        NotificationManagerCompat.from(ctx).notify(ID, b.build())
    }

    @SuppressLint("MissingPermission")
    fun showPaused(ctx: Context, name: String, t: app.sobran.data.RunningTimer) {
        if (!Notifier.canNotify(ctx)) return
        channel(ctx)
        val m = t.elapsedMs() / 60_000L
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(app.sobran.data.L("Пауза: $name", "Paused: $name"))
            .setContentText(app.sobran.data.L("Сделано $m мин", "$m min done"))
            .setOngoing(true)
            .setContentIntent(open(ctx))
            .build()
        NotificationManagerCompat.from(ctx).notify(ID, n)
    }

    fun clear(ctx: Context) {
        NotificationManagerCompat.from(ctx).cancel(ID)
    }
}

/** Sound and vibration when time is up while the app is open. */
object Buzz {
    @SuppressLint("MissingPermission")
    fun timeUp(ctx: Context) {
        try {
            val uri = android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION)
            android.media.RingtoneManager.getRingtone(ctx, uri)?.play()
        } catch (e: Exception) { }
        try {
            val pattern = longArrayOf(0, 400, 200, 400, 200, 600)
            if (Build.VERSION.SDK_INT >= 31) {
                val vm = ctx.getSystemService(android.os.VibratorManager::class.java)
                vm.defaultVibrator.vibrate(android.os.VibrationEffect.createWaveform(pattern, -1))
            } else {
                @Suppress("DEPRECATION")
                val v = ctx.getSystemService(Context.VIBRATOR_SERVICE) as android.os.Vibrator
                v.vibrate(android.os.VibrationEffect.createWaveform(pattern, -1))
            }
        } catch (e: Exception) { }
    }
}
