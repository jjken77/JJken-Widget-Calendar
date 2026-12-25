package com.jjken.calendar.data

import android.Manifest
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Instances
import androidx.core.content.ContextCompat
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset

/** One read-only instance returned by the system CalendarProvider. */
data class WidgetEvent(
    val eventId: Long,
    val title: String,
    val colorKey: String,
    /** Colour from the system event/calendar before any JJken-only override. */
    val originalColorKey: String = colorKey,
    val allDay: Boolean,
    val beginMillis: Long,
    val endMillis: Long,
)

/** One unique system event/series shown in the colour settings list. */
data class ColorEventEntry(
    val event: WidgetEvent,
    val firstDateInMonth: LocalDate,
    val instanceCount: Int,
    val overrideKey: String? = null,
)

/**
 * Reads the phone's system calendar (the same CalendarProvider Xiaomi Calendar
 * writes to). Nothing is stored, modified or uploaded by JJken.
 */
object SystemCalendarReader {
    fun hasReadPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALENDAR,
        ) == PackageManager.PERMISSION_GRANTED

    /**
     * Returns all instances that visibly belong to [month], grouped by the
     * local date on which they should appear. Recurring and multi-day events
     * are already expanded by Instances.
     */
    fun eventsByDate(context: Context, month: YearMonth): Map<LocalDate, List<WidgetEvent>> {
        if (!hasReadPermission(context)) return emptyMap()
        val resolver = context.contentResolver
        val zone = ZoneId.systemDefault()
        val queryStart = month.atDay(1).minusDays(2)
            .atStartOfDay(zone).toInstant().toEpochMilli()
        val queryEnd = month.atEndOfMonth().plusDays(3)
            .atStartOfDay(zone).toInstant().toEpochMilli()

        return runCatching {
            // If the visible-calendar query fails or returns nothing, don't
            // filter: it's safer to show instances than a permanently empty widget.
            val visibleCalendars = visibleCalendarIds(resolver)?.takeIf { it.isNotEmpty() }
            val colorOverrides = EventColorPrefs.all(context)

            val projection = arrayOf(
                Instances.EVENT_ID,
                Instances.TITLE,
                Instances.BEGIN,
                Instances.END,
                Instances.ALL_DAY,
                Instances.EVENT_COLOR,
                Instances.CALENDAR_COLOR,
                Instances.CALENDAR_ID,
                Instances.STATUS,
            )
            val byDate = HashMap<LocalDate, MutableList<WidgetEvent>>()
            val cursor = Instances.query(resolver, projection, queryStart, queryEnd) ?: return emptyMap()
            cursor.use { c ->
                val idCol = c.getColumnIndexOrThrow(Instances.EVENT_ID)
                val titleCol = c.getColumnIndexOrThrow(Instances.TITLE)
                val beginCol = c.getColumnIndexOrThrow(Instances.BEGIN)
                val endCol = c.getColumnIndexOrThrow(Instances.END)
                val allDayCol = c.getColumnIndexOrThrow(Instances.ALL_DAY)
                val eventColorCol = c.getColumnIndex(Instances.EVENT_COLOR)
                val calendarColorCol = c.getColumnIndex(Instances.CALENDAR_COLOR)
                val calendarIdCol = c.getColumnIndexOrThrow(Instances.CALENDAR_ID)
                val statusCol = c.getColumnIndex(Instances.STATUS)
                while (c.moveToNext()) {
                    val calendarId = c.getLong(calendarIdCol)
                    if (visibleCalendars != null && calendarId !in visibleCalendars) continue
                    if (statusCol >= 0 && c.getInt(statusCol) == Events.STATUS_CANCELED) continue
                    val begin = c.getLong(beginCol)
                    val end = c.getLong(endCol)
                    val allDay = c.getInt(allDayCol) != 0
                    val title = c.getString(titleCol)?.trim().orEmpty()
                        .ifEmpty { "（无标题）" }
                    val eventColor = if (eventColorCol >= 0 && !c.isNull(eventColorCol)) c.getInt(eventColorCol) else 0
                    val calendarColor = if (calendarColorCol >= 0 && !c.isNull(calendarColorCol)) c.getInt(calendarColorCol) else 0
                    val argb = if (eventColor != 0) eventColor else calendarColor
                    val eventId = c.getLong(idCol)
                    val originalColorKey = EventPalette.nearestKey(argb)
                    val instance = WidgetEvent(
                        eventId = eventId,
                        title = title,
                        colorKey = colorOverrides[eventId] ?: originalColorKey,
                        originalColorKey = originalColorKey,
                        allDay = allDay,
                        beginMillis = begin,
                        endMillis = end,
                    )
                    coveredDates(begin, end, allDay, zone).forEach { date ->
                        if (YearMonth.from(date) == month) {
                            byDate.getOrPut(date) { ArrayList() }.add(instance)
                        }
                    }
                }
            }
            byDate.mapValues { (_, list) ->
                list.sortedWith(
                    compareBy<WidgetEvent> { if (it.allDay) 0 else 1 }
                        .thenBy { it.beginMillis }
                        .thenBy { it.title }
                )
            }
        }.getOrElse { emptyMap() }
    }

    /**
     * Unique events occurring in [month] for the colour chooser. Recurring
     * occurrences share an event id and are intentionally one row: one colour
     * choice applies to the whole series.
     */
    fun colorEntriesForMonth(context: Context, month: YearMonth): List<ColorEventEntry> {
        val grouped = LinkedHashMap<Long, MutableList<WidgetEvent>>()
        eventsByDate(context, month).values.forEach { events ->
            events.forEach { event ->
                grouped.getOrPut(event.eventId) { ArrayList() }.add(event)
            }
        }
        return grouped.values.mapNotNull { instances ->
            // A multi-day occurrence is repeated in several date buckets; only
            // distinct begin/end instances count as recurring occurrences.
            val distinctInstances = instances.distinctBy { it.beginMillis to it.endMillis }
            val first = distinctInstances.minWithOrNull(
                compareBy<WidgetEvent> { it.beginMillis }.thenBy { it.title }
            ) ?: return@mapNotNull null
            val firstDate = coveredDates(first.beginMillis, first.endMillis, first.allDay)
                .firstOrNull { YearMonth.from(it) == month } ?: return@mapNotNull null
            ColorEventEntry(
                event = first,
                firstDateInMonth = firstDate,
                instanceCount = distinctInstances.size,
                overrideKey = EventColorPrefs.get(context, first.eventId),
            )
        }.sortedWith(
            compareBy<ColorEventEntry> { it.firstDateInMonth }
                .thenBy { if (it.event.allDay) 0 else 1 }
                .thenBy { it.event.beginMillis }
                .thenBy { it.event.title }
        )
    }

    private fun visibleCalendarIds(resolver: ContentResolver): Set<Long>? {
        val ids = HashSet<Long>()
        val cursor = resolver.query(
            Calendars.CONTENT_URI,
            arrayOf(Calendars._ID, Calendars.VISIBLE),
            null,
            null,
            null,
        ) ?: return null
        cursor.use { c ->
            val idCol = c.getColumnIndexOrThrow(Calendars._ID)
            val visibleCol = c.getColumnIndexOrThrow(Calendars.VISIBLE)
            while (c.moveToNext()) {
                if (c.getInt(visibleCol) != 0) ids.add(c.getLong(idCol))
            }
        }
        return ids
    }

    /**
     * All local dates touched by one instance. All-day instances use UTC
     * midnights; timed instances use the device's local time zone. END is
     * exclusive, so an event ending exactly at midnight does not leak into the
     * following day.
     */
    internal fun coveredDates(
        beginMillis: Long,
        endMillis: Long,
        allDay: Boolean,
        zone: ZoneId = ZoneId.systemDefault(),
    ): List<LocalDate> {
        val safeEnd = if (endMillis > beginMillis) endMillis else beginMillis + 1L
        val first: LocalDate
        val endExclusive: LocalDate
        if (allDay) {
            first = Instant.ofEpochMilli(beginMillis).atZone(ZoneOffset.UTC).toLocalDate()
            val endDate = Instant.ofEpochMilli(safeEnd).atZone(ZoneOffset.UTC).toLocalDate()
            endExclusive = if (endDate.isAfter(first)) endDate else first.plusDays(1)
        } else {
            val start = Instant.ofEpochMilli(beginMillis).atZone(zone)
            val end = Instant.ofEpochMilli(safeEnd).atZone(zone)
            first = start.toLocalDate()
            val candidateEnd = if (end.toLocalTime() == LocalTime.MIDNIGHT) {
                end.toLocalDate()
            } else {
                end.toLocalDate().plusDays(1)
            }
            endExclusive = if (candidateEnd.isAfter(first)) candidateEnd else first.plusDays(1)
        }
        val dates = ArrayList<LocalDate>()
        var cursor = first
        var guard = 0
        while (cursor.isBefore(endExclusive) && guard < 3660) {
            dates.add(cursor)
            cursor = cursor.plusDays(1)
            guard++
        }
        return dates
    }
}
