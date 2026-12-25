package com.jjken.calendar

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.jjken.calendar.ui.JJkenApp
import com.jjken.calendar.reminder.DailyReminder
import com.jjken.calendar.widget.JJkenWidgetProvider
import com.jjken.calendar.widget.WidgetIntents
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    private val viewModel: CalendarViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        syncWidgetSelection(intent)
        viewModel.handleIntent(intent)
        setContent {
            JJkenApp(viewModel)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        syncWidgetSelection(intent)
        viewModel.handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        // Keeps "today", lunar dates and edits fresh every time the app returns.
        JJkenWidgetProvider.refreshAll(this)
        // Catches up on today's digest, permission changes and a new day.
        DailyReminder.sync(this)
    }

    /**
     * When a date is opened from a widget, remember it so the widget shows
     * that day as selected and its "+" button adds to the same day.
     */
    private fun syncWidgetSelection(intent: Intent?) {
        val widgetId = intent?.getIntExtra(WidgetIntents.EXTRA_WIDGET_ID, -1) ?: -1
        if (widgetId < 0) return
        val raw = intent?.getStringExtra(WidgetIntents.EXTRA_DATE)
            ?: intent?.getStringExtra(WidgetIntents.EXTRA_NEW_DATE)
            ?: return
        val date = runCatching { LocalDate.parse(raw) }.getOrNull() ?: return
        JJkenWidgetProvider.setSelectedDate(this, widgetId, date)
    }
}
