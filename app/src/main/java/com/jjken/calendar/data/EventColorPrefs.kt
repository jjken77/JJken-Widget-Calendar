package com.jjken.calendar.data

import android.content.Context

/**
 * Local, display-only colour overrides for widget labels.
 *
 * Only the event id -> palette key mapping is stored. Calendar titles, times,
 * notes and the system calendar's own colour are never copied or modified.
 */
object EventColorPrefs {
    private const val PREFS_NAME = "jjken_event_colors"
    private const val KEY_PREFIX = "event_"

    @Synchronized
    fun get(context: Context, eventId: Long): String? {
        val key = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY_PREFIX + eventId, null)
        return EventPalette.find(key)?.key
    }

    @Synchronized
    fun set(context: Context, eventId: Long, colorKey: String?) {
        val editor = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
        if (colorKey == null) {
            editor.remove(KEY_PREFIX + eventId)
        } else {
            val valid = EventPalette.find(colorKey)?.key ?: return
            editor.putString(KEY_PREFIX + eventId, valid)
        }
        editor.apply()
    }

    @Synchronized
    fun all(context: Context): Map<Long, String> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val result = HashMap<Long, String>()
        for ((name, value) in prefs.all) {
            if (!name.startsWith(KEY_PREFIX) || value !is String) continue
            val id = name.removePrefix(KEY_PREFIX).toLongOrNull() ?: continue
            val valid = EventPalette.find(value)?.key ?: continue
            result[id] = valid
        }
        return result
    }

    @Synchronized
    fun count(context: Context): Int = all(context).size

    @Synchronized
    fun clear(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().apply()
    }
}

