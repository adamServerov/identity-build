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
}

/** Fires a notification when a task's time is up. */
class TaskDoneWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    @SuppressLint("MissingPermission")
    override suspend fun doWork(): Result {
        if (!Notifier.canNotify(applicationContext)) return Result.success()
        val name = inputData.getString("name") ?: ""
        val nm = applicationContext.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("sobran_tasks", app.sobran.data.L("Таймер задач", "Task timer"), NotificationManager.IMPORTANCE_HIGH))
        val pi = PendingIntent.getActivity(
            applicationContext, 2,
            Intent(applicationContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(applicationContext, "sobran_tasks")
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(app.sobran.data.L("Время вышло: $name", "Time is up: $name"))
            .setContentText(app.sobran.data.L("Откройте приложение и остановите таймер — задача отметится.", "Open the app and stop the timer: the task gets ticked off."))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(applicationContext).notify(2, n)
        return Result.success()
    }
}

object TaskAlarm {
    fun schedule(ctx: Context, name: String, minutes: Int) {
        val req = androidx.work.OneTimeWorkRequestBuilder<TaskDoneWorker>()
            .setInitialDelay(minutes.toLong(), TimeUnit.MINUTES)
            .setInputData(androidx.work.workDataOf("name" to name))
            .build()
        WorkManager.getInstance(ctx).enqueueUniqueWork("sobran-task-timer", androidx.work.ExistingWorkPolicy.REPLACE, req)
    }

    fun cancel(ctx: Context) {
        WorkManager.getInstance(ctx).cancelUniqueWork("sobran-task-timer")
    }
}
