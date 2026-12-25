package com.jjken.calendar.ui

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.jjken.calendar.data.SystemCalendarReader
import com.jjken.calendar.widget.CalendarChangeNotifier
import com.jjken.calendar.widget.JJkenWidgetProvider

/**
 * Tiny one-time setup / widget settings screen. It is deliberately not a
 * launcher activity, so the app has no home-screen or app-drawer icon.
 */
@Composable
fun SetupScreen(
    configureMode: Boolean,
    widgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID,
    onConfigureAllowed: () -> Unit,
) {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(SystemCalendarReader.hasReadPermission(context)) }
    var deniedOnce by remember { mutableStateOf(false) }
    var showColors by rememberSaveable { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { allowed ->
        granted = allowed
        if (allowed) {
            CalendarChangeNotifier.ensure(context)
            JJkenWidgetProvider.refreshAll(context)
            if (configureMode) onConfigureAllowed()
        } else {
            deniedOnce = true
        }
    }

    // If the user grants READ_CALENDAR manually in system settings and comes
    // back, reflect it immediately (and finish the widget-configure flow).
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val allowedNow = SystemCalendarReader.hasReadPermission(context)
        if (allowedNow && !granted) {
            granted = true
            CalendarChangeNotifier.ensure(context)
            JJkenWidgetProvider.refreshAll(context)
            if (configureMode) onConfigureAllowed()
        }
    }

    if (granted && showColors) {
        ColorSettingsScreen(widgetId = widgetId, onBack = { showColors = false })
        return
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(JJkenPage)
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 14.dp),
    ) {
        Text(
            text = "JJken 桌面日历",
            color = JJkenTeal,
            fontSize = 28.sp,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "只做桌面上的月历小组件，日程来自手机的系统日历",
            color = JJkenMuted,
            fontSize = 13.sp,
            lineHeight = 19.sp,
        )
        Spacer(Modifier.height(22.dp))

        if (!granted) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color.White,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(18.dp)) {
                    Text(
                        text = "允许读取日历",
                        color = JJkenInk,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "为了让小组件显示小米日历里的日程，需要允许读取系统日历。",
                        color = JJkenInk,
                        fontSize = 14.sp,
                        lineHeight = 21.sp,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "· 只读取，不修改、不删除你的系统日程\n· 不保存第二份日程，不联网、不上传\n· 不会在桌面出现 App 图标",
                        color = JJkenMuted,
                        fontSize = 13.sp,
                        lineHeight = 21.sp,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "下面的系统权限弹窗请选「始终允许」，这样桌面小组件在后台才能读取日历。",
                        color = JJkenTealDark,
                        fontSize = 12.sp,
                        lineHeight = 18.sp,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = { permissionLauncher.launch(Manifest.permission.READ_CALENDAR) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = JJkenTeal,
                    contentColor = Color.White,
                ),
            ) {
                Text(
                    if (configureMode) "允许读取日历并添加小组件" else "允许读取日历",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
            if (deniedOnce) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "没有获得授权，小组件暂时无法显示日程。若系统不再弹授权框，可以到系统设置 → 应用 → JJken 桌面日历 → 权限 → 日历 / 日程 里手动允许。",
                    color = JJkenDanger,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                )
                TextButton(
                    onClick = {
                        val intent = Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:${context.packageName}"),
                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        runCatching { context.startActivity(intent) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("打开应用权限设置", color = JJkenTealDark, fontSize = 13.sp)
                }
            }
        } else {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = Color.White,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(18.dp)) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .background(JJkenTeal, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("✓", color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "已连接系统日历",
                        color = JJkenInk,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "桌面小组件会显示小米日历里的日程：每天最多 3 条彩色标签，更多显示 +N。",
                        color = JJkenInk,
                        fontSize = 14.sp,
                        lineHeight = 21.sp,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "新增、修改、删除、提醒、重复日程都在小米日历里操作即可。这里只读显示，不保存任何日程；只额外保存你选的标签颜色偏好，没有网络权限。",
                        color = JJkenMuted,
                        fontSize = 13.sp,
                        lineHeight = 20.sp,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = { showColors = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = JJkenTeal,
                    contentColor = Color.White,
                ),
            ) {
                Text("调整日程颜色", fontSize = 15.sp, fontWeight = FontWeight.Medium)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "给每条日程单独选 JJken 标签色，只改小组件的显示，不会修改小米日历。",
                color = JJkenMuted,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
            Spacer(Modifier.height(12.dp))
            OutlinedButton(
                onClick = {
                    CalendarChangeNotifier.ensure(context)
                    JJkenWidgetProvider.refreshAll(context)
                    Toast.makeText(context, "已刷新桌面小组件", Toast.LENGTH_SHORT).show()
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text("刷新桌面小组件", color = JJkenTealDark, fontSize = 14.sp)
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { (context as? android.app.Activity)?.finish() },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text("完成", color = JJkenTealDark, fontSize = 14.sp)
            }
            Spacer(Modifier.height(18.dp))
            Text(
                text = "第一次添加小组件：长按桌面空白处 → 小部件 → 安卓小部件 → JJken 月历。之后桌面只会显示小组件，不会有 App 图标。",
                color = JJkenMuted,
                fontSize = 12.sp,
                lineHeight = 19.sp,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "如果小米日历里刚改过日程，桌面组件通常会自动刷新；没有变化时点小组件上的「今」或回来点上面的刷新即可。",
                color = JJkenMuted,
                fontSize = 12.sp,
                lineHeight = 19.sp,
            )
        }
        Spacer(Modifier.height(20.dp))
        Text(
            text = "数据来自系统日历 · 无网络权限 · 日程只保留在你手机里",
            color = JJkenMuted,
            fontSize = 11.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
