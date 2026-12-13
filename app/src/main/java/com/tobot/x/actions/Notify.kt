package com.tobot.x.actions

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import com.tobot.x.R
import com.tobot.x.core.Reminder
import com.tobot.x.ui.HomeActivity

/** Bildirim kanalları ve X'in gönderdiği bildirimler. */
object Notify {
    private const val CH_ALARM = "x_alarm"
    private const val CH_OPEN = "x_open"
    private const val CH_DIGEST = "x_digest"
    private const val ID_OPEN = 2
    private const val ID_DIGEST = 3
    const val ALARM_BASE = 1000

    private val immutable = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT

    fun createChannels(context: Context) {
        val manager = manager(context)
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val alarm = NotificationChannel(CH_ALARM, "Alarm ve hatırlatıcılar", NotificationManager.IMPORTANCE_HIGH)
        alarm.setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), attributes)
        alarm.enableVibration(true)
        alarm.vibrationPattern = longArrayOf(0, 500, 300, 500)
        manager.createNotificationChannel(alarm)
        val open = NotificationChannel(CH_OPEN, "Dokunarak aç", NotificationManager.IMPORTANCE_HIGH)
        open.description = "Arka plandayken açamadığım uygulamalar için."
        manager.createNotificationChannel(open)
        val digest = NotificationChannel(CH_DIGEST, "Günlük özet", NotificationManager.IMPORTANCE_DEFAULT)
        digest.description = "Sabah takvim, hatırlatıcı ve hava özeti."
        manager.createNotificationChannel(digest)
    }

    private fun manager(context: Context): NotificationManager =
        context.getSystemService(NotificationManager::class.java)

    /** Android 13+ bildirim izni verilmişse (ya da gerekmiyorsa) true. */
    fun canPost(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun builder(context: Context, channel: String): Notification.Builder =
        Notification.Builder(context, channel).setSmallIcon(R.drawable.ic_notify)

    private fun openHome(context: Context, code: Int): PendingIntent =
        PendingIntent.getActivity(context, code, Intent(context, HomeActivity::class.java), immutable)

    /** Arka plandan açma engellenirse kullanıcı bildirime dokunarak açar. */
    fun tapToOpen(context: Context, title: String, text: String, intent: Intent) {
        if (!canPost(context)) return
        val pending = PendingIntent.getActivity(
            context, ID_OPEN, Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), immutable,
        )
        val note = builder(context, CH_OPEN).setContentTitle(title).setContentText(text)
            .setContentIntent(pending).setAutoCancel(true).setTimeoutAfter(120_000).build()
        manager(context).notify(ID_OPEN, note)
    }

    /** Çalan hatırlatıcı ya da alarm. [prefix]: kaçırılanlar için "Kaçırılan: " gibi bir ön ek. */
    fun alarm(context: Context, reminder: Reminder, prefix: String = "") {
        if (!canPost(context)) return
        val id = ALARM_BASE + reminder.id
        val stop = PendingIntent.getBroadcast(
            context, id,
            Intent(context, ReminderReceiver::class.java).setAction(ReminderReceiver.STOP).putExtra("id", reminder.id),
            immutable,
        )
        val icon = Icon.createWithResource(context, R.drawable.ic_notify)
        val action = Notification.Action.Builder(icon, "Durdur", stop).build()
        val note = builder(context, CH_ALARM)
            .setContentTitle(if (reminder.alarm) "Alarm" else "Hatırlatıcı")
            .setContentText(prefix + reminder.text.ifBlank { "Zamanı geldi." })
            .setContentIntent(openHome(context, 0)).setCategory(Notification.CATEGORY_ALARM).setAutoCancel(true)
            .setTimeoutAfter(10 * 60_000L)
            .addAction(action)
            .build()
        note.flags = note.flags or Notification.FLAG_INSISTENT
        manager(context).notify(id, note)
    }

    fun stopAlarm(context: Context, reminderId: Int) {
        manager(context).cancel(ALARM_BASE + reminderId)
    }

    /** Günlük özet bildirimi: uzun metin genişletilince tam görünür. */
    fun digest(context: Context, title: String, text: String) {
        if (!canPost(context)) return
        val first = text.lineSequence().firstOrNull().orEmpty()
        val note = builder(context, CH_DIGEST).setContentTitle(title).setContentText(first)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(openHome(context, 1)).setAutoCancel(true).build()
        manager(context).notify(ID_DIGEST, note)
    }
}
