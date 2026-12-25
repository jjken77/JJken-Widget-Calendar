package com.jjken.calendar.ui

import android.Manifest
import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jjken.calendar.CalendarOverlay
import com.jjken.calendar.CalendarViewModel
import com.jjken.calendar.EventEditor
import com.jjken.calendar.data.CalendarEvent
import com.jjken.calendar.data.CalendarMath
import com.jjken.calendar.data.EventPalette
import com.jjken.calendar.data.EventRepository
import com.jjken.calendar.data.LunarInfo
import com.jjken.calendar.reminder.DailyReminder
import com.jjken.calendar.widget.JJkenWidgetProvider
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs
import kotlinx.coroutines.flow.distinctUntilChanged

private val CELL_HEIGHT: Dp = 95.dp
private val CHIP_HEIGHT: Dp = 14.dp
private val DATE_BOX: Dp = 24.dp
private val OVERFLOW_HEIGHT: Dp = 11.dp
private val EVENT_GAP: Dp = 1.dp

private val WEEKDAY_LABELS = listOf("一", "二", "三", "四", "五", "六", "日")

// A very wide, fixed page range gives years of swipeable months in both
// directions while keeping a direct page <-> YearMonth mapping.
private const val PAGER_CENTER = 12000
private const val PAGER_COUNT = 24001
private val PAGER_ANCHOR: YearMonth = YearMonth.of(2000, 1)

private fun pageForMonth(month: YearMonth): Int =
    PAGER_CENTER + (month.year - PAGER_ANCHOR.year) * 12 + (month.monthValue - PAGER_ANCHOR.monthValue)

private fun monthForPage(page: Int): YearMonth =
    PAGER_ANCHOR.plusMonths((page - PAGER_CENTER).toLong())

@Composable
fun JJkenApp(viewModel: CalendarViewModel) {
    val events by EventRepository.events.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) DailyReminder.sync(context)
    }
    // Ask once on Android 13+ for the daily digest the user requested.
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !DailyReminder.canPost(context) &&
            !DailyReminder.wasPermissionAsked(context)
        ) {
            DailyReminder.markPermissionAsked(context)
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    JJkenTheme {
        Box(
            Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
        ) {
            val editor = viewModel.editor
            if (editor != null) {
                key(editor) { EventEditorScreen(editor, viewModel) }
            } else {
                MonthScreen(viewModel, events)
            }

            val overlay = viewModel.overlay
            if (editor == null && overlay != null) {
                key(overlay) { OverlaySheet(viewModel, overlay, events) }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// Month screen (white, clean, same dense month grid as the widget)
// ---------------------------------------------------------------------------

@Composable
private fun MonthScreen(viewModel: CalendarViewModel, events: List<CalendarEvent>) {
    val today = LocalDate.now()
    val pagerState = rememberPagerState(
        initialPage = pageForMonth(viewModel.displayMonth),
        pageCount = { PAGER_COUNT },
    )

    // Arrows, "回到今天" and intents from the widget change the ViewModel's
    // month. Keep the pager in sync with those programmatic changes.
    LaunchedEffect(viewModel.displayMonth) {
        val targetPage = pageForMonth(viewModel.displayMonth)
        if (targetPage != pagerState.currentPage) {
            if (abs(targetPage - pagerState.currentPage) <= 2) {
                pagerState.animateScrollToPage(targetPage)
            } else {
                pagerState.scrollToPage(targetPage)
            }
        }
    }

    // A manual left/right swipe settles on a neighbouring page. Only then do
    // we update the month (and clear the old selection), so a drag never races
    // with the arrow-driven sync above.
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { page -> viewModel.showMonth(monthForPage(page)) }
    }

    HorizontalPager(
        state = pagerState,
        modifier = Modifier
            .fillMaxSize()
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) { page ->
        MonthPage(
            month = monthForPage(page),
            today = today,
            events = events,
            viewModel = viewModel,
        )
    }
}

@Composable
private fun MonthPage(
    month: YearMonth,
    today: LocalDate,
    events: List<CalendarEvent>,
    viewModel: CalendarViewModel,
) {
    val weeks = remember(month) { CalendarMath.weeksFor(month) }
    val byDate = remember(events) { events.groupBy { it.date } }
    val monthCount = remember(events, month) { events.count { YearMonth.from(it.date) == month } }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 14.dp, top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "JJken",
                color = JJkenTeal,
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.weight(1f))
            RoundNavButton("‹", viewModel::previousMonth)
            Text(
                text = "${month.year}年${month.monthValue}月",
                color = JJkenInk,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
            RoundNavButton("›", viewModel::nextMonth)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(top = 1.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (month != YearMonth.from(today)) {
                Text(
                    text = "回到今天",
                    color = JJkenTealDark,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = viewModel::goToday)
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                )
            } else {
                Text(text = "月视图 · 仅本机保存", color = JJkenMuted, fontSize = 12.sp)
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = "设置",
                color = JJkenTealDark,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = viewModel::openSettings)
                    .padding(horizontal = 9.dp, vertical = 6.dp),
            )
            Spacer(Modifier.width(3.dp))
            Button(
                onClick = { viewModel.newEventForVisibleMonth(month, today) },
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = JJkenTeal,
                    contentColor = Color.White,
                ),
                contentPadding = PaddingValues(horizontal = 13.dp, vertical = 0.dp),
                modifier = Modifier.height(36.dp),
            ) {
                Text("＋ 新建日程", fontSize = 13.sp, fontWeight = FontWeight.Medium)
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp)
                .padding(bottom = 3.dp),
        ) {
            WEEKDAY_LABELS.forEach { label ->
                Text(
                    text = label,
                    modifier = Modifier.weight(1f),
                    color = JJkenTeal,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                )
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp),
            shape = RoundedCornerShape(16.dp),
            color = Color.White,
            border = BorderStroke(1.dp, JJkenGridLine),
            shadowElevation = 1.dp,
        ) {
            Column(Modifier.clip(RoundedCornerShape(16.dp))) {
                weeks.forEach { week ->
                    Row(Modifier.fillMaxWidth()) {
                        week.forEach { date ->
                            if (date == null) {
                                BlankDayCell()
                            } else {
                                val dateEvents = byDate[date].orEmpty()
                                DayCell(
                                    date = date,
                                    events = dateEvents,
                                    isToday = date == today,
                                    isSelected = date == viewModel.selectedDate,
                                    onClick = { viewModel.openDay(date) },
                                    onEdit = { viewModel.editEvent(it) },
                                )
                            }
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(top = 10.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (monthCount == 0) {
                    "这个月还没有日程，点日期或「新建日程」开始记录"
                } else {
                    "这个月共 $monthCount 条日程"
                },
                color = JJkenMuted,
                fontSize = 12.sp,
            )
        }
    }
}

@Composable
private fun RoundNavButton(label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = JJkenTealDark,
            fontSize = 27.sp,
            lineHeight = 27.sp,
            fontWeight = FontWeight.Light,
            textAlign = TextAlign.Center,
        )
    }
}

private fun Modifier.cellGridLines(): Modifier = drawBehind {
    val stroke = 1.dp.toPx()
    drawLine(
        color = JJkenGridLine,
        start = Offset(size.width - stroke / 2f, 0f),
        end = Offset(size.width - stroke / 2f, size.height),
        strokeWidth = stroke,
    )
    drawLine(
        color = JJkenGridLine,
        start = Offset(0f, size.height - stroke / 2f),
        end = Offset(size.width, size.height - stroke / 2f),
        strokeWidth = stroke,
    )
}

@Composable
private fun RowScope.BlankDayCell() {
    Box(
        Modifier
            .weight(1f)
            .height(CELL_HEIGHT)
            .cellGridLines()
    )
}

@Composable
private fun RowScope.DayCell(
    date: LocalDate,
    events: List<CalendarEvent>,
    isToday: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    onEdit: (CalendarEvent) -> Unit,
) {
    val sorted = remember(events) { events.sortedWith(compareBy({ it.createdAt }, { it.id })) }
    val selectedModifier = if (isSelected) {
        Modifier.border(1.5.dp, JJkenTeal, RoundedCornerShape(4.dp))
    } else {
        Modifier
    }
    Column(
        modifier = Modifier
            .weight(1f)
            .height(CELL_HEIGHT)
            .cellGridLines()
            .then(selectedModifier)
            .clickable(onClick = onClick)
            .padding(horizontal = 1.dp, vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(DATE_BOX), contentAlignment = Alignment.Center) {
            if (isToday) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(JJkenTeal, CircleShape)
                )
            }
            Text(
                text = date.dayOfMonth.toString(),
                color = if (isToday) Color.White else JJkenInk,
                fontSize = 16.sp,
                lineHeight = 17.sp,
                fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
            )
        }
        Text(
            text = LunarInfo.label(date),
            color = if (isToday) JJkenTealDark else JJkenMuted,
            fontSize = 8.sp,
            lineHeight = 9.sp,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(1.dp))
        for (index in 0 until 3) {
            if (index < sorted.size) {
                val event = sorted[index]
                EventTag(
                    event = event,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(CHIP_HEIGHT),
                    onClick = { onEdit(event) },
                )
            } else {
                Spacer(
                    Modifier
                        .fillMaxWidth()
                        .height(CHIP_HEIGHT)
                )
            }
            if (index < 2) Spacer(Modifier.height(EVENT_GAP))
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(OVERFLOW_HEIGHT),
            contentAlignment = Alignment.CenterEnd,
        ) {
            if (sorted.size > 3) {
                Text(
                    text = "+${sorted.size - 3}",
                    color = JJkenMuted,
                    fontSize = 8.5.sp,
                    lineHeight = 10.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(end = 2.dp),
                )
            }
        }
    }
}

@Composable
private fun EventTag(
    event: CalendarEvent,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val color = Color(EventPalette.entry(event.colorKey).argb)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(3.dp))
            .background(color)
            .clickable(onClick = onClick)
            .padding(horizontal = 3.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            text = event.title,
            color = Color.White,
            fontSize = 8.sp,
            lineHeight = 9.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// ---------------------------------------------------------------------------
// Bottom sheets: day agenda + settings
// ---------------------------------------------------------------------------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OverlaySheet(
    viewModel: CalendarViewModel,
    overlay: CalendarOverlay,
    events: List<CalendarEvent>,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = viewModel::dismissOverlay,
        sheetState = sheetState,
        containerColor = Color.White,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
    ) {
        when (overlay) {
            is CalendarOverlay.Day -> DaySheet(viewModel, overlay.date, events)
            CalendarOverlay.Settings -> SettingsSheet()
        }
    }
}

@Composable
private fun DaySheet(
    viewModel: CalendarViewModel,
    date: LocalDate,
    events: List<CalendarEvent>,
) {
    val dayEvents = remember(events, date) {
        events.filter { it.date == date }.sortedWith(compareBy({ it.createdAt }, { it.id }))
    }
    val isToday = date == LocalDate.now()
    Column(
        Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, bottom = 22.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "${date.monthValue}月${date.dayOfMonth}日",
                color = JJkenInk,
                fontSize = 25.sp,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = CalendarMath.weekdayLabel(date),
                color = JJkenMuted,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 7.dp),
            )
            Spacer(Modifier.weight(1f))
            if (isToday) {
                Surface(shape = RoundedCornerShape(20.dp), color = JJkenTealSoft) {
                    Text(
                        text = "今天",
                        color = JJkenTealDark,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 4.dp),
                    )
                }
            }
        }
        Text(
            text = "${date.year}年 · ${LunarInfo.label(date)}",
            color = JJkenTealDark,
            fontSize = 12.sp,
            modifier = Modifier.padding(top = 1.dp),
        )
        Spacer(Modifier.height(12.dp))

        if (dayEvents.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFFF3F8F6))
                    .padding(vertical = 26.dp),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("这一天还没有日程", color = JJkenInk, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(4.dp))
                    Text("点下面按钮记下来吧", color = JJkenMuted, fontSize = 12.sp)
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                dayEvents.forEach { event ->
                    DayEventRow(event, onClick = { viewModel.editEvent(event) })
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Button(
            onClick = { viewModel.newEvent(date) },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = JJkenTeal,
                contentColor = Color.White,
            ),
        ) {
            Text("＋ 添加这一天的新日程", fontSize = 15.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun DayEventRow(event: CalendarEvent, onClick: () -> Unit) {
    val color = Color(EventPalette.entry(event.colorKey).argb)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFFF4F9F7))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(4.dp)
                .height(34.dp)
                .background(color, RoundedCornerShape(2.dp))
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = event.title,
                color = JJkenInk,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (event.note.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = event.note,
                    color = JJkenMuted,
                    fontSize = 12.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.width(8.dp))
        Text("编辑", color = JJkenTealDark, fontSize = 11.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun SettingsSheet() {
    val context = LocalContext.current
    val initialReminder = remember { DailyReminder.settings(context) }
    var reminderEnabled by remember { mutableStateOf(initialReminder.enabled) }
    var reminderHour by remember { mutableIntStateOf(initialReminder.hour) }
    var reminderMinute by remember { mutableIntStateOf(initialReminder.minute) }
    var notificationGranted by remember { mutableStateOf(DailyReminder.canPost(context)) }
    var exactAlarmGranted by remember { mutableStateOf(DailyReminder.canScheduleExact(context)) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        notificationGranted = DailyReminder.canPost(context)
        exactAlarmGranted = DailyReminder.canScheduleExact(context)
        val latest = DailyReminder.settings(context)
        reminderEnabled = latest.enabled
        reminderHour = latest.hour
        reminderMinute = latest.minute
    }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, bottom = 26.dp)
    ) {
        Text("设置", color = JJkenInk, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))

        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFFF3F8F6),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            text = "每日日程提醒",
                            color = JJkenInk,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "只在当天有日程时通知，一天一条汇总",
                            color = JJkenMuted,
                            fontSize = 11.5.sp,
                        )
                    }
                    Switch(
                        checked = reminderEnabled,
                        onCheckedChange = { enabled ->
                            reminderEnabled = enabled
                            DailyReminder.setEnabled(context, enabled)
                        },
                    )
                }

                if (reminderEnabled) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(JJkenGridLine)
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                TimePickerDialog(
                                    context,
                                    { _, hour, minute ->
                                        reminderHour = hour
                                        reminderMinute = minute
                                        DailyReminder.setTime(context, hour, minute)
                                    },
                                    reminderHour,
                                    reminderMinute,
                                    true,
                                ).show()
                            }
                            .padding(vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("提醒时间", color = JJkenInk, fontSize = 13.sp)
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = "%02d:%02d".format(reminderHour, reminderMinute),
                            color = JJkenTealDark,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.width(5.dp))
                        Text("修改 ›", color = JJkenMuted, fontSize = 12.sp)
                    }

                    if (!notificationGranted) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "系统还没允许通知，到点不会弹出",
                                color = JJkenDanger,
                                fontSize = 12.sp,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "去允许",
                                color = JJkenTealDark,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        runCatching { context.startActivity(intent) }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                            )
                        }
                    } else if (!exactAlarmGranted) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "系统没允许准时提醒，通知可能稍有延后",
                                color = JJkenDanger,
                                fontSize = 12.sp,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = "去允许",
                                color = JJkenTealDark,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        val intent = Intent(
                                            Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                            Uri.parse("package:${context.packageName}"),
                                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        runCatching { context.startActivity(intent) }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFFF3F8F6),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                SettingLine("数据", "仅保存在这台手机，不联网、不上传、不做云端备份")
                SettingLine("小组件", "半透明暗色月历，每天最多显示 3 条日程，其余显示 +N")
                SettingLine("操作", "点日期看当天；点彩色日程直接编辑；点 ＋ 记一条新日程")
            }
        }
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = {
                val ok = JJkenWidgetProvider.requestPin(context)
                val hint = if (ok) {
                    "已发送添加请求；若桌面没有出现，请按下方说明手动添加"
                } else {
                    "当前桌面不支持直接添加，请按下方说明手动添加"
                }
                Toast.makeText(context, hint, Toast.LENGTH_LONG).show()
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = JJkenTeal,
                contentColor = Color.White,
            ),
        ) {
            Text("添加桌面月视图小组件", fontSize = 15.sp, fontWeight = FontWeight.Medium)
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = "也可以长按桌面空白处 → 小部件 → 安卓小部件 → JJken。添加到桌面后，可点小组件里的＋直接写日程。",
            color = JJkenMuted,
            fontSize = 12.sp,
            lineHeight = 18.sp,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "小米 / 红米提示：如果点上面按钮没有反应，请到 系统设置 → 应用 → JJken → 权限 → 桌面快捷方式 打开权限后再试。",
            color = JJkenMuted,
            fontSize = 12.sp,
            lineHeight = 18.sp,
        )
        Spacer(Modifier.height(14.dp))
        Text("JJken 2.0 · 单机日历", color = JJkenMuted, fontSize = 11.sp)
    }
}

@Composable
private fun SettingLine(title: String, body: String) {
    Row(Modifier.padding(vertical = 5.dp)) {
        Text(
            text = title,
            color = JJkenTealDark,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.width(50.dp),
        )
        Text(text = body, color = JJkenInk, fontSize = 12.sp, lineHeight = 18.sp)
    }
}

// ---------------------------------------------------------------------------
// Full-screen editor
// ---------------------------------------------------------------------------

@Composable
private fun EventEditorScreen(editor: EventEditor, viewModel: CalendarViewModel) {
    val existing = editor.existing
    var title by remember(editor) { mutableStateOf(existing?.title ?: "") }
    var note by remember(editor) { mutableStateOf(existing?.note ?: "") }
    var colorKey by remember(editor) {
        mutableStateOf(existing?.colorKey ?: EventPalette.defaultKeyFor(editor.date))
    }
    var askDelete by remember(editor) { mutableStateOf(false) }
    val date = editor.date

    BackHandler { viewModel.cancelEditor() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(JJkenPage)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 24.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 10.dp, top = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (existing == null) "新建日程" else "编辑日程",
                color = JJkenInk,
                fontSize = 25.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = viewModel::cancelEditor) {
                Text("取消", color = JJkenMuted, fontSize = 15.sp)
            }
        }

        Spacer(Modifier.height(8.dp))
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFFECF7F4),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("日期", color = JJkenTealDark, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "${date.year}年${date.monthValue}月${date.dayOfMonth}日 · ${CalendarMath.weekdayLabel(date)}",
                        color = JJkenInk,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Text(
                    text = LunarInfo.label(date),
                    color = JJkenTealDark,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .padding(top = 16.dp)
        ) {
            OutlinedTextField(
                value = title,
                onValueChange = { if (it.length <= 60) title = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("标题") },
                placeholder = { Text("例如：给妈妈过生日") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
            )

            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("颜色", color = JJkenInk, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.width(8.dp))
                Text(
                    text = EventPalette.entry(colorKey).label,
                    color = JJkenTealDark,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                EventPalette.entries.forEach { entry ->
                    ColorChoice(
                        entry = entry,
                        selected = entry.key == colorKey,
                        onClick = { colorKey = entry.key },
                    )
                }
            }

            Spacer(Modifier.height(18.dp))
            OutlinedTextField(
                value = note,
                onValueChange = { if (it.length <= 300) note = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("备注（可选）") },
                placeholder = { Text("地点、要带的东西……") },
                minLines = 3,
                maxLines = 5,
                shape = RoundedCornerShape(14.dp),
            )

            Spacer(Modifier.height(22.dp))
            val canSave = title.isNotBlank()
            Button(
                onClick = { viewModel.saveEditor(title, colorKey, note) },
                enabled = canSave,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(15.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = JJkenTeal,
                    contentColor = Color.White,
                    disabledContainerColor = Color(0xFFBFD8D3),
                    disabledContentColor = Color.White,
                ),
            ) {
                Text("保存日程", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }
            if (existing != null) {
                Spacer(Modifier.height(8.dp))
                TextButton(
                    onClick = { askDelete = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                ) {
                    Text("删除这条日程", color = JJkenDanger, fontSize = 14.sp)
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(
                text = "日程只保存在这台手机上",
                color = JJkenMuted,
                fontSize = 11.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (askDelete && existing != null) {
        AlertDialog(
            onDismissRequest = { askDelete = false },
            title = { Text("删除日程？") },
            text = { Text("「${existing.title}」将被永久删除，此操作不能撤销。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        askDelete = false
                        viewModel.deleteEdited()
                    }
                ) {
                    Text("删除", color = JJkenDanger)
                }
            },
            dismissButton = {
                TextButton(onClick = { askDelete = false }) {
                    Text("取消", color = JJkenMuted)
                }
            },
            containerColor = Color.White,
        )
    }
}

@Composable
private fun ColorChoice(
    entry: EventPalette.Entry,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
            .border(
                width = 2.dp,
                color = if (selected) JJkenTeal else Color.Transparent,
                shape = CircleShape,
            )
            .padding(4.dp)
            .clip(CircleShape)
            .background(Color(entry.argb)),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Text(
                text = "✓",
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
