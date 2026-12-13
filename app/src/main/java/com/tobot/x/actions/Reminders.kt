package com.tobot.x.actions

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.tobot.x.core.Reminder
import com.tobot.x.core.ReminderJson
import com.tobot.x.core.ReminderLogic
import com.tobot.x.core.Repeat
import com.tobot.x.data.Settings
import com.tobot.x.ui.HomeActivity
import java.time.ZoneId

/**
 * X'in kendi hatırlatıcı ve alarmları. Sistem saatindeki alarmlara dokunmaz; AlarmManager ile kurulur,
 * telefon yeniden açılınca [rescheduleAll] ile yeniden kurulur.
 */
class Reminders(private val context: Context) {
    private val settings = Settings(context)
    private val manager = context.getSystemService(AlarmManager::class.java)

    fun list(): List<Reminder> = synchronized(LOCK) { ReminderJson.fromJson(settings.remindersJson).sortedBy { it.at } }

    private fun save(list: List<Reminder>) {
        settings.remindersJson = ReminderJson.toJson(list)
    }

    fun add(text: String, at: Long, repeat: Repeat, alarm: Boolean): Reminder = synchronized(LOCK) {
        val all = ReminderJson.fromJson(settings.remindersJson)
        val reminder = Reminder(ReminderLogic.nextId(all), text.trim().take(200), at, repeat, System.currentTimeMillis(), alarm)
        save(all + reminder)
        schedule(reminder)
        reminder
    }

    /** Verilen kimlikli hatırlatıcıları siler ve alarmlarını iptal eder. Silinenleri döner. */
    fun remove(ids: Set<Int>): List<Reminder> = synchronized(LOCK) {
        val all = ReminderJson.fromJson(settings.remindersJson)
        val gone = all.filter { it.id in ids }
        save(all.filterNot { it.id in ids })
        gone.forEach { manager.cancel(operation(it.id)) }
        gone
    }

    /** Alarm çaldığında: bildirimi gösterir; tekrarlıysa bir sonrakini kurar, değilse siler. */
    fun fire(id: Int) {
        val reminder: Reminder
        synchronized(LOCK) {
            val all = ReminderJson.fromJson(settings.remindersJson)
            reminder = all.firstOrNull { it.id == id } ?: return
            val next = ReminderLogic.next(reminder, System.currentTimeMillis(), ZoneId.systemDefault())
            if (next != null) {
                val moved = reminder.copy(at = next)
                save(all.map { if (it.id == id) moved else it })
                schedule(moved)
            } else {
                save(all.filterNot { it.id == id })
            }
        }
        Notify.alarm(context, reminder)
    }

    /** Telefon yeniden açılınca ya da uygulama güncellenince çağrılır: kaçırılanlar bildirilir, kalanlar yeniden kurulur. */
    fun rescheduleAll() {
        val missed: List<Reminder>
        synchronized(LOCK) {
            val recovery = ReminderLogic.recover(
                ReminderJson.fromJson(settings.remindersJson), System.currentTimeMillis(), ZoneId.systemDefault(),
            )
            save(recovery.keep)
            recovery.keep.forEach { schedule(it) }
            missed = recovery.missed
        }
        for (reminder in missed) Notify.alarm(context, reminder, "Kaçırılan: ")
    }

    private fun operation(id: Int): PendingIntent = PendingIntent.getBroadcast(
        context, id,
        Intent(context, ReminderReceiver::class.java).setAction(ReminderReceiver.FIRE).putExtra("id", id),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun schedule(reminder: Reminder) {
        val operation = operation(reminder.id)
        try {
            val show = PendingIntent.getActivity(
                context, 0, Intent(context, HomeActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
            )
            // Alarm saati olarak kurulan alarm uyku modundan etkilenmez ve kesin izin istemez.
            manager.setAlarmClock(AlarmManager.AlarmClockInfo(reminder.at, show), operation)
        } catch (e: SecurityException) {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, reminder.at, operation)
        }
    }

    private companion object {
        val LOCK = Any()
    }
}

/** Hatırlatıcı alarmı çalınca ve bildirimdeki "Durdur" düğmesine basılınca çalışır. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra("id", -1)
        when (intent.action) {
            FIRE -> Reminders(context).fire(id)
            STOP -> Notify.stopAlarm(context, id)
        }
    }

    companion object {
        const val FIRE = "com.tobot.x.FIRE_REMINDER"
        const val STOP = "com.tobot.x.STOP_ALARM"
    }
}

/** Açılışta ve güncellemeden sonra alarmlar ve günlük özet yeniden kurulur. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        Reminders(context).rescheduleAll()
        DigestScheduler.schedule(context)
    }
}
