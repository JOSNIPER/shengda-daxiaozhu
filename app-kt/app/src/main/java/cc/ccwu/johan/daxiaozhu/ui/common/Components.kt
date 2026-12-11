package cc.ccwu.johan.daxiaozhu.ui.common

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cc.ccwu.johan.daxiaozhu.ui.theme.LocalBackdropEnabled
import cc.ccwu.johan.daxiaozhu.ui.theme.surfaceAlpha
import cc.ccwu.johan.daxiaozhu.ui.theme.LocalDzxColors

/*
 * 全局视觉规范（2026-12-02 统一）
 *
 * 选中态分三层语义，各用各的组件，不再混用：
 *   ① 分段切换（页面内大分类，如 课程/成绩/学习通）→ MajorSegmentedBar
 *      底槽 fill + 选中项白卡 + accent 字，克制不刺眼。
 *   ② 筛选胶囊（可多选项、学期筛选）→ DzxChip
 *      选中 accentSoft 浅底 + accent 字 + accent 细边。
 *   ③ 格子选择（星期/节次/周次这类紧凑多选）→ DzxOptionCell
 *      选中 accent 实心 + onAccent 字（小面积需要强对比）。
 *   按钮只有两种：主操作 accent 实心，次操作描边。
 *   圆角：大卡 18 / 卡内块 12 / 输入与格子 10 / 胶囊 999。
 */

/** 玻璃材质档位：none 原样（纯色卡）/ glass 伪玻璃（路线 A）。 */
enum class SegmentedGlass { NONE, GLASS }

/**
 * 分段切换条。
 *
 * glass = GLASS 时走达小助的「暖釉」材质：
 *   ① 选中块使用主色调的雾面渐层与细高光边，和主题配色呼应；
 *   ② 按住拖动时滑块直接跟手，沿拖动方向轻微拉长；
 *   ③ 松手后用弹簧归位，并让文字选中态跟随滑块；
 * 不复制背景像素，背后有自定义背景时用半透明面层透出氛围。
 */
@Composable
fun MajorSegmentedBar(
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    glass: SegmentedGlass = SegmentedGlass.NONE,
    /** 背后是否真有内容可透（路线 B 有背景图时传 true，玻璃会明显更透明）。 */
    backdrop: Boolean = false,
    /** 设置页用的窄版胶囊：右侧定宽，不再占满整行。 */
    compact: Boolean = false
) {
    val c = LocalDzxColors.current
    if (glass == SegmentedGlass.GLASS) {
        GlassSegmentedBar(items, selectedIndex, onSelect, modifier, backdrop, compact)
        return
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(c.fill)
            .border(1.dp, c.line, RoundedCornerShape(14.dp))
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        items.forEachIndexed { idx, label ->
            val on = idx == selectedIndex
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (on) c.card else Color.Transparent)
                    .let { m -> if (on) m.border(1.dp, c.line, RoundedCornerShape(10.dp)) else m }
                    .clickable { onSelect(idx) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    color = if (on) c.accent else c.sub,
                    fontSize = 14.sp,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * 路线 A：伪液态玻璃分段条。
 *
 * 用 BoxWithConstraints 量出轨道宽度，算每格位置；选中块用
 * animateFloatAsState 平滑滑过去（带一点过冲，像液体被推动）。
 * 玻璃质感靠三层：半透明填充、上亮下暗渐变边框、极淡的投影。
 */
@Composable
private fun GlassSegmentedBar(
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Boolean = false,
    compact: Boolean = false
) {
    // 页面内分段条一律走 DzxPillBar 的 embedded 分支：固定胶囊、不跟随底部样式。
    // compact=true 时收成右侧窄胶囊，供显示设置「左标题 / 右选项」行使用。
    DzxPillBar(
        labels = items,
        selectedIndex = selectedIndex,
        onSelect = onSelect,
        style = LocalBottomBarStyle.current,
        modifier = modifier,
        embedded = true,
        compact = compact
    )
}

/**
 * 双格液态胶囊 —— 用于「日/周」这类只有两个状态、且控件本身很小的场景。
 *
 * 外观就是学习页那套胶囊分段条（两格都显示，选中格有滑块），**但整条是一个按钮**：
 * 点任意位置都切到另一个视图，而不是「点哪格选哪格」。
 * 滑块动画、速度形变、文字渐变全部复用 DzxPillBar，与其它液态切换完全一致。
 *
 * 🔧 2.2.5：原先是「单格只显示当前视图」的 58×34dp 小胶囊，
 * 用户要求改回两格样式但保留「整块可点」的交互。
 *
 * @param labels 两格的文案，顺序即 selectedIndex 的顺序。
 */
@Composable
fun DzxModePill(
    labels: List<String>,
    selectedIndex: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    desc: String? = null
) {
    DzxPillBar(
        labels = labels,
        selectedIndex = selectedIndex,
        onSelect = { onClick() },
        style = LocalBottomBarStyle.current,
        modifier = modifier.let { m ->
            if (desc != null) m.semantics { contentDescription = desc } else m
        },
        embedded = true,
        compact = true,
        // 两格小控件：定宽 84dp，与截图一致
        fixedWidth = 84.dp,
        onAnyClick = onClick
    )
}

/** 筛选胶囊：选中浅底 + 主色字 + 主色细边，用于学期筛选、显示设置选项。 */
@Composable
fun DzxChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val c = LocalDzxColors.current
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (selected) c.accentSoft else c.fill)
            .border(1.dp, if (selected) c.accent else c.lineStrong, RoundedCornerShape(999.dp))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 12.sp,
            color = if (selected) c.accent else c.sub,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1
        )
    }
}

/** 格子选择单元：星期 / 节次 / 周次统一用这个，选中实心主色。 */
@Composable
fun DzxOptionCell(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 32.dp,
    fontSize: Int = 12
) {
    val c = LocalDzxColors.current
    Box(
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) c.accent else c.card)
            .border(1.dp, if (selected) c.accent else c.lineStrong, RoundedCornerShape(9.dp))
            .clickable { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = fontSize.sp,
            color = if (selected) c.onAccent else c.text,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1
        )
    }
}

/** 统一按钮：主操作 accent 实心，次操作 card 底 + 描边。高度 42、圆角 12。 */
@Composable
fun DzxButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = true,
    enabled: Boolean = true
) {
    val c = LocalDzxColors.current
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .height(42.dp)
            .clip(shape)
            .background(
                when {
                    !enabled -> c.fill
                    primary -> c.accent
                    else -> c.card
                }
            )
            .border(
                1.dp,
                when {
                    !enabled -> c.line
                    primary -> c.accent
                    else -> c.lineStrong
                },
                shape
            )
            .clickable(enabled = enabled) { onClick() },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = when {
                !enabled -> c.ter
                primary -> c.onAccent
                else -> c.text
            }
        )
    }
}

/** 统一开关：44×26 胶囊 + 22 圆点。替代各页自绘的开关。 */
@Composable
fun DzxSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    enabled: Boolean = true,
    modifier: Modifier = Modifier
) {
    val c = LocalDzxColors.current
    Box(
        modifier = modifier
            .width(44.dp)
            .height(26.dp)
            .clip(RoundedCornerShape(999.dp))
            .background(
                when {
                    !enabled -> c.fill
                    checked -> c.accent
                    else -> c.lineStrong
                }
            )
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(2.dp),
        contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
    ) {
        Box(
            Modifier
                .size(22.dp)
                .clip(CircleShape)
                .background(if (enabled) Color.White else c.ter)
        )
    }
}

@Composable
fun SubPageHeader(
    title: String,
    onBack: () -> Unit
) {
    val c = LocalDzxColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onBack) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = "返回",
                tint = c.text,
                modifier = Modifier.size(28.dp)
            )
        }
        Text(
            text = title,
            color = c.text,
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun DzxSectionTitle(title: String, modifier: Modifier = Modifier) {
    val c = LocalDzxColors.current
    Text(
        text = title,
        color = c.sub,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier.padding(start = 4.dp, top = 14.dp, bottom = 6.dp)
    )
}

/**
 * 内容卡片 = Material 3 的 SurfaceContainer 角色。
 *
 * 有背景背板时（LocalBackdropEnabled）使用经典半透明卡片和细描边，
 * 让底下的光斑/照片透出；纯色页面仍使用实色卡片。
 */
@Composable
fun DzxCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val c = LocalDzxColors.current
    val glass = LocalBackdropEnabled.current
    val alpha = if (glass) surfaceAlpha(c.isDark) else 1f
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(if (glass) c.card.copy(alpha = alpha) else c.card)
            .let {
                if (glass) {
                    it.border(
                        width = 1.dp,
                        color = if (c.isDark) Color(0x1FFFFFFF) else Color(0x66FFFFFF),
                        shape = RoundedCornerShape(18.dp)
                    )
                } else it
            },
        content = content
    )
}

@Composable
fun DzxPillRow(
    title: String,
    value: String = "",
    showArrow: Boolean = true,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    val c = LocalDzxColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(c.rowBg)
            .let { m -> if (onClick != null) m.clickable { onClick() } else m }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = c.text,
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium
        )
        Spacer(Modifier.width(12.dp))
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (value.isNotBlank()) {
                Text(
                    text = value,
                    color = c.sub,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
            }
            if (trailing != null) {
                Spacer(Modifier.width(6.dp))
                trailing()
            } else if (showArrow) {
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = null,
                    tint = c.ter,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/**
 * 底部弹窗的「导航栏安全区」统一入口。
 *
 * 🔴 为什么不能直接用 ModalBottomSheet 自带的 windowInsets：
 *   material3 1.3.1 的 ModalBottomSheet 不是画在 Activity 窗口里，而是自建了一个
 *   Dialog 窗口（ModalBottomSheetDialogWrapper）。它的 contentWindowInsets 默认取
 *   BottomSheetDefaults.windowInsets = safeDrawing.only(Bottom)，读的是**这个 Dialog
 *   窗口**的 insets —— 而三键导航栏属于 Activity 窗口，Dialog 窗口里读到的
 *   navigationBars 往往是 0，于是弹窗内容直接压在系统三键上，按钮被切掉一半。
 *   铁证：底部导航栏用 navigationBarsPadding() 一直正常（Activity 窗口，insets 可靠），
 *   弹窗却不行 —— 两者 insets 来源不同。
 *
 * 🔧 解法：在 Activity 窗口里把 navigationBars 的真实高度量出来，通过
 *   LocalActivityNavBarInset 传下来（Dialog 内容仍继承父 CompositionLocal），
 *   这里按实测值补到弹窗内容底部。三键给 ~48dp、手势给 ~24dp，全程不写死。
 *
 * @param extra 额外的底部留白（内容自身需要的呼吸空间），会叠加在导航栏安全区之上。
 */
val LocalActivityNavBarInset = staticCompositionLocalOf { 0.dp }

/**
 * 统一的 ModalBottomSheet：底部安全区用 Activity 窗口的实测值，不再依赖
 * Dialog 窗口那份读不到的 insets。
 *
 * @param extra 导航栏安全区之外再叠加的底部留白，默认 16.dp。
 * @param fullyExpanded true = 打开时直接铺满内容高度（skipPartiallyExpanded），
 *        不再停在半屏等用户往上拖。用于「跳到第几周」这类要求默认全展示的面板。
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun DzxSheet(
    onDismiss: () -> Unit,
    extra: Dp = 16.dp,
    fullyExpanded: Boolean = false,
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    val c = LocalDzxColors.current
    val navInset = LocalActivityNavBarInset.current
    val sheetState = androidx.compose.material3.rememberModalBottomSheetState(
        skipPartiallyExpanded = fullyExpanded
    )

    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = c.card,
        contentColor = c.text,
        // 关掉 Dialog 窗口那份不可靠的 insets：改成由下面显式补 Activity 实测值。
        // 用 WindowInsets(0) 而不是 safeDrawing，避免与手动补的导航栏高度叠加成双份。
        contentWindowInsets = { androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0) }
    ) {
        androidx.compose.foundation.layout.Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = navInset + extra)
        ) {
            content()
        }
    }
}

