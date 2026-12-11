package cc.ccwu.johan.daxiaozhu.ui.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cc.ccwu.johan.daxiaozhu.ui.theme.LocalBackdropEnabled
import cc.ccwu.johan.daxiaozhu.ui.theme.LocalDzxColors
import cc.ccwu.johan.daxiaozhu.ui.theme.LocalLiquidMotion
import cc.ccwu.johan.daxiaozhu.ui.theme.surfaceAlpha
import kotlin.math.abs

/**
 * 导航栏 / 分段栏共用的形态。
 *
 * - **FLOATING**（悬浮胶囊）：OriginOS 7 系统应用的做法。不贴左右边、不贴屏幕底，
 *   两侧留白、下方露背景，像「浮」在内容之上。
 * - **FLAT**（通栏贴底）：传统做法。贴满宽度、贴到屏幕底，稳定、给内容的净空更大。
 *
 * 🔧 2.2.2beta5：底部导航与页面内分段条共用滑块/动画，但样式来源已拆开：
 *   - 底部导航：跟随显示设置的「悬浮胶囊 / 平放底部」
 *   - 页面内分段条（顶部/中部/设置页调档条）：永远胶囊，高度按平放的 52dp
 * 不再让一个底部设置把全部分段条一起改掉。
 */
enum class BottomBarStyle { FLOATING, FLAT }

fun bottomBarStyleOf(id: String): BottomBarStyle =
    if (id == "flat") BottomBarStyle.FLAT else BottomBarStyle.FLOATING

/** 让页面内的分段栏也能读到用户选的底部导航形态。 */
val LocalBottomBarStyle = compositionLocalOf { BottomBarStyle.FLOATING }

/** 底部导航：只是把统一胶囊栏放到 Scaffold.bottomBar 的位置。 */
@Composable
fun DzxBottomBar(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    style: BottomBarStyle,
    modifier: Modifier = Modifier,
) {
    DzxPillBar(
        labels = labels,
        selectedIndex = selectedIndex,
        onSelect = onSelect,
        style = style,
        modifier = modifier,
        embedded = false
    )
}

/**
 * 统一胶囊栏。
 *
 * @param embedded true = 放在页面内容里（顶部/中部动态分类栏）；
 *                 false = 放在屏幕底部（Scaffold.bottomBar）。
 *                 两者只差外层留白和分隔线，滑块与配色完全共用。
 */
@Composable
fun DzxPillBar(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    style: BottomBarStyle,
    modifier: Modifier = Modifier,
    embedded: Boolean = false,
    /** 页面内窄版胶囊：右侧定宽，供设置页「左标题 / 右选项」行使用。 */
    compact: Boolean = false,
    /**
     * 🔧 2.2.5：定宽胶囊。给「日/周」这类放在顶栏里的小控件用 ——
     * 不给值时仍铺满可用宽度（原有行为不变）。
     */
    fixedWidth: Dp? = null,
    /**
     * 🔧 2.2.5：非 null 时整条胶囊是一个按钮 —— 点任意格子都调它，
     * 不再「点哪格选哪格」。用于「日/周」这种只有两态的小控件。
     */
    onAnyClick: (() -> Unit)? = null,
) {
    val c = LocalDzxColors.current
    val glass = LocalBackdropEnabled.current
    val alpha = if (glass) surfaceAlpha(c.isDark) else 1f
    val fill = if (glass) c.card.copy(alpha = alpha) else c.card

    when {
        // 底部导航 · 悬浮胶囊：贴屏留白，58dp 高，46dp 滑块
        style == BottomBarStyle.FLOATING && !embedded -> {
            val barH = 58.dp
            val capsule = RoundedCornerShape(barH / 2)
            Box(
                modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(start = 40.dp, end = 40.dp, top = 8.dp, bottom = 12.dp)
            ) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(barH)
                        .shadow(
                            elevation = 12.dp,
                            shape = capsule,
                            ambientColor = Color.Black.copy(alpha = 0.10f),
                            spotColor = Color.Black.copy(alpha = 0.16f)
                        )
                        .clip(capsule)
                        .background(fill)
                        .border(
                            1.dp,
                            if (c.isDark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.78f),
                            capsule
                        )
                        .padding(6.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    BarContent(labels, selectedIndex, onSelect, maxWidth, 46.dp, 23.dp)
                }
            }
        }

        // 页面内分段条：一律胶囊，但高度按「平放」的 52dp 来，不跟底部导航模式走。
        // 这样显示设置里的调档条、顶部/中部动态栏永远是全圆角胶囊，
        // 底部导航设成「平放」也不会把它们拖成方条。
        embedded -> {
            val barH = if (compact) 46.dp else 52.dp
            val capsule = RoundedCornerShape(barH / 2)
            BoxWithConstraints(
                modifier = modifier
                    .then(if (fixedWidth != null) Modifier.width(fixedWidth) else Modifier.fillMaxWidth())
                    .height(barH)
                    .shadow(
                        elevation = if (compact) 6.dp else 8.dp,
                        shape = capsule,
                        ambientColor = Color.Black.copy(alpha = 0.08f),
                        spotColor = Color.Black.copy(alpha = 0.12f)
                    )
                    .clip(capsule)
                    .background(fill)
                    .border(
                        1.dp,
                        if (c.isDark) Color.White.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.78f),
                        capsule
                    )
                    .padding(5.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                if (compact) {
                    BarContent(labels, selectedIndex, onSelect, maxWidth, 36.dp, 18.dp, onAnyClick)
                } else {
                    BarContent(labels, selectedIndex, onSelect, maxWidth, 42.dp, 21.dp, onAnyClick)
                }
            }
        }

        // 底部导航 · 平放通栏：贴边、只有上下细线，贴屏才成立，保持不变。
        else -> {
            Column(
                modifier = modifier
                    .fillMaxWidth()
                    .background(fill)
                    .navigationBarsPadding()
            ) {
                HorizontalDivider(color = c.line, thickness = 0.5.dp)
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .padding(horizontal = 8.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    BarContent(labels, selectedIndex, onSelect, maxWidth, 42.dp, 21.dp)
                }
            }
        }
    }
}

/**
 * 滑块 + 文字层。trackWidth 由外层 BoxWithConstraints 量出来传进来，
 * 避免在自定义组件里再嵌套一层约束作用域。
 */
@Composable
private fun BarContent(
    labels: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    trackWidth: Dp,
    cellH: Dp,
    radius: Dp,
    /** 🔧 2.2.5：非 null 时整条胶囊是一个按钮，点任意格子都调它（用于「日/周」）。 */
    onAnyClick: (() -> Unit)? = null,
) {
    val c = LocalDzxColors.current
    val d = LocalDensity.current
    val motion = LocalLiquidMotion.current
    val count = labels.size.coerceAtLeast(1)
    val cellW: Dp = trackWidth / count

    val posAnim = remember { Animatable(0f) }
    LaunchedEffect(selectedIndex, cellW, motion) {
        val target = with(d) { cellW.toPx() } * selectedIndex
        if (motion) {
            posAnim.animateTo(
                targetValue = target,
                animationSpec = spring(dampingRatio = 0.72f, stiffness = 420f)
            )
        } else {
            // 动效关闭：直接跳到目标位置，不播放 spring，也不做速度形变
            posAnim.snapTo(target)
        }
    }

    // 经典液态：选中药丸按选项变化滑动，并根据动画速度轻微拉伸。
    Box(
        modifier = Modifier
            .graphicsLayer {
                translationX = posAnim.value
                val v = posAnim.velocity
                val stretch = if (motion) (abs(v) / 4200f).coerceIn(0f, 0.20f) else 0f
                scaleX = 1f + stretch
                scaleY = 1f - stretch * 0.28f
            }
            .width(cellW)
            .height(cellH)
            .padding(horizontal = 3.dp)
            .clip(RoundedCornerShape(radius))
            .background(
                if (c.isDark) Color.White.copy(alpha = 0.12f)
                else Color.Black.copy(alpha = 0.06f)
            )
    )

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        labels.forEachIndexed { idx, label ->
            val selected = idx == selectedIndex
            val txtColor by animateColorAsState(
                targetValue = if (selected) c.accent else c.sub,
                // 动效关闭时用 0ms，文字颜色也直接跳变
                animationSpec = if (motion) tween(220) else tween(0),
                label = "tabText"
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(cellH)
                    .clip(RoundedCornerShape(radius))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { if (onAnyClick != null) onAnyClick() else onSelect(idx) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    // 🔧 2.2.2beta2：统一为 15sp，与底部导航完全一致
                    fontSize = 15.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                    color = txtColor
                )
            }
        }
    }
}
