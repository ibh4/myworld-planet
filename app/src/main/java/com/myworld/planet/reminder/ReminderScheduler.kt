package com.myworld.planet.reminder

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.myworld.planet.MainActivity
import com.myworld.planet.R

/** 仅在用户主动开启提醒后才会创建通知渠道并调度。 */
object ReminderScheduler {

    private const val CHANNEL_ID = "myworld_reminders"

    fun schedule(context: Context, intentId: String, triggerAt: Long, title: String) {
        if (triggerAt <= 0L) return
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            intentId.hashCode(),
            ReminderReceiver.createIntent(context, intentId, title),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        // 使用非精确闹钟，不申请精确闹钟权限；触发时间可能有少量系统调度偏差。
        val safeTrigger = maxOf(triggerAt, System.currentTimeMillis() + 5_000)
        alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, safeTrigger, pendingIntent)
    }

    fun cancel(context: Context, intentId: String) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            intentId.hashCode(),
            ReminderReceiver.createIntent(context, intentId, ""),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        alarmManager.cancel(pendingIntent)
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                "生活提醒",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "仅在你主动开启提醒后，用于提醒待办事项"
            },
        )
    }

    fun notify(context: Context, intentId: String, title: String) {
        ensureChannel(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val openApp = PendingIntent.getActivity(
            context,
            intentId.hashCode(),
            Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("MyWorld 待办提醒")
            .setContentText(title.ifBlank { "有一条待办需要处理" })
            .setAutoCancel(true)
            .setContentIntent(openApp)
            .build()
        NotificationManagerCompat.from(context).notify(intentId.hashCode(), notification)
    }
}

class ReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        val id = intent.getStringExtra(EXTRA_ID).orEmpty()
        ReminderScheduler.notify(context, id, title)
    }

    companion object {
        private const val EXTRA_ID = "intent_id"
        private const val EXTRA_TITLE = "intent_title"

        fun createIntent(context: Context, intentId: String, title: String): Intent =
            Intent(context, ReminderReceiver::class.java).apply {
                putExtra(EXTRA_ID, intentId)
                putExtra(EXTRA_TITLE, title)
            }
    }
}
