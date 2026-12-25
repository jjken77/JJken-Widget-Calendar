package com.jjken.calendar
 
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.jjken.calendar.data.SystemCalendarReader
import com.jjken.calendar.ui.JJkenTheme
import com.jjken.calendar.ui.SetupScreen
import com.jjken.calendar.widget.CalendarChangeNotifier
import com.jjken.calendar.widget.JJkenWidgetProvider
import com.jjken.calendar.widget.WidgetIntents

/**
 * No LAUNCHER intent-filter: this Activity is only opened by
 *  - Android's widget configure flow the first time a widget is added, or
 *  - the small gear on the widget.
 *
 * A fresh install therefore creates no home-screen or app-drawer icon.
 */
class MainActivity : ComponentActivity() {
    private var configureWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID
    private var targetWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureWidgetId = intent?.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        targetWidgetId = intent?.getIntExtra(
            WidgetIntents.EXTRA_WIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        if (configureWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            // If the user backs out without granting permission, don't add a
            // permanently blank widget.
            setResult(RESULT_CANCELED)
            if (SystemCalendarReader.hasReadPermission(this)) {
                finishConfigureOk()
                return
            }
        }

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
        )
        setContent {
            JJkenTheme {
                SetupScreen(
                    configureMode = configureWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID,
                    widgetId = targetWidgetId,
                    onConfigureAllowed = ::finishConfigureOk,
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (SystemCalendarReader.hasReadPermission(this)) {
            CalendarChangeNotifier.ensure(this)
            JJkenWidgetProvider.refreshAll(this)
        }
    }

    private fun finishConfigureOk() {
        val result = Intent().putExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            configureWidgetId,
        )
        setResult(RESULT_OK, result)
        finish()
    }
}
