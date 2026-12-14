package com.isabella.app

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class NotifService : NotificationListenerService() {

    companion object {
        val items = ArrayList<String>()
        private var replyIntent: PendingIntent? = null
        private var replyInput: RemoteInput? = null

        fun reply(ctx: Context, text: String): Boolean {
            val pending = replyIntent ?: return false
            val input = replyInput ?: return false
            val data = Intent()
            RemoteInput.addResultsToIntent(arrayOf(input), data, Bundle().apply { putCharSequence(input.resultKey, text) })
            return try {
                pending.send(ctx, 0, data)
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        val notification = sbn.notification
        if (notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val extras = notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: return
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: return
        val app = try {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString()
        } catch (_: Exception) {
            sbn.packageName
        }
        synchronized(items) {
            items.add("$app - $title: $text")
            if (items.size > 60) items.removeAt(0)
        }
        notification.actions?.forEach { action ->
            action.remoteInputs?.firstOrNull()?.let { input ->
                replyIntent = action.actionIntent
                replyInput = input
            }
        }
    }
}
