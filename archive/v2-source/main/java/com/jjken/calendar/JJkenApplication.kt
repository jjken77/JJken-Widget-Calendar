package com.jjken.calendar

import android.app.Application
import com.jjken.calendar.data.EventRepository
import com.jjken.calendar.reminder.DailyReminder

class JJkenApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        EventRepository.init(this)
        DailyReminder.ensureChannel(this)
        DailyReminder.sync(this)
    }
}
