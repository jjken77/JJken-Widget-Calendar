package com.jjken.calendar.ui

import android.appwidget.AppWidgetManager
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.jjken.calendar.data.ColorEventEntry
import com.jjken.calendar.data.EventColorPrefs
import com.jjken.calendar.data.EventPalette
import com.jjken.calendar.data.SystemCalendarReader
import com.jjken.calendar.widget.JJkenWidgetProvider
import com.jjken.calendar.widget.WidgetPrefs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId
import java.util.Locale

/**
 * Per-event colour picker. It only writes a small local "event id -> palette
 * key" preference for the widget; the system calendar remains untouched.
 */
@Composable
fun ColorSettingsScreen(widgetId: Int, onBack: () -> Unit) {
    val context = LocalContext.current
    var monthText by rememberSaveable { mutableStateOf(initialMonth(context, widgetId).toString()) }
    val month = YearMonth.parse(monthText)
    var revision by remember { mutableIntStateOf(0) }
    var entries by remember { mutableStateOf<List<ColorEventEntry>>(emptyList()) }
    var loaded by remember { mutableStateOf(false) }
    var overrideCount by remember { mutableIntStateOf(EventColorPrefs.count(context)) }
    var editing by remember { mutableStateOf<ColorEventEntry?>(null) }

    BackHandler(onBack = onBack)
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { revision++ }
    LaunchedEffect(monthText, revision) {
        loaded = false
        val result = withContext(Dispatchers.IO) {
            SystemCalendarReader.colorEntriesForMonth(context, month)
        }
        entries = result
        overrideCount = EventColorPrefs.count(context)
        loaded = true
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(JJkenPage)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        TextButton(
            onClick = onBack,
            contentPadding = PaddingValues(horizontal = 0.dp, vertical = 4.dp),
        ) {
            Text("‹ 返回设置", color = JJkenTealDark, fontSize = 14.sp)
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = "日程颜色",
            color = JJkenTeal,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "给系统日历里的日程选 JJken 小组件标签色。只改桌面显示，小米日历本身保持原样。",
            color = JJkenMuted,
            fontSize = 13.sp,
            lineHeight = 20.sp,
        )
        Spacer(Modifier.height(14.dp))

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color.White,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { monthText = month.minusMonths(1).toString() }) {
                    Text("‹", color = JJkenTealDark, fontSize = 26.sp)
                }
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = "${month.year}年${month.monthValue}月",
                        color = JJkenInk,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "可切换月份找日程",
                        color = JJkenMuted,
                        fontSize = 11.sp,
                    )
                }
                TextButton(onClick = { monthText = month.plusMonths(1).toString() }) {
                    Text("›", color = JJkenTealDark, fontSize = 26.sp)
                }
            }
        }

        if (overrideCount > 0) {
            Spacer(Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFFDDF3ED),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(start = 14.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "已保存 $overrideCount 条颜色偏好",
                        color = JJkenTealDark,
                        fontSize = 12.sp,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = {
                        EventColorPrefs.clear(context)
                        JJkenWidgetProvider.refreshAll(context)
                        overrideCount = 0
                        revision++
                        Toast.makeText(context, "已全部恢复系统原色", Toast.LENGTH_SHORT).show()
                    }) {
                        Text("全部恢复", color = JJkenTealDark, fontSize = 12.sp)
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        when {
            !loaded -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("正在读取系统日历…", color = JJkenMuted, fontSize = 13.sp)
                }
            }

            entries.isEmpty() -> {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(20.dp)) {
                        Text(
                            text = "这个月没有读到日程",
                            color = JJkenInk,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "先在小米日历里添加日程，再回来这里选颜色。只显示系统日历中可见日历的日程。",
                            color = JJkenMuted,
                            fontSize = 13.sp,
                            lineHeight = 20.sp,
                        )
                    }
                }
            }

            else -> {
                entries.forEach { entry ->
                    EventColorRow(entry = entry, onClick = { editing = entry })
                    Spacer(Modifier.height(8.dp))
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Text(
            text = "小提示：重复日程同一个系列会一起变色。颜色偏好只保存在本机，不上传，也不会改动小米日历。",
            color = JJkenMuted,
            fontSize = 11.sp,
            lineHeight = 17.sp,
        )
        Spacer(Modifier.height(20.dp))
    }

    editing?.let { entry ->
        ColorPickerDialog(
            entry = entry,
            onDismiss = { editing = null },
            onChoose = { colorKey ->
                EventColorPrefs.set(context, entry.event.eventId, colorKey)
                JJkenWidgetProvider.refreshAll(context)
                revision++
                overrideCount = EventColorPrefs.count(context)
                editing = null
                val message = if (colorKey == null) {
                    "已恢复系统原色"
                } else {
                    "已改为${EventPalette.entry(colorKey).label}"
                }
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            },
        )
    }
}

private fun initialMonth(context: Context, widgetId: Int): YearMonth =
    if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
        WidgetPrefs.displayedMonth(context, widgetId)
    } else {
        YearMonth.now()
    }

@Composable
private fun EventColorRow(entry: ColorEventEntry, onClick: () -> Unit) {
    val event = entry.event
    val swatch = Color(EventPalette.entry(event.colorKey).argb)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .background(Color.White)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .width(6.dp)
                .height(38.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(swatch),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = event.title,
                color = JJkenInk,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = formatEventWhen(entry),
                color = JJkenMuted,
                fontSize = 12.sp,
                lineHeight = 17.sp,
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text(
                text = if (entry.overrideKey != null) "已改色" else "系统色",
                color = if (entry.overrideKey != null) JJkenTealDark else JJkenMuted,
                fontSize = 11.sp,
                fontWeight = if (entry.overrideKey != null) FontWeight.Medium else FontWeight.Normal,
            )
            Spacer(Modifier.height(2.dp))
            Text("›", color = JJkenTeal, fontSize = 22.sp)
        }
    }
}

@Composable
private fun ColorPickerDialog(
    entry: ColorEventEntry,
    onDismiss: () -> Unit,
    onChoose: (String?) -> Unit,
) {
    val event = entry.event
    val original = EventPalette.entry(event.originalColorKey)
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color.White,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
        ) {
            Column(Modifier.padding(20.dp)) {
                Text("选择日程颜色", color = JJkenTeal, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "「${event.title}」",
                    color = JJkenInk,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "只改 JJken 小组件的标签色，不会修改小米日历。",
                    color = JJkenMuted,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                )
                Spacer(Modifier.height(14.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (entry.overrideKey == null) Color(0xFFD6F2EC) else Color(0xFFF0F6F4)
                        )
                        .clickable { onChoose(null) }
                        .padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(22.dp)
                            .clip(CircleShape)
                            .background(Color(original.argb)),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "跟随系统原色",
                            color = JJkenInk,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "小米日历当前配色：${original.label}",
                            color = JJkenMuted,
                            fontSize = 11.sp,
                        )
                    }
                    if (entry.overrideKey == null) {
                        Text("✓", color = JJkenTealDark, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    }
                }

                Spacer(Modifier.height(14.dp))
                Text("或者选择 JJken 标签色", color = JJkenInk, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                EventPalette.entries.chunked(4).forEachIndexed { rowIndex, rowItems ->
                    if (rowIndex > 0) Spacer(Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                    ) {
                        rowItems.forEach { palette ->
                            val selected = entry.overrideKey == palette.key
                            Column(
                                modifier = Modifier
                                    .width(62.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { onChoose(palette.key) }
                                    .padding(vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .border(
                                            width = 2.dp,
                                            color = if (selected) JJkenTeal else Color.Transparent,
                                            shape = CircleShape,
                                        )
                                        .padding(4.dp)
                                        .clip(CircleShape)
                                        .background(Color(palette.argb)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    if (selected) {
                                        Text(
                                            "✓",
                                            color = Color.White,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                        )
                                    }
                                }
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = palette.label,
                                    color = if (selected) JJkenTealDark else JJkenMuted,
                                    fontSize = 11.sp,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("取消", color = JJkenTealDark, fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

private fun formatEventWhen(entry: ColorEventEntry): String {
    val event = entry.event
    val zone = ZoneId.systemDefault()
    val dates = SystemCalendarReader.coveredDates(
        event.beginMillis,
        event.endMillis,
        event.allDay,
        zone,
    )
    val description = if (event.allDay) {
        val first = dates.firstOrNull()
        val last = dates.lastOrNull()
        val range = when {
            first == null -> "全天"
            last == null || first == last -> "${first.monthValue}月${first.dayOfMonth}日 · 全天"
            else -> "${first.monthValue}月${first.dayOfMonth}日–${last.monthValue}月${last.dayOfMonth}日 · 全天"
        }
        range
    } else {
        val start = Instant.ofEpochMilli(event.beginMillis).atZone(zone)
        val end = Instant.ofEpochMilli(event.endMillis).atZone(zone)
        val startDate = "${start.monthValue}月${start.dayOfMonth}日"
        val timeRange = if (start.toLocalDate() == end.toLocalDate()) {
            "${time(start)}–${time(end)}"
        } else {
            "${time(start)}–${end.monthValue}月${end.dayOfMonth}日 ${time(end)}"
        }
        "$startDate $timeRange"
    }
    return if (entry.instanceCount > 1) "$description · 本月${entry.instanceCount}次" else description
}

private fun time(value: java.time.ZonedDateTime): String =
    String.format(Locale.US, "%02d:%02d", value.hour, value.minute)

