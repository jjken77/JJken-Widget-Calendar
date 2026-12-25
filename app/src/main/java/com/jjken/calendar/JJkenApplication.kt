package com.jjken.calendar

import android.app.Application
import com.jjken.calendar.widget.CalendarChangeNotifier

class JJkenApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        CalendarChangeNotifier.ensure(this)
    }
}
