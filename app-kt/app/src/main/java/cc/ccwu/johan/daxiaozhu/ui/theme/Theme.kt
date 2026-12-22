package cc.ccwu.johan.daxiaozhu.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

data class DzxPalette(
    val bg: Color,
    val card: Color,
    val fill: Color,
    val rowBg: Color,
    val text: Color,
    val sub: Color,
    val ter: Color,
    val line: Color,
    val lineStrong: Color,
    val accent: Color,
    val accentSoft: Color,
    val onAccent: Color,
    val danger: Color,
    val ok: Color,
    val warnBg: Color,
    val warnText: Color,
    val isDark: Boolean,
)

/**
 * 浅色基准调色板 —— FlClash 暖白体系（0.1.8 全局换色时的原值）。
 *
 * 🔧 2.2.6：全部对齐 0.1.8 原版（`app` 仓库提交 63817ae，色值抄自 FlClash 官网
 *    assets/style.css 的 :root，非截图采样）。之前 sub/ter/rowBg 几处偏浅偏灰，
 *    观感不够「简朴」，这次按原值校回。
 *
 * 原版对照：
 *   --bg #f3efea · --surface #fbf9f6 · --raise #e9e3dc
 *   --ink #262122 · --ink-2 #5c5354 · --ink-3 #72686a
 *   --accent #6b5059 · --primary-ink #fbf7f4
 */
val LightDzxPalette = DzxPalette(
    bg = Color(0xFFF3EFEA),        // 暖米白地面
    card = Color(0xFFFBF9F6),      // 暖白卡面
    fill = Color(0x0E262122),      // ≈ rgba(38,33,34,.055)
    rowBg = Color(0xFFEFE9E2),     // 卡内行块（官网 --raise 稍浅一档）
    text = Color(0xFF262122),
    sub = Color(0xFF5C5354),
    ter = Color(0xFF72686A),
    line = Color(0x1A262122),      // ≈ rgba(38,33,34,.10)
    lineStrong = Color(0x2E262122),// ≈ rgba(38,33,34,.18)
    accent = Color(0xFF6B5059),    // 暖褐主色
    accentSoft = Color(0x1A6B5059),// ≈ rgba(107,80,89,.10)
    onAccent = Color(0xFFFBF7F4),  // 官网 --primary-ink
    danger = Color(0xFFDC2626),
    ok = Color(0xFF16A34A),
    warnBg = Color(0xFFFEF3C7),
    warnText = Color(0xFF78350F),
    isDark = false,
)

/**
 * 深色基准调色板 —— FlClash 深色值（0.1.8 原值）。
 *
 * 原版对照：
 *   --bg #181617 · --surface #211e1f · --ink #ebe5e2
 *   --ink-2 #bdb3b2 · --ink-3 #978d8d · --accent #dcc3c8 · --primary-ink #33262a
 *
 * 之前 text 用 #F3EFEA（偏亮）、card 用 #221F20、sub 用 #B3AAAD（偏暗），
 * 这次全部校回原值 —— 暖黑底上的文字压到 #EBE5E2 才够「哑光」。
 */
val DarkDzxPalette = DzxPalette(
    bg = Color(0xFF181617),
    card = Color(0xFF211E1F),
    fill = Color(0x0FFFFFFF),      // ≈ rgba(255,255,255,.06)
    rowBg = Color(0x0FFFFFFF),     // ≈ rgba(255,255,255,.055)
    text = Color(0xFFEBE5E2),
    sub = Color(0xFFBDB3B2),
    ter = Color(0xFF978D8D),
    line = Color(0x1AFFFFFF),      // ≈ rgba(255,255,255,.10)
    lineStrong = Color(0x2EFFFFFF),// ≈ rgba(255,255,255,.18)
    accent = Color(0xFFDCC3C8),
    accentSoft = Color(0x22DCC3C8),
    onAccent = Color(0xFF33262A),  // 官网 --primary-ink
    danger = Color(0xFFF87171),
    ok = Color(0xFF4ADE80),
    warnBg = Color(0x26F59E0B),
    warnText = Color(0xFFFCD34D),
    isDark = true,
)

val LocalDzxColors = staticCompositionLocalOf { LightDzxPalette }

/**
 * 是否启用了背景图（路线 B 玻璃材质的前提）。
 * 页面根容器据此决定「铺不铺自己的底色」——有背景图时必须透明，
 * 否则不透明的底色会把背景图整个盖掉，玻璃也就没东西可透。
 */
val LocalBackdropEnabled = staticCompositionLocalOf { false }

/**
 * 主题色（accent）方案。
 *
 * 只换 accent 三件套（accent / accentSoft / onAccent），bg、card、文字这些中性色不动 ——
 * 这样切主题只是「换个主色」，整体明暗与对比度仍然稳定。
 *
 * 取值逻辑：浅色模式用「中低明度」的深色（当按钮底/文字都能用），
 * 深色模式用同色相「高明度」的浅色（在深底上够亮）。
 */
data class AccentScheme(
    val id: String,
    val label: String,
    val light: Long,
    val dark: Long,
)

val ACCENT_SCHEMES = listOf(
    AccentScheme("brown", "浅棕", 0xFF6B5059, 0xFFDCC3C8),
    AccentScheme("gray", "浅灰", 0xFF5B5A5E, 0xFFC9C7C5),
    AccentScheme("blue", "浅蓝", 0xFF3D6B8C, 0xFFA8CCE4),
    AccentScheme("pink", "浅粉", 0xFF9C5470, 0xFFF0C0D2),
    AccentScheme("purple", "浅紫", 0xFF6B5B95, 0xFFC9BCEC),
    AccentScheme("green", "浅绿", 0xFF4A7C5E, 0xFFA8D8B9),
)

fun accentSchemeOf(id: String): AccentScheme =
    ACCENT_SCHEMES.firstOrNull { it.id == id } ?: ACCENT_SCHEMES.first()

/**
 * 表面色（Surface）方案 —— 也就是「卡片 / 列表行 / 面板」的底色，
 * 用户视角就是「文字周围那块背景板」。
 *
 * 对应 Material Design 3 的 surface / surfaceContainer 角色：
 * 强调色（Primary/Accent）决定「按钮和选中态」，
 * 表面色（Surface）决定「承载内容的板子」，两者是独立通道，可以分别调。
 */
data class SurfaceScheme(
    val id: String,
    val label: String,
    val lightCard: Long,   // 浅色模式卡片底
    val lightRow: Long,    // 浅色模式列表行底（比卡片略深，形成层次）
    val darkCard: Long,
    val darkRow: Long,
)

val SURFACE_SCHEMES = listOf(
    // 🔧 2.2.6：warm（暖白）按 0.1.8 FlClash 原值校准 ——
    //    浅行 #efe9e2（官网 --raise 稍浅一档）、深卡 #211e1f、深行 rgba(255,255,255,.055)。
    //    这是「第 1 个方案·米白」的承载表面色。
    SurfaceScheme("warm", "暖白", 0xFFFBF9F6, 0xFFEFE9E2, 0xFF211E1F, 0x0FFFFFFF),
    // 纯白：最干净的底，卡片铺满 #FFFFFF，列表行略降一档保持层次
    SurfaceScheme("pure", "纯白", 0xFFFFFFFF, 0xFFF4F4F5, 0xFF1A1A1C, 0xFF242427),
    SurfaceScheme("cool", "冷白", 0xFFF8F9FB, 0xFFEEF0F3, 0xFF1E1F22, 0xFF272930),
    SurfaceScheme("gray", "灰白", 0xFFF5F5F6, 0xFFECECEE, 0xFF212121, 0xFF2A2A2A),
    SurfaceScheme("cream", "米白", 0xFFFBF7EF, 0xFFF1EBDD, 0xFF231F1A, 0xFF2D2820),
    SurfaceScheme("rose", "粉白", 0xFFFCF8FA, 0xFFF2EAEF, 0xFF221E20, 0xFF2C2529),
    SurfaceScheme("mint", "薄荷白", 0xFFF7FBF8, 0xFFEDF3EF, 0xFF1C211E, 0xFF242B27),
)

fun surfaceSchemeOf(id: String): SurfaceScheme =
    SURFACE_SCHEMES.firstOrNull { it.id == id } ?: SURFACE_SCHEMES.first()

/**
 * 背景色（Background）方案 —— 页面最底层 + 光斑氛围底的颜色来源。
 *
 * 这是独立于「表面色（卡片）」和「强调色（按钮）」的第三层：
 *   背景层 Background  → 页面底 + 光斑（就是这一组）
 *   表面层 Surface     → 卡片、面板
 *   强调层 Accent      → 按钮、选中态
 *
 * `glow` 为 null 表示「跟随强调色」——光斑取 accent 的同色系，
 * 这样换强调色时背景自然一起变，不会出现蓝按钮配棕背景。
 */
data class BgScheme(
    val id: String,
    val label: String,
    val lightBg: Long,
    val darkBg: Long,
    /** 光斑基准色；null = 跟随强调色。 */
    val lightGlow: Long?,
    val darkGlow: Long?,
)

val BG_SCHEMES = listOf(
    // 🔧 2.2.6：warm（米白）按 0.1.8 FlClash 原值校准 ——
    //    底 #f3efea（深色 #181617），光斑用原版的暖陶土 / 丁香 / 鼠尾草三色，
    //    不再走中性灰。这才是一整套「暖白体系」，底和光斑同源。
    BgScheme("warm", "米白", 0xFFF3EFEA, 0xFF181617, 0xFFCDAB95, 0xFF7B5F66),
    // 默认纯白：最干净，光斑用中性偏灰的浅色，不抢卡片的色
    BgScheme("pure", "纯白", 0xFFFFFFFF, 0xFF0F0F11, 0xFF8A8A93, 0xFF9A9AA3),
    BgScheme("soft", "浅白", 0xFFFAFAFB, 0xFF141416, 0xFF9C9CA4, 0xFFA8A8B0),
    // 跟随强调色：光斑和底色都从 accent 派生（原来的行为）
    BgScheme("accent", "跟随强调色", 0xFFF3EFEA, 0xFF181617, null, null),
    // 🔧 2.2.29：带色调的浅背景 —— 比对应套餐的卡片色略深一点点，
    //    让白色卡片自然「浮」出来（像米白那样看到轮廓），不靠描边。
    //    只用于浅色；深色沿用原来的 soft/pure 背景（深色卡本来就比底亮）。
    //    墨蓝卡 #F8F9FB → 底 #E9EDF2；苔绿卡 #F7FBF8 → 底 #EAF0EB；
    //    樱粉卡 #FCF8FA → 底 #F3EBEF；墨灰卡 #F5F5F6 → 底 #E9E9EC；
    //    紫夜卡 #FCF8FA → 底 #EDE8F2。
    BgScheme("cool-tint", "墨蓝底", 0xFFE9EDF2, 0xFF141416, 0xFF8FAFC9, 0xFF8FB3CC),
    BgScheme("mint-tint", "苔绿底", 0xFFEAF0EB, 0xFF141416, 0xFF9BC4AC, 0xFF9BC4AC),
    BgScheme("rose-tint", "樱粉底", 0xFFF3EBEF, 0xFF0F0F11, 0xFFD9A5B4, 0xFFD9A5B4),
    BgScheme("gray-tint", "墨灰底", 0xFFE9E9EC, 0xFF0F0F11, 0xFFA8A8AE, 0xFFA8A8AE),
    BgScheme("violet-tint", "紫夜底", 0xFFEDE8F2, 0xFF141416, 0xFFB3A2D4, 0xFFB3A2D4),
)

fun bgSchemeOf(id: String): BgScheme =
    BG_SCHEMES.firstOrNull { it.id == id } ?: BG_SCHEMES.first()

/**
 * 液态动效开关 —— 替代原来的「材质三档」。
 *
 * 原三档只改 alpha，在纯白背景下肉眼几乎无差别，已被用户要求删除。
 * 开 → 药丸滑块使用 spring 滑动与速度形变；关 → 直接 snap 到目标位置。
 */
val LocalLiquidMotion = staticCompositionLocalOf { true }

/** 固定表面透明度（经典液态）。 */
fun surfaceAlpha(dark: Boolean): Float = if (dark) 0.58f else 0.62f

/** 当前背景被解析出来的实际颜色：页面底色 + 光斑色。 */
data class ResolvedBg(val bg: Color, val glow: Color)

fun resolveBg(dark: Boolean, bgId: String, accent: Color): ResolvedBg {
    val s = bgSchemeOf(bgId)
    val bg = Color(if (dark) s.darkBg else s.lightBg)
    val glowBase = s.lightGlow?.let { Color(if (dark) s.darkGlow!! else it) } ?: accent
    return ResolvedBg(bg, glowBase)
}

/**
 * 按「强调色 + 表面色」生成当前调色板。
 *
 * 术语对照（Material 3）：
 *   accent   = Primary / Accent   强调色，按钮与选中态
 *   onAccent = OnPrimary          强调色上的文字
 *   card     = SurfaceContainer   表面色，卡片与面板
 *   rowBg    = SurfaceVariant     列表行，比表面略深一层
 *   bg       = Background         页面最底层
 *   line     = OutlineVariant     分割线与细边框
 */
/**
 * 主题套餐 —— 一整套配色（背景 + 表面 + 强调）打包成一个选项。
 *
 * 之前把三组色板平铺给用户，17 个色块，选择成本太高、还容易搭出难看的组合。
 * 现在默认只给套餐；想微调再进「高级自定义」，那时三个通道才拆开。
 */
data class ThemePreset(
    val id: String,
    val label: String,
    val bgId: String,
    val surfaceId: String,
    val accentId: String,
    val light: Long,
    val dark: Long,
)

val THEME_PRESETS = listOf(
    // 🔧 2.2.6：第 1 个改成「米白」—— 0.1.8 的 FlClash 暖白体系原版。
    //    底色从 pure（纯白）改成 warm（#F3EFEA 米白），这才是「简朴的米白」。
    //    之前叫「暖棕」但底是纯白，所以看起来偏浅、不够米白。
    ThemePreset("warm", "米白", "warm", "warm", "brown", 0xFF6B5059, 0xFFDCC3C8),
    // 🔧 2.2.29：bgId 换成对应的 *-tint 背景，浅色下卡片轮廓可见（原来用 soft/pure 太接近卡片色）
    ThemePreset("cool", "墨蓝", "cool-tint", "cool", "blue", 0xFF2F5D7C, 0xFF8FB3CC),
    ThemePreset("moss", "苔绿", "mint-tint", "mint", "green", 0xFF3F6B52, 0xFF9BC4AC),
    ThemePreset("sakura", "樱粉", "rose-tint", "rose", "pink", 0xFF9C5468, 0xFFD9A5B4),
    ThemePreset("ink", "墨灰", "gray-tint", "gray", "gray", 0xFF4A4A4E, 0xFFA8A8AE),
    ThemePreset("violet", "紫夜", "violet-tint", "rose", "purple", 0xFF5E4A87, 0xFFB3A2D4),
)

fun themePresetOf(id: String): ThemePreset? = THEME_PRESETS.firstOrNull { it.id == id }

fun dzxPalette(
    dark: Boolean,
    accentId: String,
    surfaceId: String = "warm",
    bgId: String = "pure",
): DzxPalette {
    val scheme = accentSchemeOf(accentId)
    val surf = surfaceSchemeOf(surfaceId)
    val base = if (dark) DarkDzxPalette else LightDzxPalette
    val accent = Color(if (dark) scheme.dark else scheme.light)
    val resolvedBg = resolveBg(dark, bgId, accent)
    return base.copy(
        bg = resolvedBg.bg,
        card = Color(if (dark) surf.darkCard else surf.lightCard),
        rowBg = Color(if (dark) surf.darkRow else surf.lightRow),
        accent = accent,
        // 浅色 10% / 深色 13%，用来做选中底色（DzxChip / DzxOptionCell / 高亮列）
        accentSoft = accent.copy(alpha = if (dark) 0.13f else 0.10f),
        // 🔧 2.2.6：0.1.8 FlClash 原值 —— 浅 #fbf7f4 / 深 #33262a。
        //    深色下强调色是浅粉 #dcc3c8，onAccent 必须配深墨才看得见。
        onAccent = Color(if (dark) 0xFF33262A else 0xFFFBF7F4),
    )
}

/**
 * 暗色模式下给课程块「压一层灰」。
 *
 * 马卡龙色是给浅色底设计的浅色块，直接放在 #181617 深背景上会发亮、刺眼
 * （用户朋友 2026-12-02 实测截图反馈「不适配暗色模式」）。
 * 这里把原色与深灰混合：保留色相（还能区分课程），但整体压暗到中等明度，
 * 深色文字依然可读，视觉上不再抢眼。
 */
fun Color.mutedOnDark(): Color = Color(
    red = red * 0.62f + 0.10f,
    green = green * 0.60f + 0.095f,
    blue = blue * 0.58f + 0.09f,
    alpha = alpha
)

@Composable
fun DaXiaoZhuTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    accentId: String = "brown",
    surfaceId: String = "warm",
    bgId: String = "pure",
    fontFollowSystem: Boolean = true,
    fontScale: String = "std",
    content: @Composable () -> Unit
) {
    val dzx = dzxPalette(darkTheme, accentId, surfaceId, bgId)
    val m3 = if (darkTheme) {
        darkColorScheme(
            primary = dzx.accent,
            onPrimary = dzx.onAccent,
            background = dzx.bg,
            surface = dzx.card,
            onBackground = dzx.text,
            onSurface = dzx.text,
            error = dzx.danger,
        )
    } else {
        lightColorScheme(
            primary = dzx.accent,
            onPrimary = dzx.onAccent,
            background = dzx.bg,
            surface = dzx.card,
            onBackground = dzx.text,
            onSurface = dzx.text,
            error = dzx.danger,
        )
    }

    CompositionLocalProvider(LocalDzxColors provides dzx) {
        // 字体：默认**跟随系统**（Compose 的 sp 本来就会按系统字体缩放）。
        // 只有用户明确关掉"跟随系统"时，才用固定三档覆盖 fontScale。
        // 覆盖是整个 App 生效的：不做这层的话 sp 仍会乘系统缩放，档位就失真了。
        if (fontFollowSystem) {
            MaterialTheme(colorScheme = m3, content = content)
        } else {
            val base = LocalDensity.current
            val fixed = when (fontScale) {
                "s" -> 0.86f
                "l" -> 1.20f
                else -> 1.00f
            }
            CompositionLocalProvider(
                LocalDensity provides Density(base.density, fixed)
            ) {
                MaterialTheme(colorScheme = m3, content = content)
            }
        }
    }
}
