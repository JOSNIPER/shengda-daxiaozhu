package cc.ccwu.johan.daxiaozhu.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * 2.3.0 外校模式：课表 JSON 解析器。
 *
 * 输入：任意 AI（豆包/元宝/ChatGPT…）按《课表转换提示词-任意AI通用》输出的 JSON。
 * 设计原则：**解析宽容、校验严格** —— 字段名接受常见变体（LLM 输出不会完全一致），
 * 但每条课程必须通过(day/节次/周次)校验才能进课表，不过关的丢弃并计数，
 * 让导入预览能告诉用户「成功 N 条、跳过 M 条」。
 *
 * 规范见 docs/EXTERNAL-MODE-IMPORT-2026-12-04.md。
 */
object TimetableJson {

    data class Result(
        val profile: StudentProfile,
        val semesterName: String,
        val startDate: String,          // 空 = 用户导入时补填
        val startDateKnown: Boolean,    // JSON 里是否带了这个日期
        val totalWeeks: Int,
        val unitCount: Int,
        val customTimes: List<String>,  // "HH:mm~HH:mm"，index 0 = 第 1 节
        val periodsFromJson: Boolean,   // false = JSON 没给作息，App 按默认推算
        val courses: List<CourseItem>,
        val warnings: List<String>,
        val skipped: Int
    )

    /** 解析失败抛 IllegalArgumentException，message 直接给用户看。 */
    fun parse(raw: String): Result {
        val text = stripFences(raw)
        if (text.isBlank()) throw IllegalArgumentException("没有内容可解析，先把 AI 输出的 JSON 粘贴进来")
        val o = try {
            // 取第一个 { 到最后一个 }，容忍 AI 在 JSON 前后多说一句话
            val s = text.indexOf('{')
            val e = text.lastIndexOf('}')
            if (s < 0 || e <= s) throw Exception()
            JSONObject(text.substring(s, e + 1))
        } catch (_: Throwable) {
            throw IllegalArgumentException("这不是有效的 JSON，请确认把 AI 输出的完整内容粘贴进来")
        }

        val warnings = mutableListOf<String>()
        var skipped = 0

        // type 宽容校验：不对就提示但不拒绝
        val type = o.optString("type", "")
        if (type.isNotBlank() && type != "daxiaozhu-timetable") {
            warnings.add("JSON 类型标记是「$type」，不是达小助标准格式，仍会尝试导入")
        }

        // ── profile ──
        val po = o.optJSONObject("profile") ?: JSONObject()
        val profile = StudentProfile(
            name = po.optString("name", "").trim(),
            studentId = po.optString("studentId", "").trim(),
            major = po.optString("major", "").trim(),
            className = po.optString("className", "").trim(),
            college = (po.optString("school", po.optString("college", ""))).trim()
        )

        // ── semester ──
        val so = o.optJSONObject("semester") ?: JSONObject()
        val semesterName = so.optString("name", "").trim()
        val startDateRaw = so.optString("startDate", "").trim()
        val startDateOk = startDateRaw.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) && runCatching {
            ScheduleUtils.parseYmd(startDateRaw)
        }.isSuccess
        if (so.has("startDate") && !startDateOk) {
            warnings.add("开学日期「$startDateRaw」格式不对（要 yyyy-MM-dd），导入时需要手动选")
        }
        val totalWeeks = (so.optInt("totalWeeks", 18)).coerceIn(1, 60)
        val unitCount = (so.optInt("unitCount", 10)).coerceIn(8, 14)

        // ── periods（作息）──
        var periodsFromJson = false
        val nodeTimes = mutableMapOf<Int, Pair<String, String>>() // node(1起) -> (start,end)
        o.optJSONArray("periods")?.let { pArr ->
            for (i in 0 until pArr.length()) {
                val p = pArr.optJSONObject(i) ?: continue
                val node = p.optInt("node", p.optInt("period", 0))
                val st = normalizeHm(p.optString("start", ""))
                val en = normalizeHm(p.optString("end", ""))
                if (node >= 1 && st != null && en != null && ScheduleUtils.toMin(st)!! < ScheduleUtils.toMin(en)!!) {
                    nodeTimes[node] = st to en
                }
            }
        }
        // 覆盖最深节次不足 unitCount 时，用课表最大节次兜底
        val maxNodeUsed = nodeTimes.keys.maxOrNull()
        if (nodeTimes.isNotEmpty() && maxNodeUsed != null && maxNodeUsed < unitCount) {
            warnings.add("作息表只给到第 $maxNodeUsed 节，比设置的一天节数（$unitCount）少")
        }
        val customTimes: List<String>
        if (nodeTimes.isEmpty()) {
            periodsFromJson = false
            // 提示词规则 4 的承诺：没有时间就按「第1节08:00、每节45分钟、课间10分钟」推算，
            // 不能直接回退升达内置作息（外校时间对不上）
            customTimes = defaultCustomTimes(unitCount)
            warnings.add("AI 没识别到每节课的上下课时间，已按通用作息推算（第1节08:00起、每节45分钟）；请在导入预览里核对")
        } else {
            periodsFromJson = true
            val top = maxOf(maxNodeUsed ?: 0, unitCount)
            val list = mutableListOf<String>()
            var last: Pair<String, String>? = null
            for (n in 1..top) {
                val cur = nodeTimes[n] ?: last ?: nodeTimes.values.firstOrNull() ?: ("" to "")
                last = cur
                list.add("${cur.first}~${cur.second}")
            }
            customTimes = list
        }

        // ── courses ──
        val cArr = o.optJSONArray("courses")
        if (cArr == null || cArr.length() == 0) {
            throw IllegalArgumentException("JSON 里没有 courses 课程数据，检查 AI 是否输出了 courses 数组")
        }
        val courses = mutableListOf<CourseItem>()
        for (i in 0 until cArr.length()) {
            val co = cArr.optJSONObject(i)
            if (co == null) { skipped++; continue }
            val name = (co.optString("name", co.optString("courseName", ""))).trim()
            if (name.isBlank()) { skipped++; warnings.add("第 ${i + 1} 条课程没有名字，已跳过"); continue }
            val day = parseDay(co)
            if (day == null) { skipped++; warnings.add("「$name」的星期看不懂，已跳过"); continue }
            val startNode = co.optInt("startNode", co.optInt("startPeriod", 0))
            val endNode = co.optInt("endNode", co.optInt("endPeriod", startNode))
            if (startNode < 1 || endNode < startNode || endNode > 20) {
                skipped++; warnings.add("「$name」的节次（$startNode-$endNode）不对，已跳过"); continue
            }
            val weeks = parseWeeks(co)
            if (weeks.isEmpty()) { skipped++; warnings.add("「$name」没有可用的周次，已跳过"); continue }
            val slots = (startNode..endNode).map { p -> CourseSlot(day - 1, p - 1) }
            courses.add(
                CourseItem(
                    code = "EXT${i + 1}",
                    name = name,
                    teacher = co.optString("teacher", "").trim(),
                    room = (co.optString("room", co.optString("location", ""))).trim(),
                    weeks = weeks,
                    slots = slots
                )
            )
        }
        if (courses.isEmpty()) {
            throw IllegalArgumentException("所有课程条目都没通过校验（共跳过 $skipped 条），检查 AI 输出内容")
        }

        return Result(
            profile = profile,
            semesterName = semesterName,
            startDate = if (startDateOk) startDateRaw else "",
            startDateKnown = startDateOk,
            totalWeeks = totalWeeks,
            unitCount = unitCount,
            customTimes = customTimes,
            periodsFromJson = periodsFromJson,
            courses = courses,
            warnings = warnings.distinct(),
            skipped = skipped
        )
    }

    /** 去掉 LLM 常见的 markdown 代码围栏。 */
    private fun stripFences(raw: String): String {
        var t = raw.trim()
        if (t.startsWith("```")) {
            t = t.removePrefix("```json").removePrefix("```JSON").removePrefix("```")
            val endFence = t.lastIndexOf("```")
            if (endFence >= 0) t = t.substring(0, endFence)
        }
        return t.trim()
    }

    /** "8:05" / "08：05" → "08:05"；不合法返回 null。 */
    private fun normalizeHm(s: String): String? {
        val t = s.trim().replace("：", ":").replace("．", ":")
        val m = Regex("^(\\d{1,2}):(\\d{1,2})$").find(t) ?: return null
        val h = m.groupValues[1].toIntOrNull() ?: return null
        val min = m.groupValues[2].toIntOrNull() ?: return null
        if (h !in 0..23 || min !in 0..59) return null
        return "%02d:%02d".format(h, min)
    }

    /** day：接受 1~7 数字，也接受「周一/星期一/周一第3节/Mon…」这类字符串。 */
    private fun parseDay(o: JSONObject): Int? {
        val raw = when {
            o.has("day") -> o.optString("day")
            o.has("weekDay") -> o.optString("weekDay")
            o.has("weekday") -> o.optString("weekday")
            else -> ""
        }.trim()
        if (raw.isEmpty()) return null
        raw.toIntOrNull()?.let { return if (it in 1..7) it else null }
        val cn = listOf("一", "二", "三", "四", "五", "六", "日", "天")
        val idx = cn.indexOfFirst { raw.contains(it) }
        if (idx >= 0) return idx + 1
        val en = listOf("mon", "tue", "wed", "thu", "fri", "sat", "sun")
        val e = en.indexOfFirst { raw.lowercase().startsWith(it) }
        return if (e >= 0) e + 1 else null
    }

    /**
     * 周次：`weeks` 数组优先（支持 [1,2,"3-5",6] 混合写法），
     * 否则 weekStart/weekEnd/weekType（0 每周 / 1 单周 / 2 双周）。
     */
    private fun parseWeeks(o: JSONObject): List<Int> {
        val out = linkedSetOf<Int>()
        o.optJSONArray("weeks")?.let { wArr ->
            for (i in 0 until wArr.length()) {
                val v = wArr.opt(i) ?: continue
                when (v) {
                    is Int -> if (v in 1..60) out.add(v)
                    is Long -> if (v in 1..60) out.add(v.toInt())
                    else -> {
                        val s = v.toString().trim()
                        val r = Regex("^(\\d{1,2})\\s*[-–~]\\s*(\\d{1,2})$").find(s)
                        if (r != null) {
                            val a = r.groupValues[1].toIntOrNull() ?: continue
                            val b = r.groupValues[2].toIntOrNull() ?: continue
                            if (a in 1..60 && b in a..60) (a..b).forEach { out.add(it) }
                        } else {
                            s.toIntOrNull()?.let { if (it in 1..60) out.add(it) }
                        }
                    }
                }
            }
        }
        if (out.isEmpty()) {
            val a = o.optInt("weekStart", 0)
            val b = o.optInt("weekEnd", o.optInt("startWeek", 0))
            val type = o.optInt("weekType", 0)
            if (a in 1..60 && b in a..60) {
                for (w in a..b) {
                    when (type) {
                        1 -> if (w % 2 == 1) out.add(w)
                        2 -> if (w % 2 == 0) out.add(w)
                        else -> out.add(w)
                    }
                }
            }
        }
        // 兼容 wakeup_schedule.json 风格的 startWeek/endWeek + type
        if (out.isEmpty()) {
            val a = o.optInt("startWeek", 0)
            val b = o.optInt("endWeek", 0)
            val type = o.optInt("type", 0)
            if (a in 1..60 && b in a..60) {
                for (w in a..b) {
                    when (type) {
                        1 -> if (w % 2 == 1) out.add(w)
                        2 -> if (w % 2 == 0) out.add(w)
                        else -> out.add(w)
                    }
                }
            }
        }
        return out.sorted()
    }

    /** 通用作息推算：第 1 节 08:00 起，每节 45 分钟，课间 10 分钟。 */
    fun defaultCustomTimes(unitCount: Int): List<String> {
        val list = mutableListOf<String>()
        var cur = 8 * 60
        repeat(unitCount.coerceAtLeast(1)) {
            val end = cur + 45
            list.add("%02d:%02d~%02d:%02d".format(cur / 60, cur % 60, end / 60, end % 60))
            cur = end + 10
        }
        return list
    }
}
