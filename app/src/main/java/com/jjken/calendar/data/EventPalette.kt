package com.jjken.calendar.data

/** The eight label colours used for calendar entries on the widget. */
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

    /** Returns null for missing/unknown preference values instead of falling back. */
    fun find(key: String?): Entry? = key?.let { byKey[it] }

    /**
     * Xiaomi Calendar lets users pick arbitrary colours. The widget uses eight
     * fixed, high-contrast label backgrounds, so pick the visually closest one.
     */
    fun nearestKey(argb: Int): String {
        if (argb == 0) return "blue"
        val r = (argb shr 16) and 0xFF
        val g = (argb shr 8) and 0xFF
        val b = argb and 0xFF
        return entries.minByOrNull { entry ->
            val er = (entry.argb shr 16) and 0xFF
            val eg = (entry.argb shr 8) and 0xFF
            val eb = entry.argb and 0xFF
            val dr = r - er
            val dg = g - eg
            val db = b - eb
            dr * dr + dg * dg + db * db
        }?.key ?: "teal"
    }
}
