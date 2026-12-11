package cc.ccwu.johan.daxiaozhu.ui.me

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import cc.ccwu.johan.daxiaozhu.ui.theme.surfaceAlpha
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.DirectionsWalk
import androidx.compose.material.icons.filled.PlayArrow
import cc.ccwu.johan.daxiaozhu.data.CryptoUtil
import cc.ccwu.johan.daxiaozhu.net.ZeppClient
import cc.ccwu.johan.daxiaozhu.notify.StepAlarmReceiver
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawBehind
import androidx.compose.material.icons.outlined.School
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Insights
import androidx.compose.material.icons.outlined.CalendarMonth

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Base64
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cc.ccwu.johan.daxiaozhu.BuildConfig
import cc.ccwu.johan.daxiaozhu.MainState
import cc.ccwu.johan.daxiaozhu.R
import cc.ccwu.johan.daxiaozhu.SubPage
import cc.ccwu.johan.daxiaozhu.data.CalendarConfig
import cc.ccwu.johan.daxiaozhu.data.ScheduleUtils
import cc.ccwu.johan.daxiaozhu.data.StudentProfile
import cc.ccwu.johan.daxiaozhu.data.TimetableJson
import cc.ccwu.johan.daxiaozhu.net.KingoClient
import cc.ccwu.johan.daxiaozhu.net.NetDiag
import cc.ccwu.johan.daxiaozhu.net.KingoException
import cc.ccwu.johan.daxiaozhu.ui.common.*
import cc.ccwu.johan.daxiaozhu.ui.theme.ACCENT_SCHEMES
import cc.ccwu.johan.daxiaozhu.ui.theme.BG_SCHEMES
import cc.ccwu.johan.daxiaozhu.ui.theme.SURFACE_SCHEMES
import cc.ccwu.johan.daxiaozhu.ui.theme.LocalBackdropEnabled
import cc.ccwu.johan.daxiaozhu.ui.theme.LocalDzxColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun MeScreen(state: MainState) {
    val c = LocalDzxColors.current
    val scope = rememberCoroutineScope()
    var showProfileSheet by remember { mutableStateOf(false) }
    var showSyncConfirm by remember { mutableStateOf(false) }
    var showJwBindDialog by remember { mutableStateOf(false) }
    var showHiddenSheet by remember { mutableStateOf(false) }
    var showAboutAuthorSheet by remember { mutableStateOf(false) }
    var stepQuickRunning by remember { mutableStateOf(false) }

    val p = state.profile

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (LocalBackdropEnabled.current) Color.Transparent else c.bg)
    ) {
        Text(
            text = "我的",
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            color = c.text,
            modifier = Modifier.padding(start = 18.dp, top = 14.dp, bottom = 10.dp)
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp)
                .padding(bottom = 24.dp)
        ) {
            // ── 个人信息卡 ──
            // 不是「几行堆在卡片里」，而是一张设计过的卡：
            // 右上角有主题色柔光、头像用渐变圆、学号做成胶囊徽章、
            // 账号管理单独一条带状态徽章的行。
            val glassOn = LocalBackdropEnabled.current
            val cardAlpha = if (glassOn) surfaceAlpha(c.isDark) else 1f
            val bindLabel = when {
                state.jwUser.isNotBlank() && state.cxPhone.isNotBlank() -> "教务 · 学习通"
                state.jwUser.isNotBlank() -> "已绑定教务"
                state.cxPhone.isNotBlank() -> "已绑定学习通"
                else -> "未绑定"
            }
            val bound = state.jwUser.isNotBlank() || state.cxPhone.isNotBlank()

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(20.dp))
                    .background(c.card.copy(alpha = cardAlpha))
                    .border(
                        width = 1.dp,
                        color = if (glassOn) Color.White.copy(alpha = if (c.isDark) 0.10f else 0.55f)
                        else Color.Transparent,
                        shape = RoundedCornerShape(20.dp)
                    )
                    .drawBehind {
                        // 右上角一团主题色柔光，让卡片不是一块死板的色块
                        val r = size.width * 0.62f
                        val cx = size.width * 0.88f
                        val cy = -size.height * 0.15f
                        drawCircle(
                            brush = androidx.compose.ui.graphics.Brush.radialGradient(
                                colors = listOf(c.accent.copy(alpha = if (c.isDark) 0.22f else 0.13f), Color.Transparent),
                                center = Offset(cx, cy),
                                radius = r
                            ),
                            radius = r,
                            center = Offset(cx, cy)
                        )
                    }
            ) {
                // ① 身份区
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showProfileSheet = true }
                        .padding(start = 16.dp, end = 14.dp, top = 16.dp, bottom = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(
                                androidx.compose.ui.graphics.Brush.linearGradient(
                                    listOf(c.accent, c.accent.copy(alpha = 0.66f))
                                )
                            )
                            .border(1.dp, c.onAccent.copy(alpha = 0.16f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(p.name.take(1), fontSize = 22.sp, fontWeight = FontWeight.Bold, color = c.onAccent)
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                p.name.ifBlank { "未登录" },
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = c.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (p.studentId.isNotBlank()) {
                                Text(
                                    p.studentId,
                                    fontSize = 10.sp,
                                    color = c.sub,
                                    maxLines = 1,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(c.fill)
                                        .padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            listOfNotNull(
                                p.className.takeIf { it.isNotBlank() },
                                p.major.takeIf { it.isNotBlank() }
                            ).distinct().joinToString(" · ").ifBlank { "点击完善个人信息" },
                            fontSize = 12.sp, color = c.sub, maxLines = 1, overflow = TextOverflow.Ellipsis
                        )
                    }
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null, tint = c.ter, modifier = Modifier.size(18.dp)
                    )
                }

                HorizontalDivider(color = c.line, thickness = 0.5.dp)

                // ② 账号管理入口：带状态徽章
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { state.subPage = SubPage.ACCOUNTS }
                        .padding(start = 16.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(c.accentSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Outlined.ManageAccounts,
                            contentDescription = null,
                            tint = c.accent,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text("账号数据管理", fontSize = 13.sp, color = c.text, modifier = Modifier.weight(1f))
                    Text(
                        bindLabel,
                        fontSize = 10.sp,
                        color = if (bound) c.accent else c.ter,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (bound) c.accentSoft else c.fill)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null, tint = c.ter, modifier = Modifier.size(16.dp)
                    )
                }

                HorizontalDivider(color = c.line, thickness = 0.5.dp)

                // ③ 出门散个步：刷步数入口（账号在账号数据管理里配置）
                // 🔧 2.3.0 外校模式 / ext 版不提供刷步数功能
                if (!state.settings.externalMode && !cc.ccwu.johan.daxiaozhu.data.EXT_EDITION) Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { state.subPage = SubPage.STEPS }
                        .padding(start = 16.dp, end = 14.dp, top = 12.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(9.dp))
                            .background(c.accentSoft),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Outlined.DirectionsWalk,
                            contentDescription = null,
                            tint = c.accent,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text("出门散个步", fontSize = 13.sp, color = c.text, modifier = Modifier.weight(1f))

                    // 一键启动：主题色圆形播放按钮，点一下直接用上次的步数开刷
                    //（点按钮 = 直接刷；点行其他区域 = 打开设置面板）
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(CircleShape)
                            .background(c.accent)
                            .clickable {
                                if (stepQuickRunning) return@clickable
                                val user = state.settings.zeppUser
                                if (user.isBlank()) {
                                    state.showToast("先到「账号数据管理」绑定 Zepp Life 账号")
                                } else {
                                    stepQuickRunning = true
                                    state.showToast("正在同步 ${state.settings.quickSteps} 步…")
                                    scope.launch {
                                        val res = withContext(Dispatchers.IO) {
                                            ZeppClient.sync(
                                                user,
                                                CryptoUtil.decrypt(state.settings.zeppPassEnc),
                                                state.settings.quickSteps
                                            )
                                        }
                                        stepQuickRunning = false
                                        state.showToast(res.msg)
                                        if (res.ok) {
                                            state.updateSettings { it.copy(lastSteps = state.settings.quickSteps) }
                                        }
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.PlayArrow,
                            contentDescription = "立即刷步数",
                            tint = c.onAccent,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null, tint = c.ter, modifier = Modifier.size(16.dp)
                    )
                }
            }

            // 通知与提醒：入口收成一行，开关/预设/权限都放到独立页面
            DzxSectionTitle("通知与提醒")
            DzxCard {
                Spacer(Modifier.height(4.dp))
                DzxPillRow(
                    "课前通知",
                    if (state.settings.classNotify) "已开启 · 提前 ${state.settings.classNotifyMinutes} 分钟" else "未开启 · 提前时间与权限",
                    onClick = { state.subPage = SubPage.CLASS_NOTIFY }
                )
                Spacer(Modifier.height(4.dp))
            }

            // 学期与日程
            DzxSectionTitle("学期与日程")
            DzxCard {
                Spacer(Modifier.height(4.dp))
                val schedName = when {
                    state.settings.externalMode && state.settings.customTimes.isNotEmpty() -> "导入作息"
                    state.settings.schedMode == "standard" -> "标准作息"
                    state.settings.schedMode == "summer" -> "夏令作息"
                    else -> "按日期自动"
                }
                // 🔧 2.3.0 的「导入课表」入口已移除：外校同学用专门的外校版，
                //    本校同学走教务系统绑定自动同步，不需要 AI 转 JSON 这条路。
                // 学期设置 + 上课时间合并为一个整页
                DzxPillRow(
                    "学期设置",
                    "${state.settings.startDate.drop(5)} 开学 · ${state.settings.totalWeeks} 周 · $schedName",
                    onClick = { state.subPage = SubPage.SETTINGS }
                )
                // 🔧 ext 版：校历是升达官网的图片，外校用不上，整行阉割
                if (!cc.ccwu.johan.daxiaozhu.data.EXT_EDITION) {
                    DzxPillRow("校历", "看这学期怎么排", onClick = { state.subPage = SubPage.CALENDAR })
                }
                Spacer(Modifier.height(4.dp))
            }

            // 界面与课程
            DzxSectionTitle("界面与课程")
            DzxCard {
                Spacer(Modifier.height(4.dp))
                val fsLab = when (state.settings.fontScale) {
                    "s" -> "界面小"
                    "l" -> "界面大"
                    else -> "标准"
                }
                val gfsLab = when (state.settings.gridFontScale) {
                    "s" -> "课表小"
                    "l" -> "课表大"
                    else -> "课表标准"
                }
                val themeLab = if (state.settings.colorTheme == "tea") "淡茶" else "马卡龙"
                // 单击 → 整页（选项多，浮窗装不下）；长按 → 浮窗快捷调整
                DzxPillRow(
                    "显示设置",
                    "$fsLab · $gfsLab · $themeLab",
                    onClick = { state.subPage = SubPage.DISPLAY }
                )
                if (state.settings.hiddenCodes.isNotEmpty()) {
                    DzxPillRow("已隐藏的课程", "${state.settings.hiddenCodes.size} 门", onClick = { showHiddenSheet = true })
                }
                Spacer(Modifier.height(4.dp))
            }

            // 我的档案（全量 JSON：课表+待办+个人信息+作息，换机一键带走）
            DzxSectionTitle("我的档案")
            DzxCard {
                Spacer(Modifier.height(4.dp))
                val cnt = state.customCourses.size + state.customEvents.size + state.courseNotes.values.sumOf { it.todos.size }
                DzxPillRow(
                    "备份数据与导入",
                    "共 $cnt 项日程待办",
                    onClick = { state.subPage = SubPage.ARCHIVE }
                )
                Spacer(Modifier.height(4.dp))
            }

            // 关于
            DzxSectionTitle("关于")
            DzxCard {
                Spacer(Modifier.height(4.dp))
                DzxPillRow("关于软件", "使用特色与说明", onClick = { state.subPage = SubPage.ABOUT })
                DzxPillRow("关于作者与更新", "v${BuildConfig.VERSION_NAME}", onClick = { showAboutAuthorSheet = true })
                Spacer(Modifier.height(4.dp))
            }
        }
    }

    if (showSyncConfirm) {
        AlertDialog(
            onDismissRequest = { showSyncConfirm = false },
            containerColor = c.card,
            title = { Text("同步教务处数据", fontWeight = FontWeight.Bold) },
            text = { Text("将从学校教务系统拉取最新课表、学籍信息与成绩单，并保存到本机。确认同步吗？") },
            confirmButton = {
                Button(
                    onClick = {
                        showSyncConfirm = false
                        scope.launch {
                            state.syncJwQuick()
                                .onSuccess { msg -> state.showToast(msg) }
                                .onFailure { err ->
                                    val ke = err as? KingoException
                                    if (ke?.kind == "code" || ke?.kind == "auth") {
                                        state.showToast(ke.message ?: "会话已过期，请重新验证")
                                        showJwBindDialog = true
                                    } else {
                                        state.showToast(NetDiag.friendly(err, "同步失败"))
                                    }
                                }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent)
                ) { Text("确认同步") }
            },
            dismissButton = { TextButton(onClick = { showSyncConfirm = false }) { Text("取消") } }
        )
    }

    if (showJwBindDialog) {
        JwBindDialog(state = state, initialUser = state.jwUser, onDismiss = { showJwBindDialog = false })
    }

    if (showProfileSheet) {
        ProfileSheet(state) { showProfileSheet = false }
    }
    if (showHiddenSheet) {
        HiddenCoursesSheet(state) { showHiddenSheet = false }
    }
    if (showAboutAuthorSheet) {
        AboutAuthorSheet(state) { showAboutAuthorSheet = false }
    }
}

@Composable
fun CalendarPage(state: MainState, onBack: () -> Unit) {
    val c = LocalDzxColors.current
    val ctx = LocalContext.current

    // 校历按官网原文的图片链接在线加载（见 CalendarConfig），不再手工选图。
    // 每学期更新 CalendarConfig 里的文章/图片地址即可，界面代码不动。
    var img by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
    var loading by remember { mutableStateOf(true) }
    var failed by remember { mutableStateOf(false) }
    var reloadKey by remember { mutableIntStateOf(0) }

    LaunchedEffect(reloadKey) {
        loading = true
        failed = false
        val bmp = withContext(Dispatchers.IO) {
            CalendarConfig.loadBitmap(ctx, force = reloadKey > 0)
        }
        img = bmp?.asImageBitmap()
        failed = bmp == null
        loading = false
    }

    Column(Modifier.fillMaxSize().background(if (LocalBackdropEnabled.current) Color.Transparent else c.bg)) {
        SubPageHeader("校历", onBack)
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 2.5.dp, color = c.accent)
                        Spacer(Modifier.height(10.dp))
                        Text("正在加载校历…", fontSize = 12.sp, color = c.sub)
                    }
                }

                img != null -> Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        CalendarConfig.TITLE,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = c.text,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Image(
                        bitmap = img!!,
                        contentDescription = "校历图片",
                        // 1314×1776 的原图按屏宽缩放后字偏小，点一下用内置浏览器看
                        // 高清原图（WebView 自带双指缩放）。
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { state.openWeb(CalendarConfig.IMAGE_URL, "校历大图") },
                        contentScale = ContentScale.FillWidth
                    )
                    Text("点图片可查看高清大图", fontSize = 11.sp, color = c.ter)
                    // 附官方原文入口：图片是官网的，读者要核对时能一键回到出处。
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        TextButton(onClick = {
                            state.openWeb(CalendarConfig.OFFICIAL_URL, "校历原文")
                        }) { Text("查看官方原文 ↗", fontSize = 12.sp, color = c.accent) }
                        TextButton(onClick = { reloadKey++ }) {
                            Text("重新加载", fontSize = 12.sp, color = c.sub)
                        }
                    }
                    Text(
                        "来源：郑州升达经贸管理学院官网「校历信息」栏目。图片与日期以学校通知为准。",
                        fontSize = 11.sp, color = c.ter, lineHeight = 16.sp
                    )
                }

                else -> Column(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("📅", fontSize = 40.sp)
                    Spacer(Modifier.height(12.dp))
                    Text("校历图片加载失败", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = c.text)
                    Spacer(Modifier.height(6.dp))
                    Text("可能是网络不通或学校站点临时不可用", fontSize = 12.sp, color = c.sub)
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = { reloadKey++ }) { Text("重试") }
                        Button(onClick = { state.openWeb(CalendarConfig.OFFICIAL_URL, "校历原文") }) {
                            Text("查看官方原文")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AboutAppPage(state: MainState, onBack: () -> Unit) {
    val c = LocalDzxColors.current
    // 功能说明：每条一行，短标题 + 一句话，扫一眼能读完。
    // 图标统一用 Material 线性图标：emoji 在不同机型/深色下渲染不一致，还会显得杂
    // 🔧 ext 版（外校精简版）：没有成绩功能，换成 JSON 导入课表
    val feats: List<Triple<androidx.compose.ui.graphics.vector.ImageVector, String, String>> = listOf(
        Triple(Icons.Outlined.CalendarMonth, "原生课表", "左右翻周、周/日切换，双击空白格新建日程"),
        Triple(Icons.Outlined.NotificationsActive, "上课提醒", "课前系统通知，提前时间可选，可记常驻提醒与作业"),
        if (cc.ccwu.johan.daxiaozhu.data.EXT_EDITION)
            Triple(Icons.Outlined.School, "导入课表", "复制提示词发给 AI 转成 JSON，粘贴导入一直用")
        else
            Triple(Icons.Outlined.Insights, "成绩与绩点", "按学期分类、绩点趋势、成绩高低分色"),
        Triple(Icons.Outlined.School, "学习通", "作业、签到、章节进度一站查看，免登录直达"),
        Triple(Icons.Outlined.Lock, "数据本地", "凭据加密存储，JSON 备份可换机恢复")
    )
    Column(Modifier.fillMaxSize().background(if (LocalBackdropEnabled.current) Color.Transparent else c.bg)) {
        SubPageHeader("关于软件", onBack)
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 应用卡：图标用 APK 的 launcher 前景图（与桌面图标一致）
            DzxCard {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    // 🔴 ic_launcher_fg 是**自适应图标的前景层**：透明背景 + 四周 18dp 安全边距，
                    //    只有中间 66% 有内容。之前把它铺在自绘深蓝底上，那圈边距和描边就露出来了，
                    //    看起来像"巨大的黑边"。这里直接用完整图标（已含背景），圆角裁一下即可。
                    // 🔴 不能用 R.mipmap.ic_launcher：它在 mipmap-anydpi-v26 里是 adaptive-icon XML，
                    //    Compose 的 painterResource 解析不了，Android 8.0+ 上会直接崩溃（beta5 闪退就是这个）。
                    //    复制一份到 ic_logo_full.webp，绕过 anydpi 覆盖。
                    //    完整图标是白底的，放在暖白卡片上会糊成一片，所以补一道极淡的边
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(15.dp))
                            .border(1.dp, c.lineStrong.copy(alpha = 0.55f), RoundedCornerShape(15.dp))
                    ) {
                        Image(
                            painter = androidx.compose.ui.res.painterResource(R.mipmap.ic_logo_full),
                            contentDescription = "达小助图标",
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("达小助", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = c.text)
                        if (cc.ccwu.johan.daxiaozhu.data.EXT_EDITION) {
                            Text("外校精简版 · 校园课表助手", fontSize = 12.sp, color = c.sub)
                        } else {
                            Text("Kotlin 原生重构版 · v${BuildConfig.VERSION_NAME}", fontSize = 12.sp, color = c.sub)
                            Text("郑州升达经贸管理学院 · 校园助手", fontSize = 12.sp, color = c.sub)
                        }
                    }
                }
            }

            DzxSectionTitle("能做什么")
            DzxCard {
                Column(Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    feats.forEach { (ico, t, d) ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(c.accentSoft),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(ico, contentDescription = null, tint = c.accent, modifier = Modifier.size(19.dp))
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(t, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                                Text(d, fontSize = 12.sp, color = c.sub, lineHeight = 17.sp)
                            }
                        }
                    }
                }
            }

            DzxSectionTitle("相关链接")
            DzxCard {
                Column(Modifier.padding(vertical = 4.dp)) {
                    // 🔧 ext 版不展示工作室链接（升达专属组织）
                    listOfNotNull(
                        Triple("GitHub 开源仓库", "github.com/JOSNIPER/shengda-daxiaozhu", "https://github.com/JOSNIPER/shengda-daxiaozhu"),
                        if (cc.ccwu.johan.daxiaozhu.data.EXT_EDITION) null
                        else Triple("升达网络技术工作室", "josniper.github.io/sd-net-studio", "https://josniper.github.io/sd-net-studio/"),
                        Triple("作者主页", "johan.ccwu.cc", "https://johan.ccwu.cc/")
                    ).forEach { (title, sub, url) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { state.openWeb(url, title) }
                                .padding(horizontal = 12.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = c.text)
                                Text(sub, fontSize = 11.sp, color = c.sub)
                            }
                            Text("↗", fontSize = 15.sp, color = c.accent)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AccountsPage(state: MainState, onBack: () -> Unit) {
    val c = LocalDzxColors.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var showJwDialog by remember { mutableStateOf(false) }
    var showCxDialog by remember { mutableStateOf(false) }
    var showSyncConfirm by remember { mutableStateOf(false) }
    var showZeppDialog by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(if (LocalBackdropEnabled.current) Color.Transparent else c.bg)) {
        SubPageHeader("账号数据管理", onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 教务账号卡片
            // 🔧 2.3.0 外校模式 / ext 版隐藏：教务是升达专属，外校同学课表走 JSON 导入
            if (!cc.ccwu.johan.daxiaozhu.data.EXT_EDITION && !state.settings.externalMode) DzxCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("教务系统（升达统一身份认证）", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                        Text(
                            if (state.jwUser.isNotBlank()) "已绑定" else "未绑定",
                            fontSize = 12.sp,
                            color = if (state.jwUser.isNotBlank()) c.accent else c.sub
                        )
                    }
                    if (state.jwUser.isNotBlank()) {
                        val syncStr = if (state.jwSyncedAt > 0L) {
                            SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(state.jwSyncedAt))
                        } else "尚未同步"
                        Text("学号：${state.jwUser} · 最近同步：$syncStr", fontSize = 12.sp, color = c.sub)
                    } else {
                        Text("绑定后可自动同步课表、学籍信息与成绩单，凭据仅加密/本地保存在本机。", fontSize = 12.sp, color = c.sub)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { showJwDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (state.jwUser.isNotBlank()) "重新登录 / 同步" else "绑定教务账号")
                        }
                        if (state.jwUser.isNotBlank()) {
                            OutlinedButton(onClick = { state.unbindJw() }) {
                                Text("解绑")
                            }
                        }
                    }
                }
            }

            // 学习通账号卡片
            DzxCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("学习通（Chaoxing）", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                        Text(
                            if (state.cxPhone.isNotBlank()) "已绑定" else "未绑定",
                            fontSize = 12.sp,
                            color = if (state.cxPhone.isNotBlank()) c.accent else c.sub
                        )
                    }
                    if (state.cxPhone.isNotBlank()) {
                        val cnt = state.cxData?.courses?.size ?: 0
                        Text("账号：${state.cxPhone} · 已扫描 $cnt 门课程", fontSize = 12.sp, color = c.sub)
                    } else {
                        Text("绑定后可在「学习 -> 学习通」查看未交作业、签到活动，并一键直达网页。", fontSize = 12.sp, color = c.sub)
                    }
                    if (state.cxScanning && state.cxProgressText.isNotBlank()) {
                        Text(state.cxProgressText, fontSize = 12.sp, color = c.accent)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { showCxDialog = true },
                            enabled = !state.cxScanning,
                            colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (state.cxPhone.isNotBlank()) "切换 / 重新登录" else "绑定学习通")
                        }
                        if (state.cxPhone.isNotBlank()) {
                            OutlinedButton(
                                onClick = { state.unbindCx() },
                                enabled = !state.cxScanning
                            ) {
                                Text("断开")
                            }
                        }
                    }
                }
            }

            // Zepp Life（刷步数）账号卡片
            // 🔧 2.3.0 外校模式 / ext 版不提供刷步数，整卡隐藏
            if (!cc.ccwu.johan.daxiaozhu.data.EXT_EDITION && !state.settings.externalMode) DzxCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Zepp Life（步数）", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                        Text(
                            if (state.settings.zeppUser.isNotBlank()) "已绑定" else "未绑定",
                            fontSize = 12.sp,
                            color = if (state.settings.zeppUser.isNotBlank()) c.accent else c.sub
                        )
                    }
                    if (state.settings.zeppUser.isNotBlank()) {
                        val masked = run {
                            val u = state.settings.zeppUser
                            if (u.length > 8) u.take(3) + "****" + u.takeLast(4)
                            else u.take(1) + "***" + u.takeLast(1)
                        }
                        Text(
                            "账号：$masked · 快捷 ${state.settings.quickSteps} 步" +
                                if (state.settings.stepAutoDaily) " · 自动 ${state.settings.dailySteps} 步（${state.settings.stepDailyStart}~${state.settings.stepDailyEnd}）" else "",
                            fontSize = 12.sp, color = c.sub
                        )
                    } else {
                        Text(
                            "绑定 Zepp Life（原小米运动）账号后，可在「出门散个步」一键同步步数。" +
                                "密码经 AndroidKeyStore 加密后仅保存在本机。需要绑过手环或虚拟设备的账号。",
                            fontSize = 12.sp, color = c.sub, lineHeight = 18.sp
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { showZeppDialog = true },
                            colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(if (state.settings.zeppUser.isNotBlank()) "修改账号" else "绑定 Zepp Life")
                        }
                        if (state.settings.zeppUser.isNotBlank()) {
                            OutlinedButton(onClick = {
                                state.updateSettings {
                                    it.copy(zeppUser = "", zeppPassEnc = "", stepAutoDaily = false)
                                }
                                StepAlarmReceiver.scheduleNext(ctx)
                                state.showToast("已解绑 Zepp Life 账号")
                            }) {
                                Text("解绑")
                            }
                        }
                    }
                }
            }

            // 数据同步（从「我的」主卡挪到这里）
            // 🔧 ext 版 / 外校模式隐藏：没有教务可同步
            if (!cc.ccwu.johan.daxiaozhu.data.EXT_EDITION && !state.settings.externalMode) DzxCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("同步教务处数据", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                    val syncTimeLab = if (state.jwSyncedAt > 0L) {
                        SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(state.jwSyncedAt))
                    } else "尚未同步"
                    Text(
                        if (state.jwSyncing) "正在同步…" else "最近同步：$syncTimeLab",
                        fontSize = 12.sp,
                        color = if (state.jwSyncing) c.accent else c.sub
                    )
                    Text("拉取最新课表、学籍与成绩，只读不写。", fontSize = 12.sp, color = c.sub)
                    DzxButton(
                        text = if (state.jwSyncing) "同步中…" else "立即同步",
                        enabled = !state.jwSyncing,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            if (state.jwUser.isBlank()) showJwDialog = true else showSyncConfirm = true
                        }
                    )
                }
            }

            DzxCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("纯本地隐私说明", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                    Text("v2.2 所有网络请求均由本机直接连接学校教务系统与学习通，不经过任何第三方中转或云端服务器。", fontSize = 12.sp, color = c.sub, lineHeight = 18.sp)
                }
            }
        }
    }

    if (showJwDialog) {
        JwBindDialog(state = state, initialUser = state.jwUser, onDismiss = { showJwDialog = false })
    }
    if (showZeppDialog) {
        ZeppBindDialog(state) { showZeppDialog = false }
    }
    if (showCxDialog) {
        CxBindDialog(state = state, onDismiss = { showCxDialog = false })
    }
    if (showSyncConfirm) {
        AlertDialog(
            onDismissRequest = { showSyncConfirm = false },
            containerColor = c.card,
            title = { Text("同步教务处数据", fontWeight = FontWeight.Bold) },
            text = { Text("将从学校教务系统拉取最新课表、学籍信息与成绩单，并保存到本机。确认同步吗？") },
            confirmButton = {
                Button(
                    onClick = {
                        showSyncConfirm = false
                        scope.launch {
                            state.syncJwQuick()
                                .onSuccess { msg -> state.showToast(msg) }
                                .onFailure { err ->
                                    val ke = err as? KingoException
                                    if (ke?.kind == "code" || ke?.kind == "auth") {
                                        state.showToast(ke.message ?: "会话已过期，请重新验证")
                                        showJwDialog = true
                                    } else {
                                        state.showToast(NetDiag.friendly(err, "同步失败"))
                                    }
                                }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent)
                ) { Text("确认同步") }
            },
            dismissButton = { TextButton(onClick = { showSyncConfirm = false }) { Text("取消") } }
        )
    }
}

@Composable
fun JwBindDialog(state: MainState, initialUser: String, onDismiss: () -> Unit) {
    val c = LocalDzxColors.current
    val scope = rememberCoroutineScope()
    val saved = remember { state.store.loadJwCred() }
    var user by remember { mutableStateOf(initialUser.ifBlank { saved.first }) }
    var pass by remember { mutableStateOf(saved.second) }
    var code by remember { mutableStateOf("") }
    var captcha by remember { mutableStateOf<KingoClient.CaptchaData?>(null) }
    var loadingCap by remember { mutableStateOf(false) }
    var errText by remember { mutableStateOf<String?>(null) }

    fun loadCaptcha() {
        loadingCap = true
        errText = null
        scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { KingoClient.fetchCaptcha() }
            }.onSuccess {
                captcha = it
                loadingCap = false
            }.onFailure { e ->
                loadingCap = false
                errText = NetDiag.friendly(e, "验证码加载失败")
            }
        }
    }

    LaunchedEffect(Unit) { loadCaptcha() }

    AlertDialog(
        onDismissRequest = { if (!state.jwSyncing) onDismiss() },
        containerColor = c.card,
        title = { Text("绑定 / 同步教务系统", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DzxBindField("学号", user, { user = it }, Modifier.fillMaxWidth(), placeholder = "输入教务系统学号")
                DzxBindField("统一身份认证密码", pass, { pass = it }, Modifier.fillMaxWidth(), password = true, placeholder = "输入统一身份认证密码")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DzxBindField("验证码", code, { code = it }, Modifier.weight(1f), placeholder = "右侧验证码")
                    val capBmp = remember(captcha?.imgBase64) {
                        captcha?.imgBase64?.let { raw ->
                            runCatching {
                                val b64 = raw.substringAfter(",", raw)
                                val bytes = Base64.decode(b64, Base64.DEFAULT)
                                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
                            }.getOrNull()
                        }
                    }
                    Box(
                        modifier = Modifier
                            .width(104.dp)
                            .height(48.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(c.fill)
                            .clickable(enabled = !loadingCap) { loadCaptcha() },
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            loadingCap -> CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            capBmp != null -> Image(
                                bitmap = capBmp,
                                contentDescription = "点击刷新验证码",
                                contentScale = ContentScale.FillBounds,
                                modifier = Modifier.fillMaxSize()
                            )
                            else -> Text("点击刷新", fontSize = 11.sp, color = c.sub)
                        }
                    }
                }
                errText?.let {
                    Text(it, fontSize = 12.sp, color = Color(0xFFB3261E))
                }
                if (state.jwSyncing) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text("正在登录并拉取课表与成绩…", fontSize = 12.sp, color = c.sub)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !state.jwSyncing && user.isNotBlank() && pass.isNotBlank() && code.isNotBlank(),
                onClick = {
                    errText = null
                    scope.launch {
                        state.bindAndSyncJw(user, pass, code, captcha?.uid.orEmpty())
                            .onSuccess { msg ->
                                state.showToast(msg)
                                onDismiss()
                            }
                            .onFailure { err ->
                                errText = NetDiag.friendly(err, "登录失败")
                                if ((err as? KingoException)?.kind == "code") {
                                    code = ""
                                    loadCaptcha()
                                }
                            }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent)
            ) { Text("登录并同步") }
        },
        dismissButton = {
            TextButton(enabled = !state.jwSyncing, onClick = onDismiss) { Text("取消") }
        }
    )
}

@Composable
private fun CxBindDialog(state: MainState, onDismiss: () -> Unit) {
    val c = LocalDzxColors.current
    val scope = rememberCoroutineScope()
    val saved = remember { state.store.loadCxCred() }
    var phone by remember { mutableStateOf(state.cxPhone.ifBlank { saved.first }) }
    var pass by remember { mutableStateOf(saved.second) }
    var loggingIn by remember { mutableStateOf(false) }
    var errText by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!loggingIn) onDismiss() },
        containerColor = c.card,
        title = { Text("绑定学习通", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DzxBindField("手机号", phone, { phone = it }, Modifier.fillMaxWidth(), placeholder = "输入学习通绑定手机号")
                DzxBindField("密码", pass, { pass = it }, Modifier.fillMaxWidth(), password = true, placeholder = "输入学习通密码")
                errText?.let {
                    Text(it, fontSize = 12.sp, color = Color(0xFFB3261E))
                }
                if (loggingIn) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Text("正在验证学习通账号…", fontSize = 12.sp, color = c.sub)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !loggingIn && phone.isNotBlank() && pass.isNotBlank(),
                onClick = {
                    errText = null
                    loggingIn = true
                    scope.launch {
                        state.loginCx(phone, pass)
                            .onSuccess {
                                loggingIn = false
                                state.showToast("学习通已登录，正在学习页加载课程")
                                onDismiss()
                                state.subPage = SubPage.NONE
                                state.currentTab = cc.ccwu.johan.daxiaozhu.MainTab.STUDY
                                state.studyTab = 2
                                state.startCxRescanInBackground()
                            }
                            .onFailure { err ->
                                loggingIn = false
                                errText = NetDiag.friendly(err, "登录失败")
                            }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent)
            ) { Text("登录并导入") }
        },
        dismissButton = {
            TextButton(enabled = !loggingIn, onClick = onDismiss) { Text("取消") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProfileSheet(state: MainState, onDismiss: () -> Unit) {
    val c = LocalDzxColors.current
    val p = state.profile
    // 🔧 个人信息全部可编辑（用户要求）：改完保存，档案 JSON 同步更新
    var name by remember { mutableStateOf(p.name) }
    var sid by remember { mutableStateOf(p.studentId) }
    var college by remember { mutableStateOf(p.college) }
    var major by remember { mutableStateOf(p.major) }
    var cls by remember { mutableStateOf(p.className) }
    DzxSheet(onDismiss = onDismiss, extra = 16.dp) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("个人信息", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            DzxBindField("姓名", name, { name = it }, Modifier.fillMaxWidth(), placeholder = "你的名字")
            DzxBindField("学号", sid, { sid = it }, Modifier.fillMaxWidth(), placeholder = "学号 / 工号，可留空")
            DzxBindField("学校 / 学院", college, { college = it }, Modifier.fillMaxWidth(), placeholder = "如：某某大学")
            DzxBindField("专业", major, { major = it }, Modifier.fillMaxWidth(), placeholder = "专业名称")
            DzxBindField("班级", cls, { cls = it }, Modifier.fillMaxWidth(), placeholder = "如：软工2301")
            Text(
                "这些信息会写进「备份数据与导入」，头像取姓名首字。本校版原本由教务同步，现在也可以手动改。",
                fontSize = 11.sp, color = c.ter, lineHeight = 16.sp
            )
            DzxButton(
                text = "保存",
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    state.saveProfileInfo(
                        StudentProfile(
                            name = name.trim().ifBlank { "体验同学" },
                            studentId = sid.trim(),
                            major = major.trim(),
                            className = cls.trim(),
                            college = college.trim(),
                            enrolledYear = p.enrolledYear
                        )
                    )
                    onDismiss()
                }
            )
        }
    }
}

/**
 * 「学期设置」整页：学期信息 + 上课时间（两套作息对比）。
 * 从「我的」和「跳到第几周」面板都能进来。
 *
 * 布局约定（全局统一）：
 *   一级标题用 DzxSectionTitle，卡片内不再重复标题；
 *   每个设置项 = 小标签 + 控件，标签 11sp 灰色，和输入框标签一致。
 */
@Composable
@androidx.compose.material3.ExperimentalMaterial3Api
fun SettingsPage(state: MainState, onBack: () -> Unit) {
    val c = LocalDzxColors.current
    var sem by remember { mutableStateOf(state.settings.semester) }
    var start by remember { mutableStateOf(state.settings.startDate) }
    var weeks by remember { mutableStateOf(state.settings.totalWeeks.toString()) }

    // 当前实际生效的是哪套作息：auto 时按当月是否 5–9 月判定（与 timesFor 一致）
    val effectiveSummer = when (state.settings.schedMode) {
        "summer" -> true
        "standard" -> false
        else -> (Calendar.getInstance().get(Calendar.MONTH) + 1) in 5..9
    }
    val stdTimes = ScheduleUtils.STANDARD_TIMES
    val sumTimes = ScheduleUtils.SUMMER_TIMES

    Column(Modifier.fillMaxSize().background(if (LocalBackdropEnabled.current) Color.Transparent else c.bg)) {
        SubPageHeader("学期设置", onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            // ── 学期信息 ──────────────────────────────
            var showDatePicker by remember { mutableStateOf(false) }
            var showWeekPicker by remember { mutableStateOf(false) }

            DzxSectionTitle("学期信息")
            DzxCard {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    DzxBindField("学期名称", sem, { sem = it }, Modifier.fillMaxWidth(), placeholder = "如：2026-2027 学年 第一学期")
                    // 日期与周数都改成选择器：手输容易格式错，也没法保证是周一
                    DzxSelectField(
                        "开学第一周周一",
                        start,
                        onClick = { showDatePicker = true },
                        modifier = Modifier.fillMaxWidth()
                    )
                    DzxSelectField(
                        "学期总周数",
                        if (weeks.toIntOrNull() != null) "$weeks 周" else "",
                        onClick = { showWeekPicker = true },
                        modifier = Modifier.fillMaxWidth()
                    )

                    // 保存按钮放在卡片底部、与输入框左对齐，形成「填写 → 提交」的纵向流
                    DzxButton(
                        text = "保存",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            val w = (weeks.toIntOrNull() ?: 16).coerceIn(1, 60)
                            state.updateSettings {
                                it.copy(
                                    semester = sem.trim().ifBlank { it.semester },
                                    startDate = start.trim().ifBlank { it.startDate },
                                    totalWeeks = w
                                )
                            }
                            state.selectedWeek = state.currentRealWeek()
                            state.showToast("已保存学期设置")
                        }
                    )
                }
            }

            // ── 日期选择（Material3 DatePicker，返回 UTC 毫秒，要按 UTC 还原）──
            if (showDatePicker) {
                val initialMs = remember(start) {
                    runCatching { ScheduleUtils.parseYmd(start).timeInMillis }
                        .getOrDefault(System.currentTimeMillis())
                }
                val dpState = rememberDatePickerState(initialSelectedDateMillis = initialMs)
                DatePickerDialog(
                    onDismissRequest = { showDatePicker = false },
                    confirmButton = {
                        TextButton(onClick = {
                            dpState.selectedDateMillis?.let { ms ->
                                val cal = java.util.Calendar.getInstance(
                                    java.util.TimeZone.getTimeZone("UTC")
                                ).apply { timeInMillis = ms }
                                start = String.format(
                                    java.util.Locale.US, "%04d-%02d-%02d",
                                    cal.get(Calendar.YEAR),
                                    cal.get(Calendar.MONTH) + 1,
                                    cal.get(Calendar.DAY_OF_MONTH)
                                )
                            }
                            showDatePicker = false
                        }) { Text("确定") }
                    },
                    dismissButton = {
                        TextButton(onClick = { showDatePicker = false }) { Text("取消") }
                    }
                ) { DatePicker(state = dpState) }
            }

            // ── 周数选择 ──
            if (showWeekPicker) {
                AlertDialog(
                    onDismissRequest = { showWeekPicker = false },
                    containerColor = c.card,
                    title = { Text("学期总周数", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = c.text) },
                    text = {
                        androidx.compose.foundation.lazy.LazyColumn(
                            modifier = Modifier.heightIn(max = 320.dp)
                        ) {
                            items((10..30).toList()) { w ->
                                val on = w.toString() == weeks.trim()
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(if (on) c.accentSoft else Color.Transparent)
                                        .clickable {
                                            weeks = w.toString()
                                            showWeekPicker = false
                                        }
                                        .padding(horizontal = 14.dp, vertical = 11.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "$w 周",
                                        fontSize = 14.sp,
                                        color = if (on) c.accent else c.text,
                                        fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (on) {
                                        Icon(
                                            Icons.Default.Check, contentDescription = null,
                                            tint = c.accent, modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = {},
                    dismissButton = {
                        TextButton(onClick = { showWeekPicker = false }) { Text("取消") }
                    }
                )
            }

            // ── 上课时间 ──────────────────────────────
            DzxSectionTitle("上课时间")
            DzxCard {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    // 🔧 ext 版（外校精简版）：只有一个作息，可自定义编辑每节起止时间
                    if (cc.ccwu.johan.daxiaozhu.data.EXT_EDITION) {
                        ExtScheduleEditor(state)
                    } else if (state.settings.externalMode && state.settings.customTimes.isNotEmpty()) {
                        Text(
                            "外校模式：使用导入课表时识别到的作息时间",
                            fontSize = 12.sp, color = c.sub, lineHeight = 17.sp
                        )
                        for (i in state.settings.customTimes.indices) {
                            val t = state.settings.customTimes[i].split("~")
                            Row(
                                Modifier.fillMaxWidth().padding(vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("第${i + 1}节", fontSize = 11.sp, color = c.ter, modifier = Modifier.width(44.dp))
                                Text(
                                    "${t.getOrNull(0) ?: "—"}–${t.getOrNull(1) ?: "—"}",
                                    fontSize = 12.sp, color = c.text, fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    } else {
                    Text(
                        "5月1日–9月30日自动用夏令作息，其余用标准作息；也可手动锁定一套。",
                        fontSize = 12.sp, color = c.sub, lineHeight = 17.sp
                    )

                    // 作息选择用整宽分段条（和「课程/成绩/学习通」同款），比三个小胶囊整齐
                    val modes = listOf("auto" to "按日期自动", "standard" to "标准作息", "summer" to "夏令作息")
                    MajorSegmentedBar(
                        items = modes.map { it.second },
                        selectedIndex = modes.indexOfFirst { it.first == state.settings.schedMode }.coerceAtLeast(0),
                        onSelect = { idx ->
                            state.updateSettings { it.copy(schedMode = modes[idx].first) }
                        },
                        glass = SegmentedGlass.GLASS,
                        // 整页能透出背景图，这里才是玻璃材质的真正展示位
                        backdrop = LocalBackdropEnabled.current
                    )

                    HorizontalDivider(color = c.line, thickness = 0.5.dp)

                    // 两套作息并列对比：一眼看出夏令下午比标准晚多少。
                    // 当前生效的那一列高亮，避免用户不知道现在到底用哪套。
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("节次", fontSize = 11.sp, color = c.ter, modifier = Modifier.width(44.dp))
                        Column(
                            Modifier.weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (!effectiveSummer) c.accentSoft else Color.Transparent)
                                .padding(vertical = 5.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                "标准作息" + if (!effectiveSummer) " · 生效中" else "",
                                fontSize = 11.sp,
                                fontWeight = if (!effectiveSummer) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (!effectiveSummer) c.accent else c.sub
                            )
                        }
                        Column(
                            Modifier.weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (effectiveSummer) c.accentSoft else Color.Transparent)
                                .padding(vertical = 5.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                "夏令作息" + if (effectiveSummer) " · 生效中" else "",
                                fontSize = 11.sp,
                                fontWeight = if (effectiveSummer) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (effectiveSummer) c.accent else c.sub
                            )
                        }
                    }

                    val rows = maxOf(stdTimes.size, sumTimes.size)
                    for (i in 0 until rows) {
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("第${i + 1}节", fontSize = 11.sp, color = c.ter, modifier = Modifier.width(44.dp))
                            Text(
                                stdTimes.getOrNull(i)?.let { "${it.first}–${it.second}" } ?: "—",
                                fontSize = 12.sp,
                                color = if (!effectiveSummer) c.text else c.sub,
                                fontWeight = if (!effectiveSummer) FontWeight.Medium else FontWeight.Normal,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                sumTimes.getOrNull(i)?.let { "${it.first}–${it.second}" } ?: "—",
                                fontSize = 12.sp,
                                color = if (effectiveSummer) c.text else c.sub,
                                fontWeight = if (effectiveSummer) FontWeight.Medium else FontWeight.Normal,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    } // else（非外校模式）
                }
            }
        }
    }
}

/**
 * 🔧 ext 版（外校精简版）作息编辑器：
 * 只有一套作息（不分标准/夏令），每节起止时间可改，节次可加（上限 14）可删（下限 8）。
 * 保存时同步 unitCount = 节次数，课表格行数跟着走。
 */
@Composable
private fun ExtScheduleEditor(state: MainState) {
    val c = LocalDzxColors.current
    // 本地编辑态：List<Pair<start, end>>，初值 = 已导入/默认的 customTimes
    var rows by remember(state.settings.customTimes) {
        mutableStateOf(
            state.settings.customTimes.map { st ->
                val p = st.split("~")
                (p.getOrNull(0)?.trim() ?: "08:00") to (p.getOrNull(1)?.trim() ?: "08:45")
            }.ifEmpty { TimetableJson.defaultCustomTimes(state.settings.unitCount).map { st ->
                val p = st.split("~")
                (p.getOrNull(0) ?: "08:00") to (p.getOrNull(1) ?: "08:45")
            } }
        )
    }
    var err by remember { mutableStateOf<String?>(null) }

    val hmOk = { s: String -> Regex("^\\d{1,2}:\\d{2}$").matches(s.trim()) }

    Text(
        "外校版只有一套作息：直接改每节的上下课时间，或增减节次数，保存后全 App 生效。" +
            "导入课表 JSON 时如果带了作息，会自动覆盖这里的内容。",
        fontSize = 12.sp, color = c.sub, lineHeight = 17.sp
    )

    rows.forEachIndexed { i, (st, en) ->
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text("第${i + 1}节", fontSize = 11.sp, color = c.ter, modifier = Modifier.width(44.dp))
            OutlinedTextField(
                value = st,
                onValueChange = { v -> rows = rows.toMutableList().also { it[i] = v.trim() to it[i].second } },
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp, color = c.text),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            Text("–", fontSize = 12.sp, color = c.ter)
            OutlinedTextField(
                value = en,
                onValueChange = { v -> rows = rows.toMutableList().also { it[i] = it[i].first to v.trim() } },
                textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp, color = c.text),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedButton(
            onClick = {
                if (rows.size >= 14) { err = "一天最多排 14 节"; return@OutlinedButton }
                val last = rows.last()
                val end = ScheduleUtils.toMin(last.second) ?: (8 * 60 + 45)
                val ns = "%02d:%02d".format((end + 10) / 60, (end + 10) % 60)
                val ne = "%02d:%02d".format((end + 55) / 60, (end + 55) % 60)
                rows = rows + (ns to ne)
            },
            enabled = rows.size < 14
        ) { Text("＋ 加一节") }
        OutlinedButton(
            onClick = { rows = rows.dropLast(1); err = null },
            enabled = rows.size > 8
        ) { Text("－ 删一节") }
    }

    err?.let { Text(it, fontSize = 12.sp, color = c.danger) }

    DzxButton(
        text = "保存作息",
        modifier = Modifier.fillMaxWidth(),
        onClick = {
            val bad = rows.indexOfFirst { !hmOk(it.first) || !hmOk(it.second) }
            if (bad >= 0) {
                err = "第 ${bad + 1} 节的时间格式不对，要写成 HH:mm（如 08:10）"
                return@DzxButton
            }
            val order = rows.indexOfFirst { ScheduleUtils.toMin(it.first) == null || ScheduleUtils.toMin(it.second) == null || ScheduleUtils.toMin(it.first)!! >= ScheduleUtils.toMin(it.second)!! }
            if (order >= 0) {
                err = "第 ${order + 1} 节的结束时间要晚于开始时间"
                return@DzxButton
            }
            err = null
            state.updateSettings { s ->
                s.copy(
                    // 统一规格化成 "HH:mm~HH:mm"（用户可能输入 8:10 这类短格式）
                    customTimes = rows.map { r ->
                        val sm = ScheduleUtils.toMin(r.first) ?: 8 * 60
                        val em = ScheduleUtils.toMin(r.second) ?: sm + 45
                        "%02d:%02d~%02d:%02d".format(sm / 60, sm % 60, em / 60, em % 60)
                    },
                    unitCount = rows.size.coerceIn(8, 14)
                )
            }
            state.showToast("作息已保存")
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HiddenCoursesSheet(state: MainState, onDismiss: () -> Unit) {
    val c = LocalDzxColors.current
    DzxSheet(onDismiss = onDismiss, extra = 20.dp) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("已隐藏的课程", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            state.settings.hiddenCodes.forEach { code ->
                val course = state.courses.firstOrNull { it.code == code }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(course?.name ?: code, fontSize = 15.sp, color = c.text)
                    OutlinedButton(onClick = { state.setHidden(code, false) }) { Text("恢复") }
                }
            }
        }
    }
}

/**
 * 「我的档案」独立整页（从「我的」页入口进入）：
 * 整个软件的信息都在一份 JSON 里（个人信息/课表/每课待办/自定义日程/作息/颜色）。
 * 导出 = 实时推导；导入 = 粘贴解析，两档：仅导入课表 / 全量恢复。
 */
@Composable
fun ArchivePage(state: MainState, onBack: () -> Unit) {
    val c = LocalDzxColors.current
    val clip = LocalClipboardManager.current
    val exportJson = remember { state.exportProfileJson() }
    // 🔧 用户要求：JSON 默认展开，展示框高度固定 220dp
    var showJson by remember { mutableStateOf(true) }
    var paste by remember { mutableStateOf("") }
    var parsed by remember { mutableStateOf<cc.ccwu.johan.daxiaozhu.data.ProfileJson.Parsed?>(null) }
    var errMsg by remember { mutableStateOf<String?>(null) }
    var confirmFull by remember { mutableStateOf(false) }

    fun doParse() {
        errMsg = null
        parsed = null
        try {
            parsed = cc.ccwu.johan.daxiaozhu.data.ProfileJson.parse(paste)
        } catch (e: IllegalArgumentException) {
            errMsg = e.message
        } catch (e: Throwable) {
            errMsg = "解析失败：${e.message ?: "未知错误"}"
        }
    }

    Column(Modifier.fillMaxSize().background(if (LocalBackdropEnabled.current) Color.Transparent else c.bg)) {
        SubPageHeader("备份数据与导入", onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(9.dp)).background(c.fill).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text("📦 一份备份装下整个软件：个人信息、课表、每门课的待办与提醒", fontSize = 12.sp, color = c.sub, lineHeight = 17.sp)
                Text("🗓 还有自定义日程、作息时间和课程颜色", fontSize = 12.sp, color = c.sub, lineHeight = 17.sp)
                Text("📱 换手机：点「复制备份数据」带走，新设备粘贴即可完整恢复", fontSize = 12.sp, color = c.sub, lineHeight = 17.sp)
                Text("✏️ 改名字、加待办、改作息后，复制出来的一定是最新的", fontSize = 12.sp, color = c.sub, lineHeight = 17.sp)
                Text("🔒 备份数据里永远不含任何账号密码", fontSize = 12.sp, color = c.sub, lineHeight = 17.sp)
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = {
                        clip.setText(AnnotatedString(state.exportProfileJson()))
                        state.showToast("备份数据已复制，离开前记得保存到自己的备忘录/聊天里")
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("复制备份数据") }
                OutlinedButton(
                    onClick = { showJson = !showJson },
                    modifier = Modifier.weight(1f)
                ) { Text(if (showJson) "收起 JSON" else "查看 JSON") }
            }

            // 收起时留约 3 行预览，不整个藏起来；展开高度也压到 160dp，把空间让给上面的说明
            Text(
                exportJson,
                fontSize = 10.sp,
                color = c.sub,
                lineHeight = 14.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (showJson) 160.dp else 48.dp)
                    .clip(RoundedCornerShape(9.dp))
                    .background(c.fill)
                    .verticalScroll(rememberScrollState())
                    .padding(10.dp)
            )

            HorizontalDivider(color = c.line, thickness = 0.5.dp)

            Text("导入备份数据", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.text)
            DzxBindField("粘贴备份 / AI 生成的课表 JSON", paste, { paste = it }, Modifier.fillMaxWidth(), multiLine = true, placeholder = "在此粘贴完整备份数据")
            OutlinedButton(onClick = { doParse() }, modifier = Modifier.fillMaxWidth(), enabled = paste.isNotBlank()) {
                Text("解析并导入")
            }

            errMsg?.let { msg ->
                Text(msg, fontSize = 12.sp, color = c.danger, lineHeight = 16.sp)
            }

            parsed?.let { r ->
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.fill).padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (r.profile != null) {
                        Text(
                            "个人信息：${r.profile.name.ifBlank { "(未填)" }} ${r.profile.className.ifBlank { "" }}",
                            fontSize = 12.sp, color = c.text
                        )
                    }
                    if (r.semesterName != null || r.startDate != null) {
                        Text(
                            "学期：${r.semesterName ?: "—"} · 开学 ${r.startDate ?: "未填"} · ${r.totalWeeks ?: "?"} 周",
                            fontSize = 12.sp, color = c.text
                        )
                    }
                    r.courses?.let { cs ->
                        Text("课表：${cs.size} 条排课", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                        cs.take(5).forEach { co ->
                            val s = co.slots.minByOrNull { it.period * 10 + it.day }
                            Text(
                                "${co.name} · 周${ScheduleUtils.DAY_CN[s?.day ?: 0]} 第${(s?.period ?: 0) + 1}节 · ${ScheduleUtils.weeksText(co.weeks)}",
                                fontSize = 11.sp, color = c.sub, maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (cs.size > 5) Text("…等共 ${cs.size} 条", fontSize = 11.sp, color = c.ter)
                    }
                    r.courseNotes?.let { nt ->
                        val todoCnt = nt.values.sumOf { it.todos.size }
                        if (todoCnt > 0) Text("待办：$todoCnt 条（挂在对应课程上）", fontSize = 12.sp, color = c.text)
                    }
                    if (r.customCourses != null || r.customEvents != null) {
                        Text(
                            "自定义日程：${r.customCourses?.size ?: 0} 门课 / ${r.customEvents?.size ?: 0} 个事件",
                            fontSize = 12.sp, color = c.text
                        )
                    }
                    r.customTimes?.let { ct ->
                        Text("作息：${ct.size} 节 · 第1节 ${ct.first().replace("~", "–")}", fontSize = 12.sp, color = c.text)
                    }
                    r.warnings.forEach { w ->
                        Text("⚠ $w", fontSize = 11.sp, color = c.sub, lineHeight = 15.sp)
                    }
                }

                // 两档导入：AI 生成的课表 → 仅导入课表（待办/自定义日程保留）；
                // 自己复制出来的完整档案 → 全量恢复（整体覆盖）
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            state.applyProfileImport(r, full = false)
                            onBack()
                        },
                        enabled = r.hasTimetable,
                        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                        modifier = Modifier.weight(1f)
                    ) { Text("仅导入课表") }
                    OutlinedButton(
                        onClick = { confirmFull = true },
                        enabled = r.isFullDocument || r.hasFullCustom,
                        modifier = Modifier.weight(1f)
                    ) { Text("全量恢复") }
                }
                Text(
                    "「仅导入课表」只覆盖课表/学期/作息，你已有的待办和自定义日程不动；「全量恢复」用备份数据整体覆盖本机数据（换机用）。",
                    fontSize = 11.sp, color = c.ter, lineHeight = 15.sp
                )

                if (confirmFull) {
                    AlertDialog(
                        onDismissRequest = { confirmFull = false },
                        containerColor = c.card,
                        title = { Text("确认全量恢复", fontWeight = FontWeight.Bold) },
                        text = {
                            Text(
                                "将整体覆盖本机的：课表 ${r.courses?.size ?: 0} 条、待办 ${r.courseNotes?.values?.sumOf { it.todos.size } ?: 0} 条、" +
                                    "自定义日程 ${(r.customCourses?.size ?: 0) + (r.customEvents?.size ?: 0)} 项。当前本机的对应数据会被替换，确定继续吗？",
                                fontSize = 13.sp
                            )
                        },
                        confirmButton = {
                            Button(onClick = {
                                confirmFull = false
                                state.applyProfileImport(r, full = true)
                                onBack()
                            }) { Text("确认覆盖") }
                        },
                        dismissButton = {
                            TextButton(onClick = { confirmFull = false }) { Text("取消") }
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AboutAuthorSheet(state: MainState, onDismiss: () -> Unit) {
    val c = LocalDzxColors.current
    DzxSheet(onDismiss = onDismiss, extra = 20.dp) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("关于作者与更新", fontSize = 18.sp, fontWeight = FontWeight.Bold)

            // 作者卡
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.fill).padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier.size(46.dp).clip(CircleShape).background(c.accent),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = androidx.compose.ui.res.painterResource(R.drawable.author_avatar),
                        contentDescription = "作者头像",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(46.dp).clip(CircleShape)
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("JOSNIPER", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = c.text)
                    Text("郑州升达经贸管理学院 · 升达网络技术工作室", fontSize = 12.sp, color = c.sub)
                }
            }

            // 版本：直接读 BuildConfig，避免每次发版忘记改这里的硬编码。
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("版本", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.sub)
                Text(
                    "达小助 v${BuildConfig.VERSION_NAME}（code ${BuildConfig.VERSION_CODE}）· Kotlin + Jetpack Compose 原生重构版",
                    fontSize = 13.sp,
                    color = c.text
                )
            }

            // 链接（GitHub 仓库 / 工作室 / 作者主页）
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("链接", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.sub)
                listOf(
                    Triple("GitHub 开源仓库", "github.com/JOSNIPER/shengda-daxiaozhu", "https://github.com/JOSNIPER/shengda-daxiaozhu"),
                    Triple("升达网络技术工作室", "josniper.github.io/sd-net-studio", "https://josniper.github.io/sd-net-studio/"),
                    Triple("作者主页", "johan.ccwu.cc", "https://johan.ccwu.cc/")
                ).forEach { (title, sub, url) ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.fill)
                            .clickable { state.openWeb(url, title) }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                            Text(title, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = c.text)
                            Text(sub, fontSize = 11.sp, color = c.sub)
                        }
                        Text("↗", fontSize = 14.sp, color = c.accent)
                    }
                }
            }

            // 更新说明
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("本次更新", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.sub)
                listOf(
                    "修复「跟随系统字体大小」实际未生效的问题，现在开启后是真跟随系统字号",
                    "系统字体放大后，显示设置里的开关行标题不再被挤成两行",
                    "课前通知改为独立设置页，提前时间和通知 / 精确闹钟权限集中管理",
                    "学习通课程进度改为读取新版章节页，进度数字显示在课程列表「进入」左侧",
                    "登录学习通后自动刷新一次课程进度，备份页也改名并调整了说明排版"
                ).forEach { Text("· $it", fontSize = 12.sp, color = c.text, lineHeight = 18.sp) }
            }

            // 免责声明
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.fill).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("说明", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.sub)
                Text("本应用是纯只读的校园工具，直接读取教务与学习通公开页面，绝不代替你提交任何教务、考试或签到操作。数据仅保存在本机，换机或升级前可在「我的 → 备份数据与导入」导出 JSON 恢复。", fontSize = 12.sp, color = c.text, lineHeight = 18.sp)
            }
        }
    }
}

/** 全局统一紧凑输入框：标签在上方小字，输入区扁平框。
 *  替代 Material 默认 OutlinedTextField + 浮动 label（又大又占地方、样式不统一）。
 *  multiLine=true 时用于粘贴 JSON 等多行内容。 */
@Composable
private fun DzxBindField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    password: Boolean = false,
    placeholder: String = "",
    multiLine: Boolean = false,
    readOnly: Boolean = false
) {
    val c = LocalDzxColors.current
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (label.isNotBlank()) Text(label, fontSize = 11.sp, color = c.sub)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (multiLine) Modifier.height(140.dp) else Modifier.height(44.dp))
                .clip(RoundedCornerShape(10.dp))
                .background(c.card)
                .border(1.dp, c.lineStrong, RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = if (multiLine) 10.dp else 0.dp),
            contentAlignment = if (multiLine) Alignment.TopStart else Alignment.CenterStart
        ) {
            if (value.isEmpty() && placeholder.isNotBlank()) {
                Text(placeholder, fontSize = 13.sp, color = c.ter, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = !multiLine,
                readOnly = readOnly,
                textStyle = TextStyle(fontSize = 13.sp, color = c.text, lineHeight = 19.sp),
                cursorBrush = SolidColor(c.accent),
                visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

/** 和 DzxBindField 同样式，但整块可点、右侧带箭头，点开弹选择器而非手输。 */
@Composable
private fun DzxSelectField(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "点击选择",
) {
    val c = LocalDzxColors.current
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (label.isNotBlank()) Text(label, fontSize = 11.sp, color = c.sub)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(c.card)
                .border(1.dp, c.lineStrong, RoundedCornerShape(10.dp))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onClick
                )
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                value.ifBlank { placeholder },
                fontSize = 13.sp,
                color = if (value.isBlank()) c.ter else c.text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = Icons.Default.KeyboardArrowDown,
                contentDescription = null,
                tint = c.ter,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

/**
 * 「出门散个步」独立页面（从「我的」页入口进入）：
 * 快捷固定值一键刷 + 每天自动刷的时间段自定义。
 * 账号密码在「账号数据管理 -> Zepp Life」里配置。
 */
@Composable
fun StepPage(state: MainState, onBack: () -> Unit) {
    val c = LocalDzxColors.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val bound = state.settings.zeppUser.isNotBlank()
    var showZeppDialog by remember { mutableStateOf(false) }
    var quickText by remember { mutableStateOf(state.settings.quickSteps.toString()) }
    var dailyText by remember { mutableStateOf(state.settings.dailySteps.toString()) }
    var startText by remember { mutableStateOf(state.settings.stepDailyStart) }
    var endText by remember { mutableStateOf(state.settings.stepDailyEnd) }
    var running by remember { mutableStateOf(false) }
    var ok by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }

    /** 校验并保存自动刷配置；返回 null=成功，否则返回错误文案 */
    fun saveAutoConfig(): String? {
        val d = dailyText.toIntOrNull()
        if (d == null || d !in 1..100000) return "自动刷步数要在 1~100000 之间"
        val hmRe = Regex("""^(\d{1,2}):(\d{2})$""")
        fun ok(t: String): Int? {
            val m = hmRe.find(t.trim()) ?: return null
            val h = m.groupValues[1].toInt(); val mi = m.groupValues[2].toInt()
            return if (h in 0..23 && mi in 0..59) h * 60 + mi else null
        }
        val s1 = ok(startText) ?: return "开始时间格式要像 06:30"
        val s2 = ok(endText) ?: return "结束时间格式要像 07:10"
        if (s2 < s1) return "结束时间要晚于开始时间"
        state.updateSettings {
            it.copy(dailySteps = d, stepDailyStart = startText.trim(), stepDailyEnd = endText.trim())
        }
        return null
    }

    Column(Modifier.fillMaxSize().background(if (LocalBackdropEnabled.current) Color.Transparent else c.bg)) {
        SubPageHeader("出门散个步", onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!bound) {
                DzxCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("还没绑定账号", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                        Text(
                            "绑定 Zepp Life（原小米运动）账号后才能刷步数。账号在「账号数据管理」里配置，密码加密保存在本机。",
                            fontSize = 12.sp, color = c.sub, lineHeight = 18.sp
                        )
                        DzxButton(
                            text = "去绑定 Zepp Life 账号",
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { showZeppDialog = true }
                        )
                    }
                }
            } else {
                // ── 快捷刷：固定值 + 一键执行 ──
                DzxCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("快捷刷", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                        Text(
                            "「我的」页的 ▶ 按钮和下面的按钮都用这个固定值，当日华米取较高值。",
                            fontSize = 12.sp, color = c.sub, lineHeight = 17.sp
                        )
                        DzxBindField(
                            label = "快捷刷步数（固定值）",
                            value = quickText,
                            onValueChange = { quickText = it.filter { ch -> ch.isDigit() }.take(6) },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = "默认 ${state.settings.quickSteps}"
                        )
                        DzxButton(
                            text = if (running) "正在同步…" else "出门散个步",
                            enabled = !running,
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                val steps = quickText.toIntOrNull() ?: state.settings.quickSteps
                                if (steps !in 1..100000) {
                                    ok = false
                                    result = "步数要在 1~100000 之间"
                                } else {
                                    running = true
                                    result = null
                                    val user = state.settings.zeppUser
                                    scope.launch {
                                        val res = withContext(Dispatchers.IO) {
                                            ZeppClient.sync(user, CryptoUtil.decrypt(state.settings.zeppPassEnc), steps)
                                        }
                                        running = false
                                        ok = res.ok
                                        result = res.msg
                                        state.showToast(res.msg)
                                        if (res.ok) {
                                            state.updateSettings { it.copy(quickSteps = steps, lastSteps = steps) }
                                        }
                                    }
                                }
                            }
                        )
                        if (result != null) {
                            Text(
                                result.orEmpty(),
                                fontSize = 12.sp,
                                color = if (ok) c.accent else c.danger
                            )
                        }
                    }
                }

                // ── 每天自动刷：独立配置 ──
                DzxCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("每天自动刷", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                                Text(
                                    if (state.settings.stepAutoDaily) "已开启 · $startText~$endText 之间执行"
                                    else "关闭 · 时间相同=固定刷，区间=随机刷",
                                    fontSize = 11.sp, color = c.sub
                                )
                            }
                            DzxSwitch(
                                checked = state.settings.stepAutoDaily && bound,
                                onCheckedChange = { on ->
                                    if (on) {
                                        val err = saveAutoConfig()
                                        if (err != null) {
                                            state.showToast(err)
                                            return@DzxSwitch
                                        }
                                    }
                                    state.updateSettings { it.copy(stepAutoDaily = on) }
                                    StepAlarmReceiver.scheduleNext(ctx)
                                    state.showToast(if (on) "已开启：$startText~$endText 每天自动刷" else "已关闭自动刷")
                                }
                            )
                        }

                        if (state.settings.stepAutoDaily) {
                            DzxBindField(
                                label = "自动刷步数",
                                value = dailyText,
                                onValueChange = {
                                    dailyText = it.filter { ch -> ch.isDigit() }.take(6)
                                    if (dailyText.toIntOrNull() in 1..100000) {
                                        state.updateSettings { s -> s.copy(dailySteps = dailyText.toInt()) }
                                        StepAlarmReceiver.scheduleNext(ctx)
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                placeholder = "默认 ${state.settings.dailySteps}"
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                DzxBindField(
                                    label = "开始时间",
                                    value = startText,
                                    onValueChange = { startText = it.take(5) },
                                    modifier = Modifier.weight(1f),
                                    placeholder = "06:30"
                                )
                                Text("至", fontSize = 12.sp, color = c.sub)
                                DzxBindField(
                                    label = "结束时间",
                                    value = endText,
                                    onValueChange = { endText = it.take(5) },
                                    modifier = Modifier.weight(1f),
                                    placeholder = "07:10"
                                )
                            }
                            Text(
                                "起止相同 = 固定时刻刷；区间 = 随机时刻刷，更接近真人。改完时间重新开关一次生效。",
                                fontSize = 11.sp, color = c.sub, lineHeight = 15.sp
                            )
                        }
                    }
                }

                // ── 账号状态 ──
                DzxCard {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("Zepp Life 账号", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                            Text("已绑定", fontSize = 12.sp, color = c.accent)
                        }
                        val masked = run {
                            val u = state.settings.zeppUser
                            if (u.length > 8) u.take(3) + "****" + u.takeLast(4)
                            else u.take(1) + "***" + u.takeLast(1)
                        }
                        Text("账号：$masked · 上次成功刷 ${state.settings.lastSteps} 步", fontSize = 12.sp, color = c.sub)
                        Text(
                            "校园网环境可能被华米风控拒绝，失败时建议切换移动数据重试。",
                            fontSize = 11.sp, color = c.sub, lineHeight = 15.sp
                        )
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { showZeppDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("修改账号")
                            }
                            OutlinedButton(onClick = {
                                state.updateSettings {
                                    it.copy(zeppUser = "", zeppPassEnc = "", stepAutoDaily = false)
                                }
                                StepAlarmReceiver.scheduleNext(ctx)
                                state.showToast("已解绑 Zepp Life 账号")
                            }) {
                                Text("解绑")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showZeppDialog) {
        ZeppBindDialog(state) { showZeppDialog = false }
    }
}

/**
 * 课前通知独立设置页。
 *
 * 用户 2.2.20 要求：上面放开关和提前时间预设，下面放相关权限。
 * 原来这些控件挤在「我的」页一张卡里，视觉上很乱；这里拆页后
 * 让「设置」与「排障」分成两个层级，进来先改偏好，权限放下面兜底。
 */
@Composable
fun ClassNotifyPage(
    state: MainState,
    onRequestNotifyPerm: ((Boolean) -> Unit) -> Unit,
    onBack: () -> Unit
) {
    val c = LocalDzxColors.current
    val ctx = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    fun notificationGranted(): Boolean {
        if (Build.VERSION.SDK_INT < 33) return true
        return ctx.checkSelfPermission("android.permission.POST_NOTIFICATIONS") ==
                PackageManager.PERMISSION_GRANTED
    }

    fun exactAlarmGranted(): Boolean {
        if (Build.VERSION.SDK_INT < 31) return true
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return am.canScheduleExactAlarms()
    }

    var notifyOk by remember { mutableStateOf(notificationGranted()) }
    var exactAlarmOk by remember { mutableStateOf(exactAlarmGranted()) }

    // 从系统设置返回后刷新权限状态；用户刚给了精确闹钟权限时补排一次闹钟。
    DisposableEffect(lifecycleOwner) {
        val obs = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                notifyOk = notificationGranted()
                val nextExact = exactAlarmGranted()
                if (nextExact && !exactAlarmOk && state.settings.classNotify) {
                    state.syncAlarms()
                    state.showToast("精确闹钟权限已开启，提醒时间已校准")
                }
                exactAlarmOk = nextExact
            }
        }
        lifecycleOwner.lifecycle.addObserver(obs)
        onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
    }

    fun enableClassNotify() {
        if (!notifyOk && Build.VERSION.SDK_INT >= 33) {
            onRequestNotifyPerm { granted ->
                notifyOk = granted
                if (granted) {
                    state.updateSettings { it.copy(classNotify = true) }
                    state.showToast(
                        if (exactAlarmOk || Build.VERSION.SDK_INT < 31)
                            "课前通知已开启"
                        else
                            "课前通知已开启，建议再打开下方精确闹钟权限"
                    )
                } else {
                    state.showToast("需要允许通知权限，才能收到课前提醒")
                }
            }
        } else {
            state.updateSettings { it.copy(classNotify = true) }
            state.showToast(
                if (exactAlarmOk || Build.VERSION.SDK_INT < 31)
                    "课前通知已开启"
                else
                    "课前通知已开启，建议再打开下方精确闹钟权限"
            )
        }
    }

    fun changeMinutes(minutes: Int) {
        state.updateSettings { it.copy(classNotifyMinutes = minutes) }
        if (state.settings.classNotify) {
            state.showToast("已改为提前 $minutes 分钟，提醒已重排")
        }
    }

    fun openNotificationSettings() {
        runCatching {
            if (Build.VERSION.SDK_INT >= 26) {
                ctx.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            } else {
                ctx.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                        .setData(Uri.parse("package:${ctx.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }.onFailure { state.showToast("打不开系统通知设置") }
    }

    fun openExactAlarmSettings() {
        if (Build.VERSION.SDK_INT < 31) return
        val opened = runCatching {
            ctx.startActivity(
                Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.isSuccess
        if (!opened) {
            runCatching {
                ctx.startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                        .setData(Uri.parse("package:${ctx.packageName}"))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }.onFailure { state.showToast("打不开系统闹钟设置") }
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(if (LocalBackdropEnabled.current) Color.Transparent else c.bg)
    ) {
        SubPageHeader("课前通知", onBack)

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp)
                .padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            DzxSectionTitle("提醒设置")
            DzxCard {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("课前通知", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "按本地课表，在上课前自动弹出课程提醒。\n" +
                                    if (state.settings.classNotify)
                                        "✅ 已开启 · 提前 ${state.settings.classNotifyMinutes} 分钟"
                                    else
                                        "💤 未开启 · 开启后按下方预设生效",
                            fontSize = 11.sp,
                            color = c.sub,
                            lineHeight = 16.sp
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    DzxSwitch(
                        checked = state.settings.classNotify,
                        onCheckedChange = { on ->
                            if (on) enableClassNotify()
                            else {
                                state.updateSettings { it.copy(classNotify = false) }
                                state.showToast("课前通知已关闭")
                            }
                        }
                    )
                }

                HorizontalDivider(color = c.line, thickness = 0.5.dp)

                Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    Text("提前时间", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                    Spacer(Modifier.height(4.dp))
                    Text("选择上课前多少分钟提醒，改完会重排未来 6 天的课程。", fontSize = 11.sp, color = c.sub)
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(5, 10, 15, 20, 30).forEach { m ->
                            DzxChip(
                                text = "$m 分",
                                selected = state.settings.classNotifyMinutes == m,
                                onClick = { changeMinutes(m) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            DzxSectionTitle("相关权限")
            DzxCard {
                ClassNotifyPermRow(
                    emoji = "🔔",
                    title = "通知权限",
                    desc = when {
                        notifyOk -> "已允许，课程提醒可以正常弹出。"
                        Build.VERSION.SDK_INT >= 33 -> "未允许，开启课前通知时需要系统授权。"
                        else -> "当前系统无需单独授权，可在系统设置里管理通知。"
                    },
                    ok = notifyOk,
                    buttonText = if (!notifyOk && Build.VERSION.SDK_INT >= 33) "去开启" else "管理",
                    buttonEnabled = true,
                    onAction = {
                        if (!notifyOk && Build.VERSION.SDK_INT >= 33) {
                            onRequestNotifyPerm { granted ->
                                notifyOk = granted
                                if (granted && state.settings.classNotify) state.syncAlarms()
                                state.showToast(if (granted) "通知权限已开启" else "仍未获得通知权限")
                            }
                        } else {
                            openNotificationSettings()
                        }
                    }
                )

                HorizontalDivider(color = c.line, thickness = 0.5.dp)

                ClassNotifyPermRow(
                    emoji = "⏰",
                    title = "精确闹钟权限",
                    desc = when {
                        exactAlarmOk -> "已允许，提醒会尽量准点触发。"
                        Build.VERSION.SDK_INT >= 31 -> "未开启：仍会提醒，但系统可能延迟弹出。"
                        else -> "当前系统无需单独设置。"
                    },
                    ok = exactAlarmOk,
                    buttonText = if (Build.VERSION.SDK_INT < 31) "无需" else if (exactAlarmOk) "管理" else "去开启",
                    buttonEnabled = Build.VERSION.SDK_INT >= 31,
                    onAction = { openExactAlarmSettings() }
                )
            }

            Text(
                "权限说明：\n" +
                        "🔔 通知权限决定「能不能弹出来」。\n" +
                        "⏰ 精确闹钟决定「会不会准点」。\n" +
                        "✅ 两个都打开，课前提醒最稳。",
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                fontSize = 11.sp,
                color = c.ter,
                lineHeight = 17.sp
            )
        }
    }
}

@Composable
private fun ClassNotifyPermRow(
    emoji: String,
    title: String,
    desc: String,
    ok: Boolean,
    buttonText: String,
    buttonEnabled: Boolean,
    onAction: () -> Unit
) {
    val c = LocalDzxColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(if (ok) c.accentSoft else c.fill),
            contentAlignment = Alignment.Center
        ) {
            Text(emoji, fontSize = 18.sp)
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = c.text)
            Spacer(Modifier.height(3.dp))
            Text(
                desc,
                fontSize = 11.sp,
                color = if (ok) c.ok else c.sub,
                lineHeight = 16.sp
            )
        }
        Spacer(Modifier.width(8.dp))
        DzxButton(
            text = buttonText,
            onClick = onAction,
            primary = !ok,
            enabled = buttonEnabled,
            modifier = Modifier.widthIn(min = 72.dp)
        )
    }
}

/** Zepp Life 账号绑定对话框（密码 AndroidKeyStore 加密存储，不回填明文） */
@Composable
private fun ZeppBindDialog(state: MainState, onDismiss: () -> Unit) {
    val c = LocalDzxColors.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var user by remember { mutableStateOf(state.settings.zeppUser) }
    var pass by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = { if (!saving) onDismiss() },
        containerColor = c.card,
        title = { Text("Zepp Life（步数）账号", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                DzxBindField("手机号 / 邮箱", user, { user = it }, Modifier.fillMaxWidth(), placeholder = "Zepp Life 注册账号")
                DzxBindField("Zepp Life 密码", pass, { pass = it }, Modifier.fillMaxWidth(), password = true, placeholder = "仅保存在本机，加密存储")
                Text(
                    "需要绑过任意手环或虚拟设备的账号，否则步数无法同步到支付宝 / 微信运动。",
                    fontSize = 11.sp, color = c.sub, lineHeight = 16.sp
                )
                if (err != null) Text(err.orEmpty(), fontSize = 12.sp, color = c.danger)
            }
        },
        confirmButton = {
            TextButton(
                enabled = !saving && user.isNotBlank() && pass.isNotBlank(),
                onClick = {
                    saving = true
                    err = null
                    val u = user.trim()
                    val p = pass.trim()
                    scope.launch {
                        val enc = withContext(Dispatchers.IO) { CryptoUtil.encrypt(p) }
                        state.updateSettings { it.copy(zeppUser = u, zeppPassEnc = enc) }
                        StepAlarmReceiver.scheduleNext(ctx)
                        saving = false
                        state.showToast("Zepp Life 账号已保存")
                        onDismiss()
                    }
                }
            ) { Text(if (saving) "保存中…" else "保存") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        }
    )
}
