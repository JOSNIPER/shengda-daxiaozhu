package cc.ccwu.johan.daxiaozhu

import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cc.ccwu.johan.daxiaozhu.ui.me.*
import cc.ccwu.johan.daxiaozhu.ui.schedule.ScheduleScreen
import cc.ccwu.johan.daxiaozhu.ui.study.StudyScreen
import cc.ccwu.johan.daxiaozhu.ui.common.DzxBottomBar
import cc.ccwu.johan.daxiaozhu.ui.common.bottomBarStyleOf
import cc.ccwu.johan.daxiaozhu.ui.theme.DaXiaoZhuTheme
import cc.ccwu.johan.daxiaozhu.ui.theme.resolveBg
import cc.ccwu.johan.daxiaozhu.ui.theme.LocalDzxColors
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private var permCallback: ((Boolean) -> Unit)? = null
    private var appState: MainState? = null

    private val requestPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        permCallback?.invoke(granted)
        permCallback = null
    }

    private fun requestNotifyPermission(cb: (Boolean) -> Unit) {
        if (Build.VERSION.SDK_INT < 33) {
            cb(true)
            return
        }
        val ok = checkSelfPermission("android.permission.POST_NOTIFICATIONS") == PackageManager.PERMISSION_GRANTED
        if (ok) {
            cb(true)
            return
        }
        permCallback = cb
        requestPermLauncher.launch("android.permission.POST_NOTIFICATIONS")
    }

    private fun isSystemDark(): Boolean =
        (resources.configuration.uiMode and
                android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
                android.content.res.Configuration.UI_MODE_NIGHT_YES

    private fun applySystemBars(dark: Boolean = isSystemDark()) {
        // 🔴 三键导航 vs 全面屏手势的适配（用户 2026-12-02 提问）：
        //    弹窗底部与三键导航栏重合，上移固定值又让手势用户觉得空 ——
        //    根因是这里既没显式声明 edge-to-edge，代码里却已用 navigationBarsPadding()，
        //    而 Android 15 起系统会强制 edge-to-edge，导致系统栏空间的口径前后不一致。
        //    解法：显式开启 edge-to-edge，让所有版本行为统一，insets 才可靠；
        //    底部留白一律交给 navigationBarsPadding / BottomSheet 的 windowInsets
        //    按当前导航方式动态给值 —— 三键给 ~48dp、手势给 ~24dp，绝不写死。
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)

        window.apply {
            addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)
            statusBarColor = android.graphics.Color.TRANSPARENT
            navigationBarColor = android.graphics.Color.TRANSPARENT
        }
        val controller = androidx.core.view.WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = !dark
        controller.isAppearanceLightNavigationBars = !dark
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 🔴 旧版 Manifest 固定 Light 主题，但 Compose 内容跟随系统深色，
        //    深色模式下出现「白色状态栏 + 深色页面」割裂。这里按系统明暗
        //    动态设置系统栏，和 Theme.kt 的 Light/DarkDzxPalette 对齐。
        applySystemBars()
        val state = MainState(this).also { appState = it }
        setContent {
            // 亮暗模式：auto 跟随系统 / light 强制浅色 / dark 强制深色。
            // 状态栏图标明暗也要跟着走，否则深色页面配黑色图标会看不见。
            val systemDark = androidx.compose.foundation.isSystemInDarkTheme()
            val dark = when (state.settings.themeMode) {
                "light" -> false
                "dark" -> true
                else -> systemDark
            }
            LaunchedEffect(dark) { applySystemBars(dark) }
            DaXiaoZhuTheme(
                darkTheme = dark,
                accentId = state.settings.accentTheme,
                surfaceId = state.settings.surfaceTheme,
                bgId = state.settings.bgTheme,
                fontFollowSystem = state.settings.fontFollowSystem,
                fontScale = state.settings.fontScale
            ) {
                // 🔴 2.2.21：字体缩放统一交给 DaXiaoZhuTheme 处理。
                //    这里原来又套了一层 LocalDensity，fontScale 永远按应用内三档算，
                //    "跟随系统字体大小" 实际被覆盖成 1.0，所以看起来是假的。
                DaXiaoZhuApp(
                    state = state,
                    onRequestNotifyPerm = { cb -> requestNotifyPermission(cb) }
                )
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        appState?.dispose()
        appState = null
    }
}

/** 路线 B 专用：无自定义背景图时是否铺内置光斑背板。打 3.a 包时改 false。 */
private const val ENABLE_BUILTIN_BACKDROP = true

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun DaXiaoZhuApp(
    state: MainState,
    onRequestNotifyPerm: ((Boolean) -> Unit) -> Unit
) {
    val c = LocalDzxColors.current

    BackHandler(enabled = state.subPage != SubPage.NONE || state.currentTab != MainTab.SCHEDULE) {
        when {
            state.subPage != SubPage.NONE -> state.subPage = SubPage.NONE
            state.currentTab != MainTab.SCHEDULE -> state.currentTab = MainTab.SCHEDULE
        }
    }

    LaunchedEffect(state.toastText) {
        if (state.toastText != null) {
            delay(2400)
            state.toastText = null
        }
    }

    // 路线 B：背景图作为「玻璃材质的前提」。
    // 有图时铺满并模糊 —— 玻璃层半透明叠上去，透出的就是被虚化的照片，
    // 这才是真正看得到的玻璃质感（纯色底模糊后还是纯色，看不出效果）。
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val bgFile = remember(state.settings.bgImageName) {
        state.settings.bgImageName.takeIf { it.isNotBlank() }
            ?.let { java.io.File(ctx.filesDir, it) }
            ?.takeIf { it.exists() }
    }
    val bgBitmap = remember(bgFile) {
        bgFile?.let {
            runCatching { android.graphics.BitmapFactory.decodeFile(it.absolutePath) }.getOrNull()
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(c.bg)) {
        // 路线 B 的内置背板：没选图时也铺一层柔和光斑。
        // 玻璃要「透」得出来，底下必须有色彩层次 —— 纯色底上再怎么调 alpha 都是块灰。
        // 光斑用主题色 + 两个邻近色，位置错开，形成自然的光影分布。
        if (bgBitmap == null && ENABLE_BUILTIN_BACKDROP) {
            Box(
                Modifier
                    .fillMaxSize()
                    .drawBehind {
                        drawRect(c.bg)
                        val w = size.width
                        val h = size.height
                        fun glow(cx: Float, cy: Float, r: Float, color: Color) {
                            drawCircle(
                                brush = Brush.radialGradient(
                                    colors = listOf(color, Color.Transparent),
                                    center = Offset(cx, cy),
                                    radius = r
                                ),
                                radius = r,
                                center = Offset(cx, cy)
                            )
                        }
                        // 光斑取「背景色」通道解析出的 glow：
                        //   选纯白/浅白/米白 → 用该背景的中性色，光斑低调不抢色；
                        //   选「跟随强调色」→ 直接用 accent，换色时背景一起走。
                        val glowBase = resolveBg(
                            dark = c.isDark,
                            bgId = state.settings.bgTheme,
                            accent = c.accent
                        ).glow
                        glow(w * 0.12f, h * 0.10f, w * 0.95f, glowBase.copy(alpha = if (c.isDark) 0.34f else 0.30f))
                        glow(w * 0.92f, h * 0.34f, w * 0.80f, glowBase.copy(alpha = if (c.isDark) 0.12f else 0.13f))
                        // 🔴 第三团光原本落在 h*0.92（正对底部导航栏），在米白底上会形成
                        //    一片亮带 —— 悬浮胶囊底下垫着这块亮区，看起来就像「垫了层白布」。
                        //    往上移到 0.72 并压低强度，底栏区域干净了，胶囊才真的浮起来。
                        glow(w * 0.30f, h * 0.72f, w * 0.85f, glowBase.copy(alpha = if (c.isDark) 0.18f else 0.14f))
                    }
            )
        }
        if (bgBitmap != null) {
            // 铺图 + 模糊 + 压暗，形成有色彩的景深底
            androidx.compose.foundation.Image(
                bitmap = bgBitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .then(
                        if (android.os.Build.VERSION.SDK_INT >= 31) {
                            Modifier.blur(22.dp)
                        } else Modifier
                    )
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        if (c.isDark) Color.Black.copy(alpha = 0.62f)
                        else Color.White.copy(alpha = 0.52f)
                    )
            )
        }
        // 🔴 2.2.4：在 Activity 窗口里实测导航栏高度。
        //    ModalBottomSheet 走自建 Dialog 窗口，那份 insets 读不到三键导航栏（常为 0），
        //    所以必须从 Activity 窗口这一层取，再通过 CompositionLocal 下发给弹窗。
        //    这里是 Activity 的组合根（不在任何 Dialog 里），读到的就是 Activity 窗口的
        //    insets；用 asPaddingValues 而非一次性读 View，旋转/导航方式切换时会自动重组。
        val activityNavBarInset =
            androidx.compose.foundation.layout.WindowInsets.navigationBars
                .asPaddingValues()
                .calculateBottomPadding()

        CompositionLocalProvider(
            cc.ccwu.johan.daxiaozhu.ui.theme.LocalBackdropEnabled provides (bgBitmap != null || ENABLE_BUILTIN_BACKDROP),
            cc.ccwu.johan.daxiaozhu.ui.theme.LocalLiquidMotion provides state.settings.liquidMotion,
            // 🔧 2.2.2beta2：顶部/中部动态分类栏跟着底部导航形态一起变。
            cc.ccwu.johan.daxiaozhu.ui.common.LocalBottomBarStyle provides
                cc.ccwu.johan.daxiaozhu.ui.common.bottomBarStyleOf(state.settings.bottomBarStyle),
            // 🔴 2.2.4：弹窗（ModalBottomSheet）自建 Dialog 窗口，读不到 Activity 窗口的
            //    导航栏 insets，底部按钮会被系统三键切掉一半。这里在 Activity 窗口里
            //    实测 navigationBars 高度并下发，弹窗按实测值补底部留白。
            cc.ccwu.johan.daxiaozhu.ui.common.LocalActivityNavBarInset provides activityNavBarInset
        ) {
        Scaffold(
            containerColor = if (bgBitmap != null) Color.Transparent else c.bg,
            bottomBar = {
                if (state.subPage == SubPage.NONE) {
                    // 🔧 ext 版（外校精简版）：公告是升达官网栏目，整 tab 阉割
                    val tabs = buildList {
                        add(MainTab.SCHEDULE to "课表")
                        add(MainTab.STUDY to "学习")
                        if (!cc.ccwu.johan.daxiaozhu.data.EXT_EDITION) add(MainTab.LIFE to "公告")
                        add(MainTab.ME to "我的")
                    }
                    DzxBottomBar(
                        labels = tabs.map { it.second },
                        selectedIndex = tabs.indexOfFirst { it.first == state.currentTab }.coerceAtLeast(0),
                        onSelect = { idx -> state.currentTab = tabs[idx].first },
                        style = bottomBarStyleOf(state.settings.bottomBarStyle)
                    )
                }
            }
        ) { innerPadding ->
            Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
                // 页面转场：打开子页从右侧滑入，返回时滑回右侧，底层页轻微左移。
                // tab 是平级切换，仍只淡入淡出（用户这次澄清的问题不在翻页，恢复原设定）。
                val navKey = state.subPage to state.currentTab
                AnimatedContent(
                    targetState = navKey,
                    transitionSpec = {
                        val subChanged = initialState.first != targetState.first
                        val goingIn = targetState.first != SubPage.NONE
                        if (subChanged) {
                            val enter = slideInHorizontally(
                                animationSpec = tween(300, easing = FastOutSlowInEasing),
                                initialOffsetX = { full -> if (goingIn) full else -full / 4 }
                            ) + fadeIn(tween(220))
                            val exit = slideOutHorizontally(
                                animationSpec = tween(300, easing = FastOutSlowInEasing),
                                targetOffsetX = { full -> if (goingIn) -full / 4 else full }
                            ) + fadeOut(tween(180))
                            enter togetherWith exit
                        } else {
                            fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                        }
                    },
                    label = "pageTransition"
                ) { key ->
                    when (key.first) {
                        SubPage.CALENDAR -> CalendarPage(state) { state.subPage = SubPage.NONE }
                        SubPage.ABOUT -> AboutAppPage(state) { state.subPage = SubPage.NONE }
                        SubPage.ABOUT_AUTHOR -> AboutAuthorPage(state) { state.subPage = SubPage.NONE }
                        SubPage.ACCOUNTS -> AccountsPage(state) { state.subPage = SubPage.NONE }
                        SubPage.STEPS -> cc.ccwu.johan.daxiaozhu.ui.me.StepPage(state) { state.subPage = SubPage.NONE }
                        SubPage.SETTINGS -> SettingsPage(state) { state.subPage = SubPage.NONE }
                        SubPage.ARCHIVE -> cc.ccwu.johan.daxiaozhu.ui.me.ArchivePage(state) { state.subPage = SubPage.NONE }
                        SubPage.DISPLAY -> cc.ccwu.johan.daxiaozhu.ui.me.DisplaySettingsPage(state) { state.subPage = SubPage.NONE }
                        SubPage.CLASS_NOTIFY -> cc.ccwu.johan.daxiaozhu.ui.me.ClassNotifyPage(
                            state, onRequestNotifyPerm
                        ) { state.subPage = SubPage.NONE }
                        SubPage.NOTICE -> {
                            val n = state.noticeDetail
                            if (n == null) {
                                state.subPage = SubPage.NONE
                            } else {
                                cc.ccwu.johan.daxiaozhu.ui.life.NoticeDetailPage(state, n) {
                                    state.subPage = SubPage.NONE
                                }
                            }
                        }
                        SubPage.NONE -> when (key.second) {
                            MainTab.SCHEDULE -> ScheduleScreen(
                                state = state,
                                onOpenSemesterSheet = { state.subPage = SubPage.SETTINGS }
                            )
                            MainTab.STUDY -> StudyScreen(state)
                            MainTab.LIFE -> cc.ccwu.johan.daxiaozhu.ui.life.LifeScreen(state)
                            MainTab.ME -> MeScreen(state = state)
                        }
                    }
                }
            }
        }
        }

        // 显示设置的浮窗形态（从整页底部切过来）
        if (state.showDisplaySheet) {
            cc.ccwu.johan.daxiaozhu.ui.me.DisplaySheet(state) { state.showDisplaySheet = false }
        }

        state.toastText?.let { msg ->
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 90.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(Color(0xEB262122))
                    .padding(horizontal = 16.dp, vertical = 9.dp)
            ) {
                Text(msg, color = Color(0xFFFBF9F6), fontSize = 12.sp)
            }
        }
    }
}
