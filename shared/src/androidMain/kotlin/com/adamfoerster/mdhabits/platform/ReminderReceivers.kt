// Kept in the old package on purpose: alarms scheduled by an installed version hold explicit intents to
// com.adamfoerster.mdhabits.platform.ReminderReceiver, and AndroidManifest.xml and verifyR8Output name both
// receivers. Moving them silently drops users' reminders after an update until the app is opened. See PROJECT.md G8.
package com.adamfoerster.mdhabits.platform

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.adamfoerster.mdhabits.core.domain.model.ReminderPlan
import com.adamfoerster.mdhabits.core.platform.ReminderAlarms

/** Posts the notification of a fired reminder, then arms the one after it. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getStringExtra(ReminderAlarms.EXTRA_TASK_ID) ?: return
        val plan = ReminderAlarms.find(context, taskId) ?: return
        post(context, plan)
        ReminderAlarms.arm(context, plan)
    }

    private fun post(context: Context, plan: ReminderPlan) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(ReminderAlarms.CHANNEL_ID, "Reminders", NotificationManager.IMPORTANCE_DEFAULT),
        )
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
            PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }
        val notification = android.app.Notification.Builder(context, ReminderAlarms.CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle(plan.title)
            .setContentText(plan.body)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        runCatching { manager.notify(plan.taskId.hashCode(), notification) }
    }
}

/** Re-arms the reminders after the device restarts. */
class ReminderBootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) ReminderAlarms.rearmAll(context)
    }
}
