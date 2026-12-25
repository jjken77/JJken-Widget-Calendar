package com.jjken.calendar

import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import com.jjken.calendar.data.CalendarEvent
import com.jjken.calendar.data.EventRepository
import com.jjken.calendar.widget.WidgetIntents
import java.time.LocalDate
import java.time.YearMonth

sealed interface CalendarOverlay {
    data class Day(val date: LocalDate) : CalendarOverlay
    data object Settings : CalendarOverlay
}

data class EventEditor(
    val existing: CalendarEvent?,
    val date: LocalDate,
)

class CalendarViewModel : ViewModel() {
    var displayMonth by mutableStateOf(YearMonth.now())
        private set

    var selectedDate by mutableStateOf<LocalDate?>(null)
        private set

    var overlay by mutableStateOf<CalendarOverlay?>(null)
        private set

    var editor by mutableStateOf<EventEditor?>(null)
        private set

    fun previousMonth() {
        displayMonth = displayMonth.minusMonths(1)
        selectedDate = null
    }

    fun nextMonth() {
        displayMonth = displayMonth.plusMonths(1)
        selectedDate = null
    }

    fun goToday() {
        val now = LocalDate.now()
        displayMonth = YearMonth.from(now)
        selectedDate = now
    }

    /** Called by the swipeable month pager once a swipe settles. */
    fun showMonth(month: YearMonth) {
        if (month != displayMonth) {
            displayMonth = month
            selectedDate = null
        }
    }

    fun openDay(date: LocalDate) {
        displayMonth = YearMonth.from(date)
        selectedDate = date
        overlay = CalendarOverlay.Day(date)
    }

    fun openSettings() {
        overlay = CalendarOverlay.Settings
    }

    fun dismissOverlay() {
        overlay = null
    }

    /** Opens a blank editor. Used by the app's new button and the widget "+". */
    fun newEvent(date: LocalDate) {
        overlay = null
        displayMonth = YearMonth.from(date)
        selectedDate = date
        editor = EventEditor(existing = null, date = date)
    }

    fun newEventForVisibleMonth(month: YearMonth, today: LocalDate) {
        val preferred = selectedDate?.takeIf { YearMonth.from(it) == month }
            ?: if (month == YearMonth.from(today)) today else month.atDay(1)
        newEvent(preferred)
    }

    fun editEvent(event: CalendarEvent) {
        overlay = null
        displayMonth = YearMonth.from(event.date)
        selectedDate = event.date
        editor = EventEditor(existing = event, date = event.date)
    }

    fun cancelEditor() {
        editor = null
    }

    fun saveEditor(title: String, colorKey: String, note: String) {
        val current = editor ?: return
        val clean = title.trim()
        if (clean.isEmpty()) return
        if (current.existing == null) {
            EventRepository.add(current.date, clean, colorKey, note)
        } else {
            EventRepository.update(
                current.existing.copy(title = clean, colorKey = colorKey, note = note)
            )
        }
        editor = null
        openDay(current.date)
    }

    fun deleteEdited() {
        val current = editor ?: return
        val existing = current.existing ?: return
        EventRepository.delete(existing.id)
        editor = null
        overlay = null
        displayMonth = YearMonth.from(existing.date)
        selectedDate = existing.date
    }

    /** Handles every entry point: launcher, widget cells and widget buttons. */
    fun handleIntent(intent: Intent?) {
        if (intent == null) return
        val newDate = parseDate(intent.getStringExtra(WidgetIntents.EXTRA_NEW_DATE))
        if (newDate != null) {
            newEvent(newDate)
            return
        }
        val editId = intent.getLongExtra(WidgetIntents.EXTRA_EDIT_ID, -1L)
        if (editId >= 0L) {
            val found = EventRepository.events.value.firstOrNull { it.id == editId }
            if (found != null) {
                editEvent(found)
                return
            }
        }
        val date = parseDate(intent.getStringExtra(WidgetIntents.EXTRA_DATE))
        if (date != null) {
            openDay(date)
            return
        }
        if (intent.getBooleanExtra(WidgetIntents.EXTRA_SETTINGS, false)) {
            openSettings()
        }
    }

    private fun parseDate(raw: String?): LocalDate? {
        if (raw.isNullOrBlank()) return null
        return runCatching { LocalDate.parse(raw) }.getOrNull()
    }
}
