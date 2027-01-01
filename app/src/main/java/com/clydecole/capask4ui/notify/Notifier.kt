package com.clydecole.capask4ui.notify

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.clydecole.capask4ui.MainActivity
import com.clydecole.capask4ui.R
import com.clydecole.capask4ui.config.AppResources
import com.clydecole.capask4ui.config.SettingsStore
import com.clydecole.capask4ui.feedback.Haptics
import com.clydecole.capask4ui.logging.Diagnostics

object Notifier {
    const val CHANNEL_ID = "capask_answers"
    private const val NOTIFICATION_ID = 1001

    fun ensureChannel(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            AppResources.string(context, R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = AppResources.string(context, R.string.notification_channel_description)
        }
        manager.createNotificationChannel(channel)
    }

    fun notify(context: Context, title: String, message: String) {
        ensureChannel(context)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            Diagnostics.warn("notify_skip", "reason" to "POST_NOTIFICATIONS")
            return
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_capask)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        Diagnostics.event(
            "notify_posted",
            "title" to title,
            "message_chars" to message.length,
        )

        // The channel is created without a vibration pattern, so the buzz is ours: that way
        // the 震動 card controls it and it works even when the channel was created earlier.
        SettingsStore.vibration.let { vibration ->
            if (vibration.onNotification) {
                Haptics.tick(context, vibration.notificationMillis.toLong())
            }
        }
    }

    /**
     * Opens this app's own notification settings page — the one with the 允許通知 switch,
     * 靜音通知, the 鎖定畫面 / 橫幅 checkboxes and the channel list. That single page covers
     * both the permission and the banner, so the guide sends the user there.
     */
    fun openAppNotificationSettings(context: Context) {
        ensureChannel(context)
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        runCatching { context.startActivity(asOverlay(intent)) }
            .onFailure { openChannelSettings(context) }
    }

    /** Opens this app's settings page for the answers channel. */
    fun openChannelSettings(context: Context) {
        ensureChannel(context)
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                .putExtra(Settings.EXTRA_CHANNEL_ID, CHANNEL_ID)
        } else {
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        }
        context.startActivity(asOverlay(intent))
    }

    /**
     * The Settings app is a different package, so Android always gives it its own task. Left
     * alone that task lingers in recents as a second 「設定」 entry and pressing back walks
     * through the Settings stack instead of returning to CapAsk. Marking the launch as
     * "no history, not in recents" makes back return straight to us.
     */
    private fun asOverlay(intent: Intent): Intent = intent.apply {
        addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_NO_HISTORY or
                Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS
        )
    }

    /** Opens the system Do Not Disturb page; falls back to the channel page if absent. */
    fun openDndSettings(context: Context) {
        val intent = Intent("android.settings.ZEN_MODE_SETTINGS").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
            .onFailure { openChannelSettings(context) }
    }
}
