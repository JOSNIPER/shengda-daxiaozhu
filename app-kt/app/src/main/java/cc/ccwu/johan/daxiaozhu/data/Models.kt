package cc.ccwu.johan.daxiaozhu.data

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** 刷步历史：一次同步的结果（不含任何账号/个人信息，可明文落盘） */
data class StepRecord(
    val time: Long,          // 同步时间（毫秒）
    val steps: Int,          // 步数；失败时为 0
    val source: String,      // manual（手动/快捷）| auto（每日自动）
    val ok: Boolean,         // 是否成功
    val msg: String          // 结果或失败原因
)

data class CourseSlot(val day: Int, val period: Int)

data class CourseItem(
    val code: String,
    val name: String,
    val teacher: String,
    val room: String,
    val weeks: List<Int>,
    val slots: List<CourseSlot>
)

data class CustomCourse(
    val id: String,
    val name: String,
    val room: String = "",
    val teacher: String = "",
    val emoji: String = "",
    val colorHex: String = "#f8d1c5",
    val day: Int = 0,
    val periods: List<Int> = listOf(0),
    val weeks: List<Int> = listOf(1),
    val createdAt: Long = System.currentTimeMillis()
)

data class CustomEvent(
    val id: String,
    val name: String,
    val note: String = "",
    val emoji: String = "",
    val colorHex: String = "#ace2e9",
    val day: Int = 0,
    val periods: List<Int> = listOf(0),
    val week: Int = 1,
    val createdAt: Long = System.currentTimeMillis()
)

data class TodoNote(
    val id: String,
    val text: String,
    val done: Boolean = false,
    val ts: Long = System.currentTimeMillis()
)

data class CourseNote(
    val remind: String = "",
    val todos: List<TodoNote> = emptyList()
)

data class GradeItem(
    val term: String,
    val name: String,
    val code: String,
    val score: String,
    val gpa: String,
    val credit: String,
    val examType: String = "初修"
)

data class StudentProfile(
    val name: String = "体验同学",
    val studentId: String = "0000000000",
    val major: String = "示例专业",
    val className: String = "未登录（演示数据）",
    val college: String = "示例学院",
    val enrolledYear: Int = 2026
)

data class AppSettings(
    val semester: String = "2026-2027 学年 第一学期",
    val startDate: String = "2026-09-07",
    val totalWeeks: Int = 18,
    val unitCount: Int = 10,
    val fiveDay: Boolean = false,
    val viewMode: String = "week",        // week | day
    val schedMode: String = "auto",       // auto | standard | summer
    // true = 跟随系统字体大小（推荐）；false 才用下面三档固定值
    val fontFollowSystem: Boolean = true,
    val fontScale: String = "std",        // s | std | l
    val gridFontScale: String = "std",    // s | std | l
    val colorTheme: String = "macaron",   // macaron | tea
    // 亮暗模式：auto 跟随系统 | light 强制浅色 | dark 强制深色
    val themeMode: String = "auto",
    // 强调色（Accent/Primary）：brown | gray | blue | pink | purple | green
    val accentTheme: String = "brown",
    // 表面色（Surface，卡片/背景板）：warm | cool | gray | cream | rose | mint
    val surfaceTheme: String = "warm",
    // 背景色（Background）：pure | soft | warm | accent
    // 🔧 2.2.6：默认从 pure（纯白）改成 warm（#F3EFEA 米白）——
    //    对应「第 1 个方案·米白」，也是 0.1.8 FlClash 暖白体系原本的地面色。
    val bgTheme: String = "warm",
    // 主题套餐（一整套配色）：warm | cool | moss | sakura | ink | violet | custom
    val themePreset: String = "warm",
    // 底栏形态：floating 悬浮胶囊 | flat 通栏贴底
    val bottomBarStyle: String = "floating",
    // 液态动效：开 → 药丸滑块滑动动画；关 → 直接跳到目标，无动画
    val liquidMotion: Boolean = true,
    // 背景图（路线 B 玻璃材质的前提）：应用私有目录里的文件名，空 = 纯色背景
    val bgImageName: String = "",
    // 刷步数（Zepp Life）：账号明文存，密码用 CryptoUtil(AndroidKeyStore) 加密后存
    val zeppUser: String = "",
    val zeppPassEnc: String = "",
    // 「我的」页 ▶ 一键按钮用的固定值（和每日自动刷的值互不干扰，华米取当日较高值）
    val quickSteps: Int = 8011,
    // 每日自动刷用的步数值
    val dailySteps: Int = 8011,
    // 自动刷时间段："HH:mm"~"HH:mm"；起止相同 = 固定时刻刷，区间 = 随机时刻刷
    val stepDailyStart: String = "06:30",
    val stepDailyEnd: String = "07:10",
    // 上次实际刷成功的值（展示用）
    val lastSteps: Int = 8011,
    val stepAutoDaily: Boolean = false,
    // 🔧 2.3.0 外校模式：课表由「AI 转 JSON → 导入」而来，不走本校教务。
    //    开启后隐藏刷步数/成绩/教务入口，学习页只留学习通。
    val externalMode: Boolean = false,
    // 外校自定义作息（index 0 = 第 1 节），每项 "HH:mm~HH:mm"；空 = 用内置作息
    val customTimes: List<String> = emptyList(),
    val classNotify: Boolean = false,
    /** 课前提醒提前量（分钟），默认 15；设置页可切 5/10/15/20/30 */
    val classNotifyMinutes: Int = 15,
    val hiddenCodes: Set<String> = emptySet(),
    val courseColors: Map<String, String> = emptyMap(),
    val autoColors: Map<String, String> = emptyMap()
)

data class AlarmEntry(
    val id: Int,
    val triggerAtMs: Long,
    val title: String,
    val body: String
)

object ScheduleUtils {
    val DAY_CN = listOf("一", "二", "三", "四", "五", "六", "日")

    val STANDARD_TIMES = listOf(
        "08:10" to "08:55", "09:05" to "09:50",
        "10:20" to "11:05", "11:15" to "12:00",
        "14:10" to "14:55", "15:05" to "15:50",
        "16:20" to "17:05", "17:15" to "18:00",
        "19:00" to "19:45", "19:55" to "20:40"
    )

    /* 🔴 教务处文件原件（旧版 app.js:56-62）：夏令下午四节比标准作息整体后移，
       曾被抄成 14:30/15:25/16:30/17:25，导致横幅与闹钟提前 10~20 分钟。
       改这里必须同步改 CoreParserAndCryptoTest 的 timesFor 断言。 */
    val SUMMER_TIMES = listOf(
        "08:10" to "08:55", "09:05" to "09:50",
        "10:20" to "11:05", "11:15" to "12:00",
        "14:40" to "15:25", "15:35" to "16:20",
        "16:50" to "17:35", "17:45" to "18:30",
        "19:30" to "20:15", "20:25" to "21:10"
    )

    fun timesFor(schedMode: String, date: Calendar = Calendar.getInstance()): List<Pair<String, String>> {
        return when (schedMode) {
            "standard" -> STANDARD_TIMES
            "summer" -> SUMMER_TIMES
            else -> {
                val m = date.get(Calendar.MONTH) + 1
                if (m in 5..9) SUMMER_TIMES else STANDARD_TIMES
            }
        }
    }

    /** 外校专用：customTimes 非空且合法时优先用导入/自定义的作息，否则回退内置作息。 */
    fun timesForExt(s: AppSettings, date: Calendar = Calendar.getInstance()): List<Pair<String, String>> {
        // ext 版只有一个作息来源：customTimes（首启给默认模板，导入/自定义后覆盖）
        if ((s.externalMode || EXT_EDITION) && s.customTimes.isNotEmpty()) {
            val parsed = s.customTimes.mapNotNull { st ->
                val parts = st.split("~")
                if (parts.size == 2 && toMin(parts[0]) != null && toMin(parts[1]) != null) {
                    parts[0].trim() to parts[1].trim()
                } else null
            }
            if (parsed.isNotEmpty()) return parsed
        }
        return timesFor(s.schedMode, date)
    }

    fun toMin(hhmm: String): Int? {
        val parts = hhmm.trim().split(":")
        if (parts.size != 2) return null
        val h = parts[0].toIntOrNull() ?: return null
        val m = parts[1].toIntOrNull() ?: return null
        return h * 60 + m
    }

    /** 间隔 >= 50 分钟的节次为午别分隔线起始（上午/下午/晚上） */
    fun blockStarts(tt: List<Pair<String, String>>, units: Int): Set<Int> {
        val out = mutableSetOf<Int>()
        for (p in 1 until minOf(units, tt.size)) {
            val prevEnd = toMin(tt[p - 1].second) ?: continue
            val curStart = toMin(tt[p].first) ?: continue
            if (curStart - prevEnd >= 50) out.add(p)
        }
        return out
    }

    fun parseYmd(ymd: String): Calendar {
        val cal = Calendar.getInstance()
        try {
            val parts = ymd.trim().split("-")
            if (parts.size == 3) {
                cal.set(parts[0].toInt(), parts[1].toInt() - 1, parts[2].toInt(), 0, 0, 0)
                cal.set(Calendar.MILLISECOND, 0)
                return cal
            }
        } catch (_: Throwable) {}
        cal.set(2026, Calendar.SEPTEMBER, 7, 0, 0, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal
    }

    fun todayZero(): Calendar {
        return Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
    }

    fun addDays(base: Calendar, days: Int): Calendar {
        return (base.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, days) }
    }

    fun weekOf(date: Calendar, startYmd: String): Int {
        val s = parseYmd(startYmd)
        val diffDays = ((date.timeInMillis - s.timeInMillis) / 86400000L).toInt()
        return kotlin.math.floor(diffDays / 7.0).toInt() + 1
    }

    fun formatMd(cal: Calendar): String {
        return SimpleDateFormat("M.dd", Locale.CHINA).format(Date(cal.timeInMillis))
    }

    fun formatYmd(cal: Calendar): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(Date(cal.timeInMillis))
    }

    fun weeksText(weeks: List<Int>): String {
        if (weeks.isEmpty()) return "—"
        val a = weeks.distinct().sorted()
        val parts = mutableListOf<String>()
        var s = a[0]
        var p = a[0]
        for (i in 1 until a.size) {
            if (a[i] == p + 1) { p = a[i]; continue }
            parts.add(if (s == p) "$s" else "$s-$p")
            s = a[i]; p = a[i]
        }
        parts.add(if (s == p) "$s" else "$s-$p")
        return parts.joinToString("、") + " 周"
    }

    fun periodsText(periods: List<Int>): String {
        if (periods.isEmpty()) return "—"
        val a = periods.distinct().sorted()
        val parts = mutableListOf<String>()
        var s = a[0]
        var p = a[0]
        for (i in 1 until a.size) {
            if (a[i] == p + 1) { p = a[i]; continue }
            parts.add(if (s == p) "第${s + 1}节" else "第${s + 1}-${p + 1}节")
            s = a[i]; p = a[i]
        }
        parts.add(if (s == p) "第${s + 1}节" else "第${s + 1}-${p + 1}节")
        return parts.joinToString("、")
    }
}
