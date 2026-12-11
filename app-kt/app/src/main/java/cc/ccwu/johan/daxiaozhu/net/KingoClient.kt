package cc.ccwu.johan.daxiaozhu.net

import android.util.Base64
import cc.ccwu.johan.daxiaozhu.data.CourseItem
import cc.ccwu.johan.daxiaozhu.data.CourseSlot
import cc.ccwu.johan.daxiaozhu.data.GradeItem
import cc.ccwu.johan.daxiaozhu.data.StudentProfile
import org.json.JSONObject
import org.jsoup.Jsoup
import java.net.URLEncoder
import java.util.regex.Pattern

class KingoException(message: String, val kind: String = "net") : Exception(message)

object KingoClient {

    private const val CAS_BASE = "https://cas.shengda.edu.cn/lyuapServer"
    private const val CAS_PORTAL = "https://my.shengda.edu.cn/"
    private const val JW_BASE = "https://jw.shengda.edu.cn:8090"
    private const val JW_CAS_SERVICE = "http://jw.shengda.edu.cn:8090/caslogin"

    data class CaptchaData(val uid: String, val imgBase64: String)

    data class SyncResult(
        val profile: StudentProfile,
        val semester: String,
        val totalWeeks: Int,
        val unitCount: Int,
        val courses: List<CourseItem>,
        val grades: List<GradeItem>
    )

    internal fun parseDoubleJson(text: String): JSONObject? {
        return try {
            var trimmed = text.trim()
            if (trimmed.startsWith("\"")) {
                val unwrapped = org.json.JSONTokener(trimmed).nextValue()
                if (unwrapped is String) trimmed = unwrapped.trim()
            }
            val top = JSONObject(trimmed)
            val res = top.opt("result")
            if (res is String && res.trim().startsWith("{")) {
                top.put("result", JSONObject(res))
            }
            top
        } catch (_: Throwable) {
            null
        }
    }

    private fun jwPost(
        path: String,
        form: Map<String, String> = emptyMap(),
        referer: String = "/frame/homes.action"
    ): HttpResp {
        val refUrl = if (referer.startsWith("http")) referer else "$JW_BASE$referer"
        return CookieHttp.postForm(
            "$JW_BASE$path",
            form = form,
            headers = mapOf(
                "Origin" to JW_BASE,
                "X-Requested-With" to "XMLHttpRequest",
                "Referer" to refUrl
            )
        )
    }

    fun fetchCaptcha(): CaptchaData {
        val t = System.currentTimeMillis()
        val resp = CookieHttp.get("$CAS_BASE/kaptcha?_t=$t&uid=")
        val j = parseDoubleJson(resp.text()) ?: throw KingoException("验证码获取失败")
        val uid = j.optString("uid")
        val img = j.optString("content")
        if (uid.isBlank() || img.isBlank()) throw KingoException("验证码未取到，可能登录页已改版")
        return CaptchaData(uid, img)
    }

    fun loginCas(username: String, password: String, code: String, uid: String) {
        val enc = CryptoUtils.casRsaHex(password)
        if (enc.isEmpty()) throw KingoException("密码为空", "auth")
        val form = mutableMapOf(
            "username" to username,
            "password" to enc,
            "service" to CAS_PORTAL,
            "loginType" to ""
        )
        if (uid.isNotBlank()) {
            form["id"] = uid
            form["code"] = code
        }
        val resp = CookieHttp.postForm(
            "$CAS_BASE/v1/tickets",
            form = form,
            headers = mapOf(
                "Origin" to "https://cas.shengda.edu.cn",
                "Referer" to "$CAS_BASE/login",
                "X-Requested-With" to "XMLHttpRequest",
                "Accept" to "application/json, text/plain, */*"
            )
        )
        val txt = resp.text()
        val j = parseDoubleJson(txt)
        val dataObj = j?.optJSONObject("data")
        val errCode = dataObj?.optString("code")?.trim().orEmpty()
        if (errCode.isNotEmpty()) {
            val msg = when (errCode.uppercase()) {
                "NOUSER" -> "学号不存在，核对一下再输（NOUSER）"
                "CODEFALSE" -> "验证码错了或已过期，换一张重算（CODEFALSE）"
                // 🔴 PASSERROR 不一定是密码错。用移动数据（非校园网）时，认证服务器
                //    同样会回 passerror —— 它把「来源网络不可信」和「密码不正确」归到了
                //    同一个错误码。用户实测：开流量报这个，飞行模式才报「连不上」。
                "PASSERROR" -> "密码错误，或当前网络不被认证服务器认可（PASSERROR）。\n\n" +
                    "请先确认密码没输错；如果确定没错，很可能是没连校园网 —— " +
                    "学校统一认证只允许校内网络，用流量或校外 WiFi 会被直接拒绝，" +
                    "连上校园 WiFi（校外需先连 VPN）再试。"
                else -> "登录被拒绝（服务端返回 $errCode）"
            }
            val kind = if (errCode.equals("CODEFALSE", true)) "code" else "auth"
            throw KingoException(msg, kind)
        }

        val m = Pattern.compile("TGT-[A-Za-z0-9_.\\-]+").matcher(txt)
        val tgt = if (m.find()) m.group(0) else ""
        if (tgt.isNullOrBlank()) {
            throw KingoException("登录没成功（未返回票据，HTTP ${resp.code}）", "auth")
        }
        if (CookieHttp.getCookie("CASTGC").isBlank()) {
            CookieHttp.setCookie("cas.shengda.edu.cn", "CASTGC", tgt)
        }
    }

    private fun casExchange(tgt: String): String {
        return try {
            val stResp = CookieHttp.postForm(
                "$CAS_BASE/v1/tickets/$tgt",
                form = mapOf("service" to JW_CAS_SERVICE),
                headers = mapOf(
                    "Origin" to "https://cas.shengda.edu.cn",
                    "Referer" to "$CAS_BASE/login"
                ),
                followRedirects = false
            )
            val stm = Pattern.compile("ST-[A-Za-z0-9._\\-]+").matcher(stResp.text())
            if (!stm.find()) {
                return "换票 HTTP ${stResp.code}（无 ST）"
            }
            val joiner = if ("?" in JW_CAS_SERVICE) "&" else "?"
            val g = CookieHttp.get("$JW_CAS_SERVICE${joiner}ticket=${stm.group(0)}")
            "换票 ${stResp.code}→caslogin ${g.code}"
        } catch (e: Throwable) {
            "换票异常(${e.javaClass.simpleName})"
        }
    }

    private fun casRedirect(): String {
        return try {
            val g = CookieHttp.get(JW_CAS_SERVICE, followRedirects = true)
            "直连 caslogin ${g.code}"
        } catch (e: Throwable) {
            "直连异常(${e.javaClass.simpleName})"
        }
    }

    private fun warmupJw() {
        try {
            CookieHttp.get("$JW_BASE/frame/homes.action", headers = mapOf("Referer" to "$JW_BASE/"))
            jwPost("/frame/droplist/getDropLists.action", referer = "/frame/homes.action")
        } catch (_: Throwable) {}
    }

    private fun ensureJwSession(): JSONObject {
        val tgt = CookieHttp.getCookie("CASTGC")
        if (tgt.isBlank()) throw KingoException("没有 CASTGC，请重新输入账号密码", "auth")

        val notes = mutableListOf<String>()
        notes.add(casExchange(tgt))
        menuContext("")
        warmupJw()

        // 获取当前学年学期上下文（同时作为会话判活）
        for (attempt in 0..2) {
            val r = jwPost("/jw/common/showYearTerm.action", referer = "/frame/homes.action")
            val body = r.text(preferGbk = true)
            val j = parseDoubleJson(body)
            val res = j?.optJSONObject("result") ?: j
            if (res != null && res.optString("xn").isNotBlank()) {
                return res
            }
            notes.add("第${attempt + 1}次 ${r.code}/${r.bodyBytes.size}B")
            if (attempt == 0) {
                notes.add(casRedirect())
                warmupJw()
            } else if (attempt == 1) {
                notes.add(casExchange(tgt))
                warmupJw()
            }
        }
        throw KingoException("教务会话建立失败（${notes.joinToString(" · ")}）", "auth")
    }

    private fun menuContext(menucode: String) {
        if (menucode.isBlank()) return
        try {
            jwPost("/frame/normalusemenu/getBreadcrumbsInfoNew.action?menucode=$menucode", referer = "/frame/homes.action")
        } catch (_: Throwable) {}
    }

    fun syncAll(username: String): SyncResult {
        val ctx = ensureJwSession()
        val xn = ctx.optString("xn")
        val xqM = ctx.optString("xqM", "0")
        val xqName = ctx.optString("xqName")
        val xh = ctx.optString("userCode").ifBlank { username }
        val y1 = xn.toIntOrNull()
        val semesterName = if (y1 != null) "$y1-${y1 + 1} 学年 $xqName".trim() else xqName

        // 1. 拉课表
        menuContext("S20301")
        val rawParam = "xn=$xn&xq=$xqM&xh=$xh"
        val b64 = Base64.encodeToString(rawParam.toByteArray(Charsets.UTF_8), Base64.NO_WRAP)
        val kbtResp = CookieHttp.get(
            "$JW_BASE/student/wsxk.xskcb10319.jsp?params=${URLEncoder.encode(b64, "UTF-8")}",
            headers = mapOf("Referer" to "$JW_BASE/frame/homes.action")
        )
        val kbtHtml = kbtResp.text(preferGbk = true)
        if (kbtHtml.contains("凭证已失效") || kbtHtml.contains("caslogin") || kbtHtml.contains("无效访问")) {
            throw KingoException("登录状态已过期，请重新输入验证码登录", "auth")
        }
        val (profile, courses, maxW, units) = parseKbtHtml(kbtHtml, xh)

        // 2. 拉成绩
        val grades = try {
            menuContext("S40303")
            CookieHttp.get(
                "$JW_BASE/student/xscj.stuckcj.jsp?menucode=S40303",
                headers = mapOf("Referer" to "$JW_BASE/frame/homes.action")
            )
            val xn1 = y1?.let { (it + 1).toString() }.orEmpty()
            val nj = xh.take(4)
            val cjForm = linkedMapOf(
                "sjxz" to "sjxz1", "ysyx" to "yxcj", "zx" to "1", "fx" to "1",
                "wz" to "0", "btnExport" to "导出", "ysyxS" to "on",
                "sjxzS" to "on", "zxC" to "on", "fxC" to "on", "xsjd" to "1",
                "xn" to xn, "xn1" to xn1, "xq" to xqM, "nj" to nj, "rxnj" to nj,
                "menucode_current" to "S40303"
            )
            val cjResp = jwPost(
                "/student/xscj.stuckcj_data.jsp",
                form = cjForm,
                referer = "/student/xscj.stuckcj.jsp"
            )
            parseGradesHtml(cjResp.text(preferGbk = true))
        } catch (_: Throwable) {
            emptyList()
        }

        return SyncResult(
            profile = profile,
            semester = semesterName,
            // 本校没有「学期总周数」权威端点（config/shengda.json:87-90 为 null），
            // 用课表里实测的最大周次兜底即可。旧版强行 coerceAtLeast(16) 会把
            // 8 周学期拉成 16 周，且每次同步覆盖用户在学期设置里改的值。
            totalWeeks = maxW.coerceAtLeast(1),
            unitCount = units.coerceAtLeast(1),
            courses = courses,
            grades = grades
        )
    }

    internal data class ParsedKbt(
        val profile: StudentProfile,
        val courses: List<CourseItem>,
        val maxWeek: Int,
        val unitCount: Int
    )

    internal fun parseKbtHtml(html: String, fallbackUid: String): ParsedKbt {
        val doc = Jsoup.parse(html)
        val flat = doc.text().replace("\u00a0", " ")
        fun findField(regex: String): String {
            val m = Pattern.compile(regex).matcher(flat)
            return if (m.find()) m.group(1)?.trim().orEmpty() else ""
        }
        val sid = findField("学号[：:]\\s*([0-9A-Za-z]+)").ifBlank { fallbackUid }
        val name = findField("姓名[：:]\\s*([^\\s：:]+)").ifBlank { "同学" }
        val clazz = findField("(?:所在)?班级[：:]\\s*([^\\s：:]+)")
        // 🔴 本校教务「学籍档案」页未抓，课表页头部也没有「学院：」字段。
        //    旧版 kingo.py:705-711 的做法是：学号/姓名/班级照实取，学院/专业
        //    尽量从班级名拆，拆不出就留空——宁可空着，绝不编造。
        val college = findField("(?:学院|院系)[：:]\\s*([^\\s：:]+)")
        // 「2024级软件工程本科2班」→「软件工程」；去掉级/本专科/班尾。
        val major = clazz
            .replace(Regex("^\\d{4}级"), "")
            .replace(Regex("(?:本|专)科.*$"), "")
            .replace(Regex("\\d+班$"), "")
            .replace("班", "")
            .trim()
            .ifBlank { clazz }
        val enrolledYear = sid.take(4).toIntOrNull() ?: 2026

        val frags = mutableListOf<Tuple6>()
        doc.select("tr").forEach { tr ->
            val tds = tr.select("td")
            if (tds.size < 7) return@forEach
            val days = tds.takeLast(7)
            if (days[0].text().contains("星期")) return@forEach
            days.forEachIndexed { day, cell ->
                val rawDivs = cell.select("div[style*=padding-bottom]")
                val divs = if (rawDivs.isNotEmpty()) rawDivs.toList() else {
                    cell.select("div").toList().filter { d ->
                        d.select("div").size <= 1 && d.html().contains("<br", ignoreCase = true)
                    }
                }
                divs.forEach { inner ->
                    val lines = inner.html()
                        .split(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE))
                        .map { Jsoup.parse(it).text().replace("\u00a0", " ").trim() }
                        .filter { it.isNotEmpty() }
                    if (lines.size >= 2) {
                        val cName = lines[0]
                        val teacher = lines[1]
                        val spec = lines.getOrElse(2) { "" }
                        val room = lines.getOrElse(3) { "" }
                        val pm = Pattern.compile("\\[(\\d+)-(\\d+)]").matcher(spec)
                        val periods = if (pm.find()) {
                            val a = pm.group(1)!!.toInt()
                            val b = pm.group(2)!!.toInt()
                            // 旧版 table_parser.py:359-361 / native.js:1611 上限为 30，
                            // 20 会把第 21-30 节的课整门丢掉。
                            if (a in 1..b && b <= 30) (a..b).toList() else emptyList()
                        } else emptyList()
                        val weeks = parseWeekNumbers(spec.substringBefore("["))
                        if (periods.isNotEmpty() && weeks.isNotEmpty()) {
                            frags.add(Tuple6(cName, teacher, room, weeks, periods, day))
                        }
                    }
                }
            }
        }

        val merged = linkedMapOf<String, MutableList<CourseSlot>>()
        val metaMap = mutableMapOf<String, Tuple6>()
        frags.forEach { f ->
            val key = "${f.name}|${f.teacher}|${f.room}|${f.weeks}"
            metaMap.putIfAbsent(key, f)
            val list = merged.getOrPut(key) { mutableListOf() }
            f.periods.forEach { p ->
                val slot = CourseSlot(f.day, p - 1)
                if (slot !in list) list.add(slot)
            }
        }
        val courses = merged.map { (k, slots) ->
            val m = metaMap[k]!!
            CourseItem(m.name, m.name, m.teacher, m.room, m.weeks, slots.sortedWith(compareBy({ it.day }, { it.period })))
        }
        if (courses.isEmpty() && !flat.contains("学号") && !flat.contains("星期")) {
            throw KingoException("课表页未返回有效内容，请重新登录再试", "auth")
        }
        val maxWeek = courses.flatMap { it.weeks }.maxOrNull() ?: 16
        val maxPeriod = (courses.flatMap { it.slots }.maxOfOrNull { it.period } ?: 9) + 1
        return ParsedKbt(
            profile = StudentProfile(
                name = name,
                studentId = sid,
                major = major,
                className = clazz,
                college = college,
                enrolledYear = enrolledYear
            ),
            courses = courses,
            maxWeek = maxWeek,
            unitCount = maxOf(10, maxPeriod)
        )
    }

    private data class Tuple6(
        val name: String, val teacher: String, val room: String,
        val weeks: List<Int>, val periods: List<Int>, val day: Int
    )

    private fun parseWeekNumbers(spec: String): List<Int> {
        val even = spec.contains("双")
        val odd = spec.contains("单")
        val cleaned = spec.replace(Regex("[^\\d,\\-]"), " ")
        val out = mutableSetOf<Int>()
        cleaned.split(Regex("[,\\s]+")).forEach { tok ->
            if (tok.isBlank()) return@forEach
            if ("-" in tok) {
                val p = tok.split("-")
                val a = p.getOrNull(0)?.toIntOrNull()
                val b = p.getOrNull(1)?.toIntOrNull()
                if (a != null && b != null && a <= b) out.addAll(a..b)
            } else {
                tok.toIntOrNull()?.let { out.add(it) }
            }
        }
        return out.filter { w ->
            when {
                even -> w % 2 == 0
                odd -> w % 2 == 1
                else -> true
            }
        }.sorted()
    }

    internal fun parseGradesHtml(html: String): List<GradeItem> {
        val doc = Jsoup.parse(html)
        var term = ""
        val out = mutableListOf<GradeItem>()
        doc.select("tr").forEach { tr ->
            val cells = tr.select("th,td").map { it.text().trim() }
            if (cells.size == 1 && cells[0].contains("学年学期")) {
                term = cells[0].substringAfter("：").substringAfter(":").trim()
                return@forEach
            }
            if (cells.size >= 12 && cells[0].all { it.isDigit() } && cells[0].isNotEmpty()) {
                val raw = cells[1]
                val m = Pattern.compile("\\[([0-9A-Za-z]+)]\\s*(.*)").matcher(raw)
                val (code, name) = if (m.find()) m.group(1)!! to m.group(2)!! else "" to raw
                out.add(
                    GradeItem(
                        term = term.ifBlank { "本学期" },
                        name = name,
                        code = code,
                        score = cells[7],
                        gpa = cells[9],
                        credit = cells[2],
                        examType = cells[5].ifBlank { "初修" }
                    )
                )
            }
        }
        return out
    }
}
