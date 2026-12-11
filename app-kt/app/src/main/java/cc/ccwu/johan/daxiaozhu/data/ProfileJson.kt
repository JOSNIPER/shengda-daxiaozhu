package cc.ccwu.johan.daxiaozhu.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * 🔧 全量档案 JSON（路线 B：JSON 是内部存储的实时派生视图）。
 *
 * 设计见 docs/PROFILE-JSON-DESIGN-2026-12-04.md。要点：
 * - 一份 JSON 包含：个人信息、学期与作息、课表（含每门课的待办/提醒）、
 *   自定义课程/日程、课程颜色、隐藏列表 —— 课表信息和待办信息放一起。
 * - 导出 = 从内部数据实时推导，改名字/加待办/改作息后导出的 JSON 立刻是新值。
 * - 导入分两档：「仅导入课表」（AI 生成的，只覆盖课表相关部分）/
 *   「全量恢复」（换机复制粘贴的完整档案，整体覆盖）。
 * - 安全红线：档案里永远不包含任何账号密码凭据。
 *
 * 兼容三种输入：v2 档案（type=daxiaozhu-profile）、v1 课表（type=daxiaozhu-timetable，
 * 即 TimetableJson 的输出）、旧备份格式（顶层 customCourses/customEvents/courseNotes）。
 */
object ProfileJson {

    const val TYPE = "daxiaozhu-profile"

    data class Parsed(
        val isFullDocument: Boolean,            // type == daxiaozhu-profile（或旧备份全量格式）
        val profile: StudentProfile?,           // null = JSON 没给
        val semesterName: String?,
        val startDate: String?,                 // null = 没给或格式不对
        val totalWeeks: Int?,
        val unitCount: Int?,
        val customTimes: List<String>?,         // "HH:mm~HH:mm"，index 0 = 第 1 节
        val courses: List<CourseItem>?,         // 仅课表部分
        val courseNotes: Map<String, CourseNote>?, // 每门课的待办/提醒（按课名挂）
        val customCourses: List<CustomCourse>?,
        val customEvents: List<CustomEvent>?,
        val hiddenCodes: Set<String>?,
        val courseColors: Map<String, String>?,
        val warnings: List<String>
    ) {
        val hasTimetable: Boolean get() = courses != null && courses.isNotEmpty()
        val hasFullCustom: Boolean get() = customCourses != null || customEvents != null
    }

    /** ⚠️ 导出禁止包含 zeppUser/zeppPassEnc/jw/cx 等任何凭据字段。 */
    fun export(
        profile: StudentProfile,
        settings: AppSettings,
        courses: List<CourseItem>,
        courseNotes: Map<String, CourseNote>,
        customCourses: List<CustomCourse>,
        customEvents: List<CustomEvent>
    ): String {
        val root = JSONObject()
        root.put("version", 2)
        root.put("type", TYPE)

        root.put("profile", JSONObject().apply {
            put("name", profile.name)
            put("school", profile.college)
            put("studentId", profile.studentId)
            put("major", profile.major)
            put("className", profile.className)
        })

        root.put("semester", JSONObject().apply {
            put("name", settings.semester)
            put("startDate", settings.startDate)
            put("totalWeeks", settings.totalWeeks)
            put("unitCount", settings.unitCount)
        })

        // 作息：导出当前实际生效的那套（外校=导入/自定义的，本校=标准/夏令）
        val tt = ScheduleUtils.timesForExt(settings)
        root.put("periods", JSONArray().apply {
            tt.forEachIndexed { i, p ->
                put(JSONObject().put("node", i + 1).put("start", p.first).put("end", p.second))
            }
        })

        // 课程：一条 CourseItem 可能跨天多时段，按「天 + 连续节」拆成多条课表条目，
        // 待办/提醒按课名挂到每条上
        root.put("courses", JSONArray().apply {
            courses.forEach { c ->
                val note = courseNotes[c.name.trim()] ?: CourseNote()
                val byDay = c.slots.groupBy { it.day }.toSortedMap()
                byDay.forEach { (day, slots) ->
                    // 连续节合并区间
                    val periods = slots.map { it.period }.distinct().sorted()
                    val ranges = mutableListOf<IntRange>()
                    var s = periods.first()
                    var prev = s
                    for (p in periods.drop(1)) {
                        if (p != prev + 1) { ranges.add(s..prev); s = p }
                        prev = p
                    }
                    ranges.add(s..prev)
                    ranges.forEach { r ->
                        put(JSONObject().apply {
                            put("name", c.name)
                            put("teacher", c.teacher)
                            put("room", c.room)
                            put("code", c.code)
                            put("day", day + 1)
                            put("startNode", r.first + 1)
                            put("endNode", r.last + 1)
                            put("weeks", JSONArray(c.weeks))
                            if (note.todos.isNotEmpty()) {
                                put("todos", JSONArray().apply {
                                    note.todos.forEach { t ->
                                        put(JSONObject().put("text", t.text).put("done", t.done))
                                    }
                                })
                            }
                            if (note.remind.isNotBlank()) put("remind", note.remind)
                        })
                    }
                }
            }
        })

        root.put("customItems", JSONArray().apply {
            customCourses.forEach { cc ->
                put(JSONObject().apply {
                    put("kind", "course")
                    put("name", cc.name)
                    put("emoji", cc.emoji)
                    put("color", cc.colorHex)
                    put("room", cc.room)
                    put("teacher", cc.teacher)
                    put("day", cc.day + 1)
                    put("periods", JSONArray(cc.periods.map { it + 1 }))
                    put("weeks", JSONArray(cc.weeks))
                })
            }
            customEvents.forEach { ce ->
                put(JSONObject().apply {
                    put("kind", "event")
                    put("name", ce.name)
                    put("emoji", ce.emoji)
                    put("color", ce.colorHex)
                    put("note", ce.note)
                    put("day", ce.day + 1)
                    put("periods", JSONArray(ce.periods.map { it + 1 }))
                    put("week", ce.week)
                })
            }
        })

        root.put("preferences", JSONObject().apply {
            put("hiddenCourses", JSONArray(settings.hiddenCodes.toList()))
            put("courseColors", JSONObject(settings.courseColors))
            put("schedMode", settings.schedMode)
        })

        return root.toString(2)
    }

    /** 解析失败抛 IllegalArgumentException，message 直接给用户看。 */
    fun parse(raw: String): Parsed {
        val text = stripFences(raw)
        if (text.isBlank()) throw IllegalArgumentException("没有内容可解析，先粘贴档案 JSON")
        val o = try {
            val s = text.indexOf('{')
            val e = text.lastIndexOf('}')
            if (s < 0 || e <= s) throw Exception()
            JSONObject(text.substring(s, e + 1))
        } catch (_: Throwable) {
            throw IllegalArgumentException("这不是有效的 JSON，请确认粘贴完整内容")
        }

        val warnings = mutableListOf<String>()
        val type = o.optString("type", "")
        val isProfileDoc = type == TYPE
        // 旧备份格式：没有 type，但顶层带 customCourses/customEvents/courseNotes
        val isLegacyBackup = !isProfileDoc && type != "daxiaozhu-timetable" &&
            (o.has("customCourses") || o.has("customEvents") || o.has("courseNotes"))

        // ── profile ──
        var profile: StudentProfile? = null
        o.optJSONObject("profile")?.let { po ->
            val name = po.optString("name", "").trim()
            val cls = po.optString("className", "").trim()
            if (name.isNotBlank() || cls.isNotBlank()) {
                profile = StudentProfile(
                    name = name,
                    studentId = po.optString("studentId", "").trim(),
                    major = po.optString("major", "").trim(),
                    className = cls,
                    college = po.optString("school", po.optString("college", "")).trim()
                )
            }
        }

        // ── semester ──
        var semName: String? = null
        var startDate: String? = null
        var totalWeeks: Int? = null
        var unitCount: Int? = null
        o.optJSONObject("semester")?.let { so ->
            semName = so.optString("name", "").trim().ifBlank { null }
            val sd = so.optString("startDate", "").trim()
            if (sd.isNotBlank()) {
                startDate = if (sd.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) sd else null
                if (startDate == null) warnings.add("开学日期「$sd」格式不对（要 yyyy-MM-dd），已忽略，请在学期设置里补")
            }
            totalWeeks = so.optInt("totalWeeks", 0).takeIf { it in 1..60 }
            unitCount = so.optInt("unitCount", 0).takeIf { it in 8..14 }
        }

        // ── periods（作息）──
        var customTimes: List<String>? = null
        o.optJSONArray("periods")?.let { pArr ->
            if (pArr.length() > 0) {
                val map = sortedMapOf<Int, Pair<String, String>>()
                for (i in 0 until pArr.length()) {
                    val p = pArr.optJSONObject(i) ?: continue
                    val node = p.optInt("node", p.optInt("period", 0))
                    val st = normalizeHm(p.optString("start", ""))
                    val en = normalizeHm(p.optString("end", ""))
                    if (node in 1..20 && st != null && en != null &&
                        ScheduleUtils.toMin(st)!! < ScheduleUtils.toMin(en)!!
                    ) map[node] = st to en
                }
                if (map.isNotEmpty()) {
                    val top = maxOf(map.lastKey(), unitCount ?: 0)
                    val list = mutableListOf<String>()
                    var last: Pair<String, String>? = null
                    for (n in 1..top) {
                        val cur = map[n] ?: last ?: map.values.first()
                        last = cur
                        list.add("${cur.first}~${cur.second}")
                    }
                    customTimes = list
                }
            }
        }

        // ── courses（+ 挂在课上的待办/提醒）──
        var courses: List<CourseItem>? = null
        var notes: Map<String, CourseNote>? = null
        o.optJSONArray("courses")?.let { cArr ->
            if (cArr.length() > 0) {
                val out = mutableListOf<CourseItem>()
                val noteMap = mutableMapOf<String, CourseNote>()
                var skipped = 0
                for (i in 0 until cArr.length()) {
                    val co = cArr.optJSONObject(i)
                    if (co == null) { skipped++; continue }
                    val name = co.optString("name", co.optString("courseName", "")).trim()
                    if (name.isBlank()) { skipped++; continue }
                    val day = parseDay(co)
                    if (day == null) { skipped++; continue }
                    val startNode = co.optInt("startNode", co.optInt("startPeriod", 0))
                    val endNode = co.optInt("endNode", co.optInt("endPeriod", startNode))
                    if (startNode < 1 || endNode < startNode || endNode > 20) { skipped++; continue }
                    val weeks = parseWeeks(co)
                    if (weeks.isEmpty()) { skipped++; continue }
                    out.add(
                        CourseItem(
                            code = co.optString("code", "").ifBlank { "P${i + 1}" },
                            name = name,
                            teacher = co.optString("teacher", "").trim(),
                            room = co.optString("room", co.optString("location", "")).trim(),
                            weeks = weeks,
                            slots = (startNode..endNode).map { p -> CourseSlot(day - 1, p - 1) }
                        )
                    )
                    // 待办/提醒按课名收集（同一门课多条条目共享一份待办）
                    val todos = mutableListOf<TodoNote>()
                    co.optJSONArray("todos")?.let { tArr ->
                        for (t in 0 until tArr.length()) {
                            val to = tArr.optJSONObject(t) ?: continue
                            val txt = to.optString("text", "").trim()
                            if (txt.isNotBlank()) {
                                todos.add(TodoNote(
                                    id = "pt_${System.currentTimeMillis()}_$i",
                                    text = txt,
                                    done = to.optBoolean("done", false)
                                ))
                            }
                        }
                    }
                    val remind = co.optString("remind", "").trim()
                    if (todos.isNotEmpty() || remind.isNotBlank()) {
                        val ex = noteMap[name]
                        noteMap[name] = CourseNote(
                            remind = remind.ifBlank { ex?.remind ?: "" },
                            todos = (ex?.todos ?: emptyList()) + todos
                        )
                    }
                }
                if (out.isEmpty()) {
                    warnings.add("courses 数组里的条目都没通过校验，课表部分已忽略")
                } else {
                    if (skipped > 0) warnings.add("有 $skipped 条课程没通过校验被跳过")
                    courses = out
                    if (noteMap.isNotEmpty()) notes = noteMap
                }
            }
        }

        // ── customItems（v2 档案，course/event 两种 kind）──
        var customCourses: List<CustomCourse>? = null
        var customEvents: List<CustomEvent>? = null
        if (isProfileDoc) {
            o.optJSONArray("customItems")?.let { arr ->
                if (arr.length() > 0) {
                    val ccs = mutableListOf<CustomCourse>()
                    val ces = mutableListOf<CustomEvent>()
                    for (i in 0 until arr.length()) {
                        val co = arr.optJSONObject(i) ?: continue
                        val name = co.optString("name", "").trim()
                        if (name.isBlank()) continue
                        val pArr = co.optJSONArray("periods") ?: JSONArray()
                        val periods = (0 until pArr.length()).map { pArr.optInt(it) - 1 }.filter { it >= 0 }
                        if (co.optString("kind", "course") == "event") {
                            ces.add(
                                CustomEvent(
                                    id = co.optString("id").ifBlank { "ce_${System.currentTimeMillis()}_$i" },
                                    name = name,
                                    note = co.optString("note", ""),
                                    emoji = co.optString("emoji", ""),
                                    colorHex = co.optString("color", "#ace2e9"),
                                    day = (co.optInt("day", 1) - 1).coerceIn(0, 6),
                                    periods = periods,
                                    week = co.optInt("week", 1).coerceIn(1, 60)
                                )
                            )
                        } else {
                            val wArr = co.optJSONArray("weeks") ?: JSONArray().put(1)
                            ccs.add(
                                CustomCourse(
                                    id = co.optString("id").ifBlank { "cc_${System.currentTimeMillis()}_$i" },
                                    name = name,
                                    room = co.optString("room", ""),
                                    teacher = co.optString("teacher", ""),
                                    emoji = co.optString("emoji", ""),
                                    colorHex = co.optString("color", "#f8d1c5"),
                                    day = (co.optInt("day", 1) - 1).coerceIn(0, 6),
                                    periods = periods,
                                    weeks = (0 until wArr.length()).map { wArr.optInt(it) }.filter { it in 1..60 }
                                )
                            )
                        }
                    }
                    if (ccs.isNotEmpty()) customCourses = ccs
                    if (ces.isNotEmpty()) customEvents = ces
                }
            }
        } else {
            // 旧备份格式：顶层 customCourses / customEvents 两个数组
            o.optJSONArray("customCourses")?.let { arr ->
                if (arr.length() > 0) {
                    val out = mutableListOf<CustomCourse>()
                    for (i in 0 until arr.length()) {
                        val co = arr.optJSONObject(i) ?: continue
                        val name = co.optString("name", "").trim()
                        if (name.isBlank()) continue
                        val pArr = co.optJSONArray("periods") ?: JSONArray()
                        val wArr = co.optJSONArray("weeks") ?: JSONArray().put(1)
                        out.add(
                            CustomCourse(
                                id = co.optString("id").ifBlank { "cc_${System.currentTimeMillis()}_$i" },
                                name = name,
                                room = co.optString("room", ""),
                                teacher = co.optString("teacher", ""),
                                emoji = co.optString("emoji", ""),
                                colorHex = co.optString("color", "#f8d1c5"),
                                day = (co.optInt("day", 1) - 1).coerceIn(0, 6),
                                periods = (0 until pArr.length()).map { pArr.optInt(it) - 1 }.filter { it >= 0 },
                                weeks = (0 until wArr.length()).map { wArr.optInt(it) }.filter { it in 1..60 },
                                createdAt = co.optLong("createdAt", System.currentTimeMillis())
                            )
                        )
                    }
                    if (out.isNotEmpty()) customCourses = out
                }
            }
            o.optJSONArray("customEvents")?.let { arr ->
                if (arr.length() > 0) {
                    val out = mutableListOf<CustomEvent>()
                    for (i in 0 until arr.length()) {
                        val co = arr.optJSONObject(i) ?: continue
                        val name = co.optString("name", "").trim()
                        if (name.isBlank()) continue
                        val pArr = co.optJSONArray("periods") ?: JSONArray()
                        out.add(
                            CustomEvent(
                                id = co.optString("id").ifBlank { "ce_${System.currentTimeMillis()}_$i" },
                                name = name,
                                note = co.optString("note", ""),
                                emoji = co.optString("emoji", ""),
                                colorHex = co.optString("color", "#ace2e9"),
                                day = (co.optInt("day", 1) - 1).coerceIn(0, 6),
                                periods = (0 until pArr.length()).map { pArr.optInt(it) - 1 }.filter { it >= 0 },
                                week = co.optInt("week", 1).coerceIn(1, 60),
                                createdAt = co.optLong("createdAt", System.currentTimeMillis())
                            )
                        )
                    }
                    if (out.isNotEmpty()) customEvents = out
                }
            }
        }

        // 旧备份的 courseNotes（顶层键值对格式）
        if (notes == null) {
            o.optJSONObject("courseNotes")?.let { nObj ->
                if (nObj.length() > 0) {
                    val map = mutableMapOf<String, CourseNote>()
                    nObj.keys().forEach { k ->
                        val no = nObj.optJSONObject(k) ?: return@forEach
                        val tArr = no.optJSONArray("todos") ?: JSONArray()
                        map[k] = CourseNote(
                            remind = no.optString("remind", ""),
                            todos = (0 until tArr.length()).mapNotNull { i ->
                                val to = tArr.optJSONObject(i) ?: return@mapNotNull null
                                TodoNote(
                                    id = to.optString("id").ifBlank { "td_$i" },
                                    text = to.optString("text"),
                                    done = to.optBoolean("done", false),
                                    ts = to.optLong("ts", System.currentTimeMillis())
                                )
                            }
                        )
                    }
                    if (map.isNotEmpty()) notes = map
                }
            }
        }

        // ── preferences ──
        var hiddenCodes: Set<String>? = null
        var courseColors: Map<String, String>? = null
        o.optJSONObject("preferences")?.let { pf ->
            hiddenCodes = pf.optJSONArray("hiddenCourses")?.let { arr ->
                (0 until arr.length()).map { arr.optString(it) }.toSet()
            }
            courseColors = pf.optJSONObject("courseColors")?.let { obj ->
                buildMap { obj.keys().forEach { k -> put(k, obj.optString(k)) } }
            }
        }

        val hasAnything = profile != null || courses != null || customTimes != null ||
            customCourses != null || customEvents != null || notes != null
        if (!hasAnything) {
            throw IllegalArgumentException("JSON 里没认出任何有效内容（课程/个人信息/作息/自定义日程都为空）")
        }

        return Parsed(
            isFullDocument = isProfileDoc || isLegacyBackup,
            profile = profile,
            semesterName = semName,
            startDate = startDate,
            totalWeeks = totalWeeks,
            unitCount = unitCount,
            customTimes = customTimes,
            courses = courses,
            courseNotes = notes,
            customCourses = customCourses,
            customEvents = customEvents,
            hiddenCodes = hiddenCodes,
            courseColors = courseColors,
            warnings = warnings.distinct()
        )
    }

    private fun stripFences(raw: String): String {
        var t = raw.trim()
        if (t.startsWith("```")) {
            t = t.removePrefix("```json").removePrefix("```JSON").removePrefix("```")
            val endFence = t.lastIndexOf("```")
            if (endFence >= 0) t = t.substring(0, endFence)
        }
        return t.trim()
    }

    private fun normalizeHm(s: String): String? {
        val t = s.trim().replace("：", ":")
        val m = Regex("^(\\d{1,2}):(\\d{1,2})$").find(t) ?: return null
        val h = m.groupValues[1].toIntOrNull() ?: return null
        val min = m.groupValues[2].toIntOrNull() ?: return null
        if (h !in 0..23 || min !in 0..59) return null
        return "%02d:%02d".format(h, min)
    }

    private fun parseDay(o: JSONObject): Int? {
        val raw = when {
            o.has("day") -> o.optString("day")
            o.has("weekDay") -> o.optString("weekDay")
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
            val a = o.optInt("weekStart", o.optInt("startWeek", 0))
            val b = o.optInt("weekEnd", o.optInt("endWeek", 0))
            val type = o.optInt("weekType", o.optInt("type", 0))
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
}
