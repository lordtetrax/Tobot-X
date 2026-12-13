package com.tobot.x.actions

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.tobot.x.core.CalEvent
import com.tobot.x.core.DigestBuilder
import com.tobot.x.core.WeatherLogic
import com.tobot.x.data.CoreFile
import com.tobot.x.data.CrashLog
import com.tobot.x.data.Settings
import java.time.ZonedDateTime

/** Günlük özet bildirimi: her gün seçilen saatte bir alarm kurar; özet yalnızca telefondaki verilerden (ve hava servisinden) çıkar. */
object DigestScheduler {
    private const val REQUEST = 4242

    private fun operation(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context, REQUEST,
        Intent(context, DigestReceiver::class.java).setAction(DigestReceiver.FIRE),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Ayara göre bir sonraki özet alarmını kurar ya da (kapalıysa) iptal eder. */
    fun schedule(context: Context) {
        val settings = Settings(context)
        val manager = context.getSystemService(AlarmManager::class.java)
        val operation = operation(context)
        if (!settings.digestEnabled) {
            manager.cancel(operation)
            return
        }
        val at = DigestBuilder.nextTrigger(ZonedDateTime.now(), settings.digestHour, 0)
        try {
            if (Build.VERSION.SDK_INT < 31 || manager.canScheduleExactAlarms()) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, operation)
            } else {
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, operation)
            }
        } catch (e: SecurityException) {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, operation)
        }
    }

    /** Özeti kurar ve bildirir. Ağ kullanır; ana iş parçacığında çağrılmamalıdır. */
    fun post(context: Context) {
        val now = ZonedDateTime.now()
        val settings = Settings(context)
        val core = CoreFile(context).load()
        val calendar = CalendarClient(context)
        var events: List<CalEvent> = emptyList()
        var note: String? = null
        if (calendar.hasRead()) {
            try {
                events = calendar.read(now.toLocalDate(), now.toLocalDate(), now.zone)
            } catch (e: Exception) {
                note = "Takvime ulaşılamadı."
            }
        } else {
            note = "Takvim izni verilmediği için takvimi ekleyemedim."
        }
        var weatherLine: String? = null
        if (settings.digestCity.isNotBlank()) {
            weatherLine = try {
                WeatherLogic.oneLine(WeatherClient.fetch(settings.digestCity), now.toLocalDate())
            } catch (e: Exception) {
                null
            }
        }
        val reminders = DigestBuilder.today(Reminders(context).list(), now)
        val digest = DigestBuilder.build(now, core.user.address, events, reminders, weatherLine, note)
        Notify.digest(context, digest.title, digest.text)
    }
}

class DigestReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != FIRE) return
        val pending = goAsync()
        val app = context.applicationContext
        Thread {
            try {
                if (Settings(app).digestEnabled) DigestScheduler.post(app)
            } catch (e: Exception) {
                CrashLog.record(app, "günlük özet", e)
            } finally {
                DigestScheduler.schedule(app)
                pending.finish()
            }
        }.start()
    }

    companion object {
        const val FIRE = "com.tobot.x.DIGEST"
    }
}
