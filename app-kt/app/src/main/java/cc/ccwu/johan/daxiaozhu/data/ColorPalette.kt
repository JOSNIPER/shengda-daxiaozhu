package cc.ccwu.johan.daxiaozhu.data

import androidx.compose.ui.graphics.Color

/**
 * 课程配色池与十六进制色值解析（2.2.30 分层解耦：从 ui.theme 移入 data）。
 *
 * data / MainState 生成默认课程颜色时不再反向依赖 ui.theme；
 * ui 层仍可直接调用 parseHexColor 渲染课程色块。
 */
val MACARON_HEX = listOf(
    "#f8d1c5", "#f5c9df", "#efc2a3", "#f7de97", "#e0f5ac",
    "#ace2e9", "#e3c7f9", "#c1fcd3", "#d2dcf4", "#f3b6b4"
)

val TEA_HEX = listOf(
    "#bebcd9", "#d1cfe4", "#b7c2b2", "#ccd4c8",
    "#d7c0b0", "#e2d0c3", "#b8c7d4", "#cbd6e0"
)

fun parseHexColor(hex: String, fallback: Color = Color(0xFFF8D1C5)): Color {
    return try {
        val clean = hex.trim().removePrefix("#")
        val value = clean.toLong(16)
        if (clean.length == 6) Color(0xFF000000L or value)
        else if (clean.length == 8) Color(value)
        else fallback
    } catch (_: Throwable) {
        fallback
    }
}
