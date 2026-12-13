package com.tobot.x.actions

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import com.tobot.x.core.CalEvent
import com.tobot.x.core.CalendarLogic
import java.time.LocalDate
import java.time.ZoneId

/** Telefonun takvim sağlayıcısından okuma ve ona etkinlik ekleme. İzinler çağıran tarafından kontrol edilir ([hasRead], [hasWrite]). */
class CalendarClient(private val context: Context) {
    fun hasRead(): Boolean = context.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    fun hasWrite(): Boolean =
        hasRead() && context.checkSelfPermission(Manifest.permission.WRITE_CALENDAR) == PackageManager.PERMISSION_GRANTED

    /** [from]..[to] (dahil) aralığındaki etkinlikler; en fazla [limit]. Tüm gün etkinlikleri UTC gününe göre düzeltilir. */
    fun read(from: LocalDate, to: LocalDate, zone: ZoneId, limit: Int = 40): List<CalEvent> {
        // Sağlayıcı tüm gün etkinliklerini UTC gece yarısıyla verir; aralık bir gün genişletilip sonra süzülür.
        val begin = from.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val end = to.plusDays(2).atStartOfDay(zone).toInstant().toEpochMilli()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon()
        ContentUris.appendId(uri, begin)
        ContentUris.appendId(uri, end)
        val projection = arrayOf(
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
            CalendarContract.Instances.END,
            CalendarContract.Instances.ALL_DAY,
            CalendarContract.Instances.EVENT_LOCATION,
        )
        val raw = ArrayList<CalEvent>()
        val cursor = context.contentResolver.query(uri.build(), projection, null, null, CalendarContract.Instances.BEGIN + " ASC")
        cursor?.use {
            while (it.moveToNext() && raw.size < 400) {
                val title = (if (it.isNull(0)) "" else it.getString(0)).trim().ifEmpty { "(başlıksız)" }
                val start = it.getLong(1)
                val stop = it.getLong(2)
                val allDay = it.getInt(3) == 1
                val place = if (it.isNull(4)) "" else it.getString(4)
                raw.add(CalEvent(title.take(120), start, if (stop > start) stop else start + 1, allDay, place))
            }
        }
        return CalendarLogic.normalize(raw, zone, from, to).take(limit)
    }

    /** Yazılabilir, görünür ve eşitlenen bir takvim seçer: Google hesabının asıl takvimi tercih edilir. */
    private fun writableCalendar(): Long? {
        val projection = arrayOf(
            CalendarContract.Calendars._ID,
            CalendarContract.Calendars.ACCOUNT_NAME,
            CalendarContract.Calendars.OWNER_ACCOUNT,
        )
        val selection = CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL + " >= ? AND " +
            CalendarContract.Calendars.VISIBLE + " = 1"
        val cursor = context.contentResolver.query(
            CalendarContract.Calendars.CONTENT_URI, projection, selection,
            arrayOf(CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR.toString()), null,
        )
        var first: Long? = null
        cursor?.use {
            while (it.moveToNext()) {
                val id = it.getLong(0)
                if (first == null) first = id
                val account = if (it.isNull(1)) "" else it.getString(1)
                val owner = if (it.isNull(2)) "" else it.getString(2)
                if (account.isNotEmpty() && account == owner) return id
            }
        }
        return first
    }

    /**
     * Etkinlik ekler; eklenen etkinliğin kimliğini döner, takvim bulunamazsa ya da eklenemezse null.
     * Tüm gün etkinliğinde [start] o günün yerel başlangıcıdır (UTC gece yarısına çevrilir).
     */
    fun add(title: String, start: Long, end: Long, allDay: Boolean, place: String, zone: ZoneId): Long? {
        val calendar = writableCalendar() ?: return null
        val values = ContentValues()
        values.put(CalendarContract.Events.CALENDAR_ID, calendar)
        values.put(CalendarContract.Events.TITLE, title)
        if (place.isNotBlank()) values.put(CalendarContract.Events.EVENT_LOCATION, place)
        if (allDay) {
            val day = java.time.Instant.ofEpochMilli(start).atZone(zone).toLocalDate()
            values.put(CalendarContract.Events.ALL_DAY, 1)
            values.put(CalendarContract.Events.EVENT_TIMEZONE, "UTC")
            values.put(CalendarContract.Events.DTSTART, day.atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli())
            values.put(CalendarContract.Events.DTEND, day.plusDays(1).atStartOfDay(ZoneId.of("UTC")).toInstant().toEpochMilli())
        } else {
            values.put(CalendarContract.Events.EVENT_TIMEZONE, zone.id)
            values.put(CalendarContract.Events.DTSTART, start)
            values.put(CalendarContract.Events.DTEND, end)
        }
        val uri = context.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values) ?: return null
        return ContentUris.parseId(uri)
    }
}
