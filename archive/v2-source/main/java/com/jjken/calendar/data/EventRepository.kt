package com.jjken.calendar.data

import android.content.Context
import com.jjken.calendar.reminder.DailyReminder
import com.jjken.calendar.widget.JJkenWidgetProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

data class CalendarEvent(
    val id: Long,
    val date: LocalDate,
    val title: String,
    val colorKey: String,
    val note: String = "",
    val createdAt: Long = 0L,
)

/** The eight colours shared by the app and the home-screen widget. */
object EventPalette {
    data class Entry(val key: String, val label: String, val argb: Int)

    val entries: List<Entry> = listOf(
        Entry("rose", "玫瑰粉", 0xFFD85779.toInt()),
        Entry("coral", "蜜桃橙", 0xFFDD7A45.toInt()),
        Entry("amber", "琥珀黄", 0xFFC9932B.toInt()),
        Entry("violet", "丁香紫", 0xFF8A6FD8.toInt()),
        Entry("blue", "晴空蓝", 0xFF3E86C7.toInt()),
        Entry("teal", "薄荷青", 0xFF1F9E94.toInt()),
        Entry("green", "青草绿", 0xFF3B9B68.toInt()),
        Entry("slate", "烟灰蓝", 0xFF5B7089.toInt()),
    )

    private val byKey = entries.associateBy { it.key }

    fun entry(key: String): Entry = byKey[key] ?: entries.first()

    fun defaultKeyFor(date: LocalDate): String =
        entries[(date.dayOfMonth - 1) % entries.size].key
}

/**
 * A deliberately small, fully offline store.
 *
 * Events live in one JSON document inside the app's private SharedPreferences.
 * There is no account, no network access and no cloud backup. The flow is
 * process-wide so Compose and the widget always see the same current list.
 */
object EventRepository {
    private const val PREFS = "jjken_events"
    private const val KEY_EVENTS = "events_json_v1"

    private val _events = MutableStateFlow<List<CalendarEvent>>(emptyList())
    val events: StateFlow<List<CalendarEvent>> = _events.asStateFlow()

    @Volatile
    private var appContext: Context? = null

    @Synchronized
    fun init(context: Context) {
        if (appContext == null) {
            val app = context.applicationContext
            appContext = app
            _events.value = load(app)
        }
    }

    @Synchronized
    fun add(date: LocalDate, title: String, colorKey: String, note: String = ""): CalendarEvent {
        val cleanTitle = title.trim()
        require(cleanTitle.isNotEmpty()) { "title must not be blank" }
        val event = CalendarEvent(
            id = (_events.value.maxOfOrNull { it.id } ?: 0L) + 1L,
            date = date,
            title = cleanTitle,
            colorKey = EventPalette.entry(colorKey).key,
            note = note.trim(),
            createdAt = System.currentTimeMillis(),
        )
        commit(_events.value + event)
        return event
    }

    @Synchronized
    fun update(event: CalendarEvent) {
        val clean = event.copy(
            title = event.title.trim(),
            colorKey = EventPalette.entry(event.colorKey).key,
            note = event.note.trim(),
        )
        require(clean.title.isNotEmpty()) { "title must not be blank" }
        commit(_events.value.map { if (it.id == clean.id) clean else it })
    }

    @Synchronized
    fun delete(id: Long) {
        commit(_events.value.filterNot { it.id == id })
    }

    private fun commit(list: List<CalendarEvent>) {
        val ctx = appContext ?: return
        val sorted = list.sortedWith(
            compareBy<CalendarEvent> { it.date }.thenBy { it.createdAt }.thenBy { it.id }
        )
        val array = JSONArray()
        sorted.forEach { event ->
            array.put(
                JSONObject()
                    .put("id", event.id)
                    .put("date", event.date.toString())
                    .put("title", event.title)
                    .put("color", event.colorKey)
                    .put("note", event.note)
                    .put("createdAt", event.createdAt)
            )
        }
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_EVENTS, array.toString())
            .commit()
        _events.value = sorted
        JJkenWidgetProvider.refreshAll(ctx)
        DailyReminder.sync(ctx)
    }

    private fun load(context: Context): List<CalendarEvent> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_EVENTS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    val date = runCatching {
                        LocalDate.parse(obj.getString("date"))
                    }.getOrNull() ?: continue
                    val title = obj.optString("title").trim()
                    if (title.isEmpty()) continue
                    val key = obj.optString("color", "teal")
                    add(
                        CalendarEvent(
                            id = obj.optLong("id", i + 1L),
                            date = date,
                            title = title,
                            colorKey = EventPalette.entry(key).key,
                            note = obj.optString("note", ""),
                            createdAt = obj.optLong("createdAt", 0L),
                        )
                    )
                }
            }.sortedWith(compareBy<CalendarEvent> { it.date }.thenBy { it.createdAt }.thenBy { it.id })
        }.getOrElse { emptyList() }
    }
}
