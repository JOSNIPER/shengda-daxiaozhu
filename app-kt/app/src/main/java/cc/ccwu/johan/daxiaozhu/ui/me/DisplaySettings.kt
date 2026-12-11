package cc.ccwu.johan.daxiaozhu.ui.me

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cc.ccwu.johan.daxiaozhu.MainState
import cc.ccwu.johan.daxiaozhu.ui.common.DzxButton
import cc.ccwu.johan.daxiaozhu.ui.common.DzxCard
import cc.ccwu.johan.daxiaozhu.ui.common.DzxSectionTitle
import cc.ccwu.johan.daxiaozhu.ui.common.DzxSheet
import cc.ccwu.johan.daxiaozhu.ui.common.MajorSegmentedBar
import cc.ccwu.johan.daxiaozhu.ui.common.SegmentedGlass
import cc.ccwu.johan.daxiaozhu.ui.common.SubPageHeader
import cc.ccwu.johan.daxiaozhu.ui.theme.ACCENT_SCHEMES
import cc.ccwu.johan.daxiaozhu.ui.theme.BG_SCHEMES
import cc.ccwu.johan.daxiaozhu.ui.theme.LocalBackdropEnabled
import cc.ccwu.johan.daxiaozhu.ui.theme.LocalDzxColors
import cc.ccwu.johan.daxiaozhu.ui.theme.THEME_PRESETS
import cc.ccwu.johan.daxiaozhu.ui.theme.SURFACE_SCHEMES

/**
 * 显示设置的**全部内容**，整页与浮窗共用这一份。
 *
 * 之前只有浮窗，选项一多就顶到屏幕上边缘、滚动很别扭；
 * 现在主入口是整页（可滚动、分组清楚），浮窗保留作为快捷调整。
 */
@Composable
fun DisplaySettingsContent(state: MainState) {
    val c = LocalDzxColors.current
    val ctx = LocalContext.current

    // 背景图选择：拷进私有目录（相册 Uri 的临时授权会失效），只存文件名
    val bgPickLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val name = "bg_custom.img"
            ctx.contentResolver.openInputStream(uri)?.use { input ->
                java.io.File(ctx.filesDir, name).outputStream().use { out -> input.copyTo(out) }
            }
            state.updateSettings { it.copy(bgImageName = name) }
            state.showToast("背景图已设置")
        }.onFailure { state.showToast("图片读取失败") }
    }

    // 统一设置行：左标题（可带副标题），右控件，同一行；一行只改一项。
    @Composable
    fun SettingRow(
        title: String,
        subtitle: String? = null,
        onClick: (() -> Unit)? = null,
        compactControl: Boolean = false,
        control: @Composable () -> Unit
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .let { m -> if (onClick != null) m.clickable { onClick() } else m },
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 左侧标题列：允许两行换行 —— 系统字体放大时 8 字标题会被单行裁掉，
            // 副标题（小字）也会跟着看不见（2.2.10 之前用户反馈「小字没有了」的根因）。
            // 🔴 2.2.22：开关类行右侧只有 44dp，标题列再固定 120dp 就会在
            //    系统大字体下把「跟随系统字体大小」拆成两行；这类行让标题吃掉剩余宽度。
            val titleModifier = if (compactControl) {
                Modifier.weight(1f).padding(end = 8.dp)
            } else {
                Modifier.width(120.dp).padding(end = 8.dp)
            }
            Column(
                modifier = titleModifier,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(title, fontSize = 14.sp, color = c.text, maxLines = 2, lineHeight = 17.sp)
                if (subtitle != null) {
                    Text(subtitle, fontSize = 10.sp, color = c.ter, maxLines = 2, lineHeight = 13.sp)
                }
            }
            Box(
                modifier = if (compactControl) Modifier.width(52.dp) else Modifier.weight(1f),
                contentAlignment = Alignment.CenterEnd
            ) {
                control()
            }
        }
    }

    // 分段选项：右侧窄胶囊，不再占满整行。
    @Composable
    fun OptionRow(label: String, items: List<Pair<String, String>>, current: String, onPick: (String) -> Unit) {
        SettingRow(label) {
            MajorSegmentedBar(
                items = items.map { it.second },
                selectedIndex = items.indexOfFirst { it.first == current }.coerceAtLeast(0),
                onSelect = { onPick(items[it].first) },
                modifier = Modifier.fillMaxWidth(),
                glass = SegmentedGlass.GLASS,
                compact = true
            )
        }
    }

    /** 色板行：左标题，右一排小圆点；每项仍只占一行。 */
    @Composable
    fun SwatchRow(
        title: String,
        hint: String,
        entries: List<Triple<String, String, Color>>,
        current: String,
        onPick: (String) -> Unit,
    ) {
        SettingRow(title, hint) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                entries.forEach { (id, label, swatch) ->
                    val on = current == id
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(swatch)
                                .border(
                                    width = if (on) 2.dp else 1.dp,
                                    color = if (on) c.accent else c.lineStrong,
                                    shape = CircleShape
                                )
                                .clickable { onPick(id) },
                            contentAlignment = Alignment.Center
                        ) {
                            if (on) {
                                Text(
                                    "✓", fontSize = 11.sp, fontWeight = FontWeight.Bold,
                                    color = if (c.isDark) Color.Black else Color.White
                                )
                            }
                        }
                        Text(
                            label, fontSize = 9.sp, maxLines = 1,
                            color = if (on) c.accent else c.ter,
                            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {


        // ════════ 外观 ════════
        DzxSectionTitle("外观")
        DzxCard {
            Column {
                OptionRow(
                    "显示模式",
                    listOf("light" to "浅色", "dark" to "深色", "auto" to "自动"),
                    state.settings.themeMode
                ) { state.updateSettings { s -> s.copy(themeMode = it) } }
                HorizontalDivider(color = c.line, thickness = 0.5.dp)

                // ── 主题套餐 ──
                SwatchRow(
                    title = "主题",
                    hint = "成套配色",
                    entries = THEME_PRESETS.map {
                        Triple(it.id, it.label, Color(if (c.isDark) it.dark else it.light))
                    },
                    current = state.settings.themePreset
                ) { id ->
                    THEME_PRESETS.firstOrNull { it.id == id }?.let { tp ->
                        state.updateSettings { s ->
                            s.copy(
                                themePreset = tp.id,
                                bgTheme = tp.bgId,
                                surfaceTheme = tp.surfaceId,
                                accentTheme = tp.accentId
                            )
                        }
                    }
                }
                HorizontalDivider(color = c.line, thickness = 0.5.dp)

                // 底部导航栏形态
                OptionRow(
                    "底部导航栏",
                    listOf("floating" to "悬浮胶囊", "flat" to "平放底部"),
                    state.settings.bottomBarStyle
                ) { state.updateSettings { s -> s.copy(bottomBarStyle = it) } }
                HorizontalDivider(color = c.line, thickness = 0.5.dp)

                SettingRow("液态动效", "关闭后切换不播放动画", compactControl = true) {
                    androidx.compose.material3.Switch(
                        checked = state.settings.liquidMotion,
                        onCheckedChange = { state.updateSettings { s -> s.copy(liquidMotion = it) } },
                        colors = androidx.compose.material3.SwitchDefaults.colors(
                            checkedThumbColor = c.onAccent,
                            checkedTrackColor = c.accent
                        )
                    )
                }
            }
        }

        // ════════ 文字 ════════
        DzxSectionTitle("文字")
        DzxCard {
            Column {
                SettingRow(
                    "跟随系统字体大小",
                    "文字跟着系统设置，关闭后可手动三档调节",
                    compactControl = true
                ) {
                    androidx.compose.material3.Switch(
                        checked = state.settings.fontFollowSystem,
                        onCheckedChange = { state.updateSettings { s -> s.copy(fontFollowSystem = it) } },
                        colors = androidx.compose.material3.SwitchDefaults.colors(
                            checkedThumbColor = c.onAccent,
                            checkedTrackColor = c.accent
                        )
                    )
                }
                if (!state.settings.fontFollowSystem) {
                    HorizontalDivider(color = c.line, thickness = 0.5.dp)
                    OptionRow(
                        "固定字号",
                        listOf("s" to "小", "std" to "标准", "l" to "大"),
                        state.settings.fontScale
                    ) { v -> state.updateSettings { s -> s.copy(fontScale = v) } }
                }
                HorizontalDivider(color = c.line, thickness = 0.5.dp)

                // 课表文字：只影响课程格里的字，和界面字体分开调
                OptionRow(
                    "课表文字",
                    listOf("s" to "小", "std" to "标准", "l" to "大"),
                    state.settings.gridFontScale
                ) { state.updateSettings { s -> s.copy(gridFontScale = it) } }
            }
        }

        // ════════ 课表 ════════
        DzxSectionTitle("课表")
        DzxCard {
            OptionRow(
                "课程块配色",
                listOf("tea" to "淡茶色", "macaron" to "马卡龙色"),
                state.settings.colorTheme
            ) { k ->
                state.updateSettings {
                    it.copy(colorTheme = k, courseColors = emptyMap(), autoColors = emptyMap())
                }
                state.settings = state.store.assignAutoColors(state.courses, state.settings)
            }
        }
        // ════════ 更多 ════════
        DzxSectionTitle("更多")
        var advOpen by remember { mutableStateOf(false) }
        val hasBg = state.settings.bgImageName.isNotBlank()
        DzxCard {
            Column {
                SettingRow(
                    title = "高级自定义",
                    subtitle = if (advOpen) "已展开" else "单独调整背景 / 表面 / 强调色",
                    onClick = { advOpen = !advOpen }
                ) {
                    Text(if (advOpen) "收起" else "展开", fontSize = 12.sp, color = c.accent)
                }
                if (advOpen) {
                    HorizontalDivider(color = c.line, thickness = 0.5.dp)
                    SwatchRow(
                        title = "背景色", hint = "页面底与光斑",
                        entries = BG_SCHEMES.map {
                            Triple(it.id, it.label, Color(if (c.isDark) it.darkBg else it.lightBg))
                        },
                        current = state.settings.bgTheme,
                        onPick = { state.updateSettings { s -> s.copy(bgTheme = it, themePreset = "custom") } }
                    )
                    HorizontalDivider(color = c.line, thickness = 0.5.dp)
                    SwatchRow(
                        title = "表面色", hint = "卡片底色",
                        entries = SURFACE_SCHEMES.map {
                            Triple(it.id, it.label, Color(if (c.isDark) it.darkCard else it.lightCard))
                        },
                        current = state.settings.surfaceTheme,
                        onPick = { state.updateSettings { s -> s.copy(surfaceTheme = it, themePreset = "custom") } }
                    )
                    HorizontalDivider(color = c.line, thickness = 0.5.dp)
                    SwatchRow(
                        title = "强调色", hint = "按钮与选中态",
                        entries = ACCENT_SCHEMES.map {
                            Triple(it.id, it.label, Color(if (c.isDark) it.dark else it.light))
                        },
                        current = state.settings.accentTheme,
                        onPick = { state.updateSettings { s -> s.copy(accentTheme = it, themePreset = "custom") } }
                    )
                }
                HorizontalDivider(color = c.line, thickness = 0.5.dp)

                // ── 背景图 ──
                SettingRow("背景图", "选图后自动模糊并压暗") {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DzxButton(
                            text = if (hasBg) "更换" else "选择",
                            primary = false,
                            modifier = Modifier.width(72.dp),
                            onClick = { bgPickLauncher.launch("image/*") }
                        )
                        if (hasBg) {
                            DzxButton(
                                text = "移除",
                                primary = false,
                                modifier = Modifier.width(60.dp),
                                onClick = {
                                    runCatching {
                                        val old = ctx.filesDir.resolve(state.settings.bgImageName)
                                        if (old.exists()) old.delete()
                                    }
                                    state.updateSettings { it.copy(bgImageName = "") }
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 显示设置整页 —— 主入口。 */
@Composable
fun DisplaySettingsPage(state: MainState, onBack: () -> Unit) {
    val c = LocalDzxColors.current
    Column(
        Modifier
            .fillMaxSize()
            .background(if (LocalBackdropEnabled.current) Color.Transparent else c.bg)
    ) {
        SubPageHeader("显示设置", onBack)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            DisplaySettingsContent(state)
            Spacer(Modifier.height(18.dp))
            // 兼容浮窗：整页看全量，浮窗做快速调整
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .border(1.dp, c.line, RoundedCornerShape(12.dp))
                    .clickable {
                        state.subPage = cc.ccwu.johan.daxiaozhu.SubPage.NONE
                        state.showDisplaySheet = true
                    }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text("以浮窗方式快速调整", fontSize = 13.sp, color = c.accent)
            }
        }
    }
}

/** 显��设置浮窗 —— 保留作为快捷调整入口，与整页共用同一份内容。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DisplaySheet(state: MainState, onDismiss: () -> Unit) {
    DzxSheet(onDismiss = onDismiss, extra = 20.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
        ) {
            Text("显示设置", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(14.dp))
            DisplaySettingsContent(state)
        }
    }
}
