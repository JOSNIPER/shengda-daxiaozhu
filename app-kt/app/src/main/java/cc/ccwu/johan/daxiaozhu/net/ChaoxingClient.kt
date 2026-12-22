package cc.ccwu.johan.daxiaozhu.net

import cc.ccwu.johan.daxiaozhu.data.CxCourse
import cc.ccwu.johan.daxiaozhu.data.CxException
import cc.ccwu.johan.daxiaozhu.data.CxProgress
import cc.ccwu.johan.daxiaozhu.data.CxScanData
import cc.ccwu.johan.daxiaozhu.data.CxSignItem
import cc.ccwu.johan.daxiaozhu.data.CxWorkItem
import org.json.JSONObject
import org.jsoup.Jsoup
import java.util.regex.Pattern

object ChaoxingClient {

    private const val PASSPORT = "https://passport2.chaoxing.com"
    private const val COURSE_API = "https://mooc1-api.chaoxing.com/mycourse/backclazzdata?view=json&rss=1"
    private const val COURSE_REF = "https://mooc2-ans.chaoxing.com/mooc2-ans/visit/interaction"
    private const val COURSE_LIST_HTML = "https://mooc2-ans.chaoxing.com/mooc2-ans/visit/courselistdata"
    private const val WORK_LIST = "https://mooc1.chaoxing.com/mooc2/work/list"
    // 🔴 新版（泛雅）课程页：服务端直出章节树，进度表头就在这份 HTML 里。
    //    必须用 PC UA，安卓 UA 会落到「任务」页签，首屏 HTML 不带章节进度。
    private const val CHAPTER_PAGE =
        "https://mooc2-ans.chaoxing.com/mooc2-ans/mycourse/studentcourse" +
            "?courseid=%s&clazzid=%s&cpi=%s&ut=s&t=&"
    private const val PC_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"

    // 「已完成任务点: <span>0</span>/77」——数字会被 span/em 包住，两侧都要允许穿标签。
    private val HEAD_TASK = Regex(
        "已完成任务点\\s*[:：]?\\s*(?:<[^<>]{0,200}>\\s*)?(\\d+)\\s*" +
            "(?:</[^<>]{0,60}>\\s*)?/\\s*(?:<[^<>]{0,200}>\\s*)?(\\d+)",
        RegexOption.IGNORE_CASE
    )

    fun login(phone: String, password: String) {
        val encPwd = CryptoUtils.cxAesB64(password)
        if (encPwd.isEmpty()) throw CxException("密码加密失败", "auth")
        val resp = CookieHttp.postForm(
            "$PASSPORT/fanyalogin",
            form = mapOf(
                "fid" to "-1",
                "uname" to phone,
                "password" to encPwd,
                "refer" to "https://i.chaoxing.com",
                "t" to "true",
                "forbidotherlogin" to "0",
                "validate" to "",
                "doubleFactorLogin" to "0",
                "independentId" to "0",
                "independentNameId" to "0"
            ),
            headers = mapOf(
                "Origin" to PASSPORT,
                "Referer" to "$PASSPORT/login?fid=&refer=https://i.chaoxing.com",
                "X-Requested-With" to "XMLHttpRequest"
            )
        )
        val txt = resp.text()
        val j = try { JSONObject(txt) } catch (_: Throwable) { null }
        if (j == null || !j.optBoolean("status", false)) {
            val msg = j?.optString("msg2").orEmpty().ifBlank { j?.optString("msg").orEmpty() }
            throw CxException(msg.ifBlank { "学习通登录失败，请核对手机号和密码" }, "auth")
        }
    }

    fun fetchCourses(): List<CxCourse> {
        // 🔴 根因修复（2026-12-21）：学习通 backclazzdata 首次请求常返回空的
        //    channelList —— 会话/cookie 还没预热好，服务端当次给空数据。
        //    旧版把空列表当成「真的 0 门课」直接返回，rescanCx 据此覆盖本地数据，
        //    表现成「点一次同步，课表被清空成 0 门，再点一次才读到 27 门」。
        //    这里改成：读到空就重新预热 + 重试，最多 3 次，不把「还没准备好」误判成空课表。
        repeat(3) { attempt ->
            try {
                CookieHttp.get(COURSE_REF)
            } catch (_: Throwable) {}

            val r = CookieHttp.get(
                COURSE_API,
                headers = mapOf("Referer" to COURSE_REF)
            )
            val txt = r.text()
            // 🔴 用统一的登录态判断：finalUrl / 正文 / API status:false 三处一起看。
            //    旧版只查正文里的 passport URL，漏掉「请重新登录」和 302 后的登录页，
            //    导致登录过期被当成空课程，课表被清空。
            if (r.isLoginPage) {
                throw CxException("学习通登录已过期，请重新登录", "auth")
            }

            val parsed = try {
                parseCoursesJson(JSONObject(txt))
            } catch (_: Throwable) {
                emptyList()
            }
            if (parsed.isNotEmpty()) return parsed

            // 回退 HTML 解析（顺带再访问一次课程列表页，帮助服务端建立会话）
            val hr = CookieHttp.get(
                "$COURSE_LIST_HTML?courseType=1&courseFolderId=0&query=&superstarClass=0",
                headers = mapOf("Referer" to COURSE_REF)
            )
            val hTxt = hr.text()
            if (hr.isLoginPage) {
                throw CxException("学习通登录已过期，请重新登录", "auth")
            }
            val htmlParsed = parseCoursesHtml(hTxt)
            if (htmlParsed.isNotEmpty()) return htmlParsed

            // 空结果：等一下再试，让服务端的会话状态落地
            if (attempt < 2) {
                try { Thread.sleep(500L * (attempt + 1)) } catch (_: InterruptedException) {}
            }
        }
        // 三次都是空：如实返回空，交给上层做「不覆盖」保护
        return emptyList()
    }

    internal fun parseCoursesJson(j: JSONObject): List<CxCourse> {
        val arr = j.optJSONArray("channelList") ?: return emptyList()
        val seen = mutableSetOf<String>()
        val out = mutableListOf<CxCourse>()
        for (i in 0 until arr.length()) {
            val item = arr.optJSONObject(i) ?: continue
            val content = item.optJSONObject("content") ?: continue
            val ro = content.optJSONObject("course")?.optJSONArray("data")?.optJSONObject(0) ?: continue
            val cid = ro.opt("id")?.toString().orEmpty()
            val classId = content.opt("id")?.toString().orEmpty()
            val cpi = item.opt("cpi")?.toString().orEmpty()
            val title = ro.optString("name").trim()
            if (cid.isBlank() || classId.isBlank() || title.isBlank()) continue
            val key = "$cid:$classId"
            if (!seen.add(key)) continue
            // 🔴 createdate 在 course.data[0]（即 ro）里，不在 content 层；
            //    旧版 chaoxing.py:547-548 还有 createDate/begindate 三级兜底。
            val createMs = ro.optLong("createdate", 0L)
                .takeIf { it > 0L }
                ?: ro.optLong("createDate", 0L)
            val chCreate = (ro.optJSONObject("chat")?.optLong("createTime", 0L) ?: 0L) / 1000L
            val createSec = (createMs / 1000L).takeIf { it > 0L }
                ?: (ro.optLong("begindate", 0L) / 1000L).takeIf { it > 0L }
                ?: chCreate
            val schoolId = ro.opt("belongSchoolId")?.toString().orEmpty()
                .ifBlank { content.opt("belongSchoolId")?.toString().orEmpty() }
            val url = "https://mooc1.chaoxing.com/visit/stucoursemiddle?courseid=$cid&clazzid=$classId&cpi=$cpi&ismooc2=1"
            out.add(CxCourse(cid, classId, cpi, title, url, createSec, schoolId))
        }
        return out
    }

    internal fun parseCoursesHtml(html: String): List<CxCourse> {
        val doc = Jsoup.parse(html)
        val seen = mutableSetOf<String>()
        val out = mutableListOf<CxCourse>()
        doc.select("li[courseid], div.course-info, li.course").forEach { el ->
            val cid = el.attr("courseid").ifBlank { el.selectFirst("input[name=courseId]")?.attr("value").orEmpty() }
            val classId = el.attr("clazzid").ifBlank { el.selectFirst("input[name=clazzId]")?.attr("value").orEmpty() }
            val title = el.selectFirst(".course-name, .color1, h3, a[title]")?.text()?.trim().orEmpty()
            if (cid.isNotBlank() && classId.isNotBlank() && title.isNotBlank() && seen.add("$cid:$classId")) {
                val cpi = el.attr("cpi").ifBlank { el.selectFirst("input[name=cpi]")?.attr("value").orEmpty() }
                val schoolId = run {
                    val m = Pattern.compile("[?&]fid=(\\d+)").matcher(el.html())
                    if (m.find()) m.group(1) else ""
                }
                val url = "https://mooc1.chaoxing.com/visit/stucoursemiddle?courseid=$cid&clazzid=$classId&cpi=$cpi&ismooc2=1"
                out.add(CxCourse(cid, classId, cpi, title, url, 0L, schoolId))
            }
        }
        return out
    }

    fun scanAll(onProgress: (Int, Int, String) -> Unit): CxScanData {
        val courses = fetchCourses()
        val works = mutableListOf<CxWorkItem>()
        val signs = mutableListOf<CxSignItem>()
        val failed = mutableListOf<String>()
        val n = courses.size

        courses.forEachIndexed { idx, c ->
            onProgress(idx + 1, n, c.title)
            // 🔴 风控修复：旧版 Python 每门课之间留 0.9s + 抖动，避免请求节奏
            //    整齐得像机器而触发 antispider。这里对齐，首门不等待。
            if (idx > 0) {
                try {
                    Thread.sleep(700L + (Math.random() * 600).toLong())
                } catch (_: InterruptedException) {}
            }
            // 🔴 2026-12-22：风控冷却后旧路径已恢复（课程页拿令牌 + 作业列表），
            //    恢复用 fetchCourseWorks 拿真实作业。活动列表经实测只有签到/通知等，
            //    没有作业条目（27 门全 0），不能当作业来源。
            try {
                works.addAll(fetchCourseWorks(c))
            } catch (e: CxException) {
                // auth（登录过期）和 risk（风控）都必须冒泡：
                // 宁可整次失败、保留旧数据并提示原因，也不能伪装成「0 项待办」。
                if (e.kind == "auth" || e.kind == "risk") throw e
                failed.add(c.title)
            } catch (_: Throwable) {
                failed.add(c.title)
            }
        }

        return CxScanData(
            courses = courses,
            works = works,
            signs = signs,
            updatedAt = System.currentTimeMillis(),
            failed = failed.distinct()
        )
    }

    private data class CourseMeta(val stuenc: String, val workEnc: String, val referer: String)

    private fun fetchCourseMeta(c: CxCourse): CourseMeta {
        val url = "https://mooc1.chaoxing.com/visit/stucoursemiddle?courseid=${c.courseId}&clazzid=${c.classId}&cpi=${c.cpi}&ismooc2=1&v=2"
        // 🔴 风控修复（2026-12-21）：诊断发现移动 UA 访问课程页 27/27 门全部被
        //    重定向到 antispiderShowVerify.ac（HTTP 202），令牌全空。旧版 Python
        //    全程用 PC UA 一直正常，这里对齐 PC UA + 课程列表页 Referer。
        val r = CookieHttp.get(url, headers = mapOf(
            "User-Agent" to PC_UA,
            "Referer" to COURSE_REF,
            "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"
        ))
        val body = r.text()
        val finalUrl = r.finalUrl.ifBlank { url }
        // 🔴 风控/验证页必须显式识别，绝不能静默变成「0 条作业」。
        if (r.code == 202 || finalUrl.contains("antispider", true) ||
            finalUrl.contains("ShowVerify", true) || body.contains("antispiderShowVerify", true)) {
            throw CxException("学习通触发了风控验证，作业暂时读不到，请稍后再试或重新登录学习通", "risk")
        }
        if (r.isLoginPage) {
            throw CxException("学习通登录已过期，请重新登录", "auth")
        }
        fun pickHex(regex: String, src: String): String {
            val m = Pattern.compile(regex).matcher(src)
            return if (m.find()) m.group(1).orEmpty() else ""
        }
        val stuenc = pickHex("[?&]enc=([0-9a-fA-F]{32})", finalUrl)
            .ifBlank { pickHex("""id=["'](?:enc|stuenc)["'][^>]*value=["']([0-9a-fA-F]{32})["']""", body) }
            .ifBlank { pickHex("""value=["']([0-9a-fA-F]{32})["'][^>]*id=["'](?:enc|stuenc)["']""", body) }
            .ifBlank { pickHex("""name=["'](?:enc|stuenc)["'][^>]*value=["']([0-9a-fA-F]{32})["']""", body) }
            .ifBlank { pickHex("""[?&](?:stu)?enc=([0-9a-fA-F]{32})""", body) }
        val workEnc = pickHex("""id=["']workEnc["'][^>]*value=["']([0-9a-fA-F]{32})["']""", body)
            .ifBlank { pickHex("""value=["']([0-9a-fA-F]{32})["'][^>]*id=["']workEnc["']""", body) }
            .ifBlank { pickHex("""workEnc=([0-9a-fA-F]{32})""", body) }
        return CourseMeta(stuenc, workEnc, finalUrl)
    }

    private fun fetchCourseWorks(c: CxCourse): List<CxWorkItem> {
        val meta = fetchCourseMeta(c)
        // 🔴 令牌拿不到 = 没读到，不是「这门课没作业」。必须抛错计入 failed，
        //    绝不能静默返回空列表把用户骗成「暂无待交作业」。
        if (meta.stuenc.isBlank() || meta.workEnc.isBlank()) {
            throw CxException("这门课的作业没读到（学习通没给令牌）", "risk")
        }
        val url = "$WORK_LIST?courseId=${c.courseId}&classId=${c.classId}&cpi=${c.cpi}&ut=s&t=${System.currentTimeMillis()}&stuenc=${meta.stuenc}&enc=${meta.workEnc}"
        val r = CookieHttp.get(url, headers = mapOf(
            "User-Agent" to PC_UA,
            "Referer" to meta.referer
        ))
        val body = r.text()
        // 作业列表同样可能被风控页拦截，显式识别
        if (r.code == 202 || body.contains("antispiderShowVerify", true)) {
            throw CxException("学习通触发了风控验证，作业暂时读不到，请稍后再试", "risk")
        }
        if (r.isLoginPage) {
            throw CxException("学习通登录已过期，请重新登录", "auth")
        }
        return parseWorksHtml(body, c.title, url)
    }

    internal fun parseWorksHtml(html: String, courseTitle: String, fallbackUrl: String): List<CxWorkItem> {
        val doc = Jsoup.parse(html)
        val lis = doc.select(".bottomList li").ifEmpty { doc.select("li") }
        val out = mutableListOf<CxWorkItem>()
        lis.forEach { li ->
            val lab = li.attr("aria-label")
            val right = li.selectFirst(".right-content")
            if (lab.isBlank() && right == null) return@forEach

            var title = ""
            var status = ""
            if (lab.isNotBlank()) {
                val cut = lab.lastIndexOf(';')
                title = (if (cut >= 0) lab.substring(0, cut) else lab).replace(Regex("\\s+"), " ").trim()
                status = if (cut >= 0) lab.substring(cut + 1).replace(Regex("\\s+"), " ").trim() else ""
            }
            if (title.isBlank() && right != null) {
                title = right.selectFirst(".overHidden2, h3, .tit, p")?.text()?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
            }
            if (status.isBlank() && right != null) {
                status = right.selectFirst(".status, .state, .fr")?.text()?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
            }
            if (title.isBlank()) return@forEach

            val leftText = li.selectFirst(".time, .noticTime")?.text()?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
            val rawHref = li.attr("data").ifBlank { li.attr("data-url") }.ifBlank { li.selectFirst("a")?.attr("href").orEmpty() }
            val fullUrl = when {
                rawHref.startsWith("http") -> rawHref
                rawHref.startsWith("/") -> "https://mooc1.chaoxing.com$rawHref"
                else -> fallbackUrl
            }
            // 🔴 对齐旧版 chaoxing.py:163-168 的精确状态表：
            //    「待互评」是必做（旧版专门注释过漏它的后果），
            //    「已过期」是已结束、不该混进 done 冒充已完成。
            // 2.2.2beta3：分档逻辑收进 CxWorkItem.bucketOf，抓取与读缓存共用，
            // 旧逻辑「文本里含『小时』就判 urgent」导致 2138 小时（89 天）也标紧急的问题
            // 不会再从缓存里复活。
            val leftHours = CxWorkItem.parseLeftHours(leftText)
            val bucket = CxWorkItem.bucketOf(status, leftText)
            out.add(
                CxWorkItem(
                    title = title,
                    courseTitle = courseTitle,
                    status = status.ifBlank { "待完成" },
                    bucket = bucket,
                    leftText = leftText,
                    url = fullUrl,
                    leftHours = leftHours,
                    leftPretty = leftHours?.let { CxWorkItem.prettyLeft(it) } ?: leftText
                )
            )
        }
        return out
    }

    /**
     * 只读一门课的章节任务点进度。
     *
     * 🔴 唯一可靠来源是「新版泛雅课程页」的服务端直出 HTML：
     *    mooc2-ans.chaoxing.com/mooc2-ans/mycourse/studentcourse?...
     *    页面首屏就有章节树和「已完成任务点: N/M」表头，零 AJAX。
     *    必须用 PC UA：安卓 UA 会落到「任务」页签，首屏拿不到章节数据。
     *
     * 两种变体：
     *   A 有表头 → done/total 直接读（数字被 span 包着，正则要允许穿标签）；
     *   B 无表头 → 只有每个节点的 catalog_points_yi / knowledgeJobCount（都是"还剩几个"），
     *              只报 pending，不伪造 done/total。
     * 全程只读，不提交任何完成状态。
     */
    fun fetchCourseProgress(c: CxCourse): CxProgress {
        val url = CHAPTER_PAGE.format(c.courseId, c.classId, c.cpi)
        val r = CookieHttp.get(
            url,
            headers = mapOf(
                "User-Agent" to PC_UA,
                "Referer" to "https://mooc2-ans.chaoxing.com/mooc2-ans/visit/interaction",
                "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8"
            ),
            timeoutMs = 20000
        )
        val body = if (r.code == 200) r.text() else ""
        val headPart = body.take(4000)
        if (r.isLoginPage || headPart.contains("passport2.chaoxing.com", true) || headPart.contains("用户登录")) {
            throw CxException("学习通登录已过期，请重新登录", "auth")
        }
        if (body.isBlank()) throw CxException("课程页没读到数据（HTTP ${r.code}）", "parse")

        // Jsoup 只用来取纯文本兜底；主路径直接对原始 HTML 跑正则（数字常被 <span> 包住）
        val plainHead = try {
            val doc = Jsoup.parse(body)
            doc.selectFirst("h2.xs_head_name")?.text()
                ?: doc.body().text().take(3000)
        } catch (_: Throwable) { "" }
        val head = HEAD_TASK.find(body) ?: HEAD_TASK.find(plainHead)

        val done: Int
        val total: Int
        if (head != null) {
            done = head.groupValues[1].toIntOrNull() ?: 0
            total = head.groupValues[2].toIntOrNull() ?: 0
        } else {
            done = -1
            total = -1
        }

        // 变体 B：没有表头就数每个节点「还剩几个任务点」。
        // 🔴 catalog_points_yi / knowledgeJobCount 都是"剩余数"，不是总任务点数，别拿它算百分比。
        var pending = -1
        if (head == null) {
            var sum = 0
            var found = 0
            try {
                val doc = Jsoup.parse(body)
                val spans = doc.select("span.catalog_points_yi")
                if (spans.isNotEmpty()) {
                    spans.forEach { el ->
                        val n = el.text().trim().toIntOrNull()
                        if (n != null) { sum += n; found++ }
                    }
                } else {
                    val inputs = doc.select("input.knowledgeJobCount")
                    inputs.forEach { el ->
                        val n = el.attr("value").trim().toIntOrNull()
                        if (n != null) { sum += n; found++ }
                    }
                }
            } catch (_: Throwable) {}
            if (found > 0) pending = sum
        } else if (total >= done) {
            pending = total - done
        }
        return CxProgress(c.courseId, c.title, done, total, pending, url)
    }

    private fun isLoggedOut(body: String): Boolean = body.contains("passport2.chaoxing.com/login")
}
