package cc.ccwu.johan.daxiaozhu.net

import org.json.JSONObject
import org.jsoup.Jsoup
import java.util.regex.Pattern

class CxException(message: String, val kind: String = "net") : Exception(message)

data class CxCourse(
    val courseId: String,
    val classId: String,
    val cpi: String,
    val title: String,
    val url: String,
    val createTimeSec: Long,
    // 学校 id（课程数据 belongSchoolId），活动列表接口的 fid 要用它。
    // 🔴 不是课程页那个 id="fid"（那是别的含义）。带默认值兼容历史备份。
    val schoolId: String = ""
)

data class CxWorkItem(
    val title: String,
    val courseTitle: String,
    val status: String,
    val bucket: String, // urgent(<1天) | soon(<3天) | remind(<7天) | open | done
    val leftText: String,
    val url: String,
    /** 距离截止的小时数，用于排序与「X天X小时」显示；解析不出为 null。 */
    val leftHours: Double? = null,
    /** 把 leftText 规整成「3天5小时 / 5小时20分」，避免出现 2138 小时这种。 */
    val leftPretty: String = leftText
) {
    companion object {
        /** 从「剩余158小时9分钟」「剩余12天3小时」这类文本里解析出总小时数。 */
        fun parseLeftHours(text: String): Double? {
            if (text.isBlank()) return null
            val d = Regex("(\\d+)\\s*天").find(text)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val h = Regex("(\\d+)\\s*(?:小时|时)").find(text)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val m = Regex("(\\d+)\\s*分").find(text)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            if (d == 0 && h == 0 && m == 0) return null
            return d * 24.0 + h + m / 60.0
        }

        /** 小时数 → 人话。≥1天显示「X天X小时」，否则「X小时X分」。 */
        fun prettyLeft(hours: Double): String {
            val totalMin = Math.round(hours * 60).toInt()
            if (totalMin <= 0) return "已截止"
            if (totalMin < 60) return "$totalMin 分钟"
            if (totalMin < 24 * 60) {
                val h = totalMin / 60
                val m = totalMin % 60
                return if (m > 0) "$h 小时 $m 分" else "$h 小时"
            }
            val d = totalMin / (24 * 60)
            val h = (totalMin % (24 * 60)) / 60
            return if (h > 0) "$d 天 $h 小时" else "$d 天"
        }

        /**
         * 紧急度唯一入口：解析文本 + 判完成/截止 + 分档。
         * 抓取和读缓存都走这里，避免「抓的时候修好了，缓存里还是老档位」。
         *
         * <1天 紧急 / <3天 较急 / <7天 提醒 / 其余 不标 / 已完成或已结束 done
         */
        fun bucketOf(status: String, leftText: String): String {
            val doneStates = listOf("已完成", "已提交", "已交", "待批阅", "已批阅", "已互评")
            val endedStates = listOf("已过期", "已截止", "已结束", "已取消")
            if (doneStates.any { status.contains(it) } || endedStates.any { status.contains(it) }) return "done"
            val h = parseLeftHours(leftText) ?: return "open"
            return when {
                h < 24 -> "urgent"
                h < 72 -> "soon"
                h < 168 -> "remind"
                else -> "open"
            }
        }
    }
}

data class CxSignItem(
    val title: String,
    val courseTitle: String,
    val active: Boolean,
    val url: String
)

/** 章节页「已完成任务点: N/M」进度（2.2.12 新增，只读） */
data class CxProgress(
    val courseId: String,
    val courseTitle: String,
    val done: Int,          // 已完成；total<0 时这个值无意义
    val total: Int,         // -1 = 页面没有表头；0 = 表头读到 0/0；>0 = 正常
    val pending: Int,       // 剩余任务点；旧版页面没有表头时唯一可靠信息，-1 = 没读到
    val url: String         // 章节页直达链接（点课程行可跳过去核对）
) {
    val hasRatio: Boolean get() = total >= 0
    val percent: Float get() = if (hasRatio && total > 0) (done.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
    val label: String get() = when {
        total >= 0 -> "$done/$total"
        pending > 0 -> "剩 $pending 个"
        else -> "—"
    }
}

data class CxScanData(
    val courses: List<CxCourse>,
    val works: List<CxWorkItem>,
    val signs: List<CxSignItem>,
    val updatedAt: Long,
    // 🔴 读失败≠没有。旧版 chaoxing.py 会如实记下失败的课程，
    //    绝不把「没读到」悄悄变成「0 条待办」。
    val failed: List<String> = emptyList(),
    // 章节任务点进度（2.2.12 新增；老缓存读不到就空列表，不报错）
    val progresses: List<CxProgress> = emptyList()
)

object ChaoxingClient {

    private const val PASSPORT = "https://passport2.chaoxing.com"
    private const val COURSE_API = "https://mooc1-api.chaoxing.com/mycourse/backclazzdata?view=json&rss=1"
    private const val COURSE_REF = "https://mooc2-ans.chaoxing.com/mooc2-ans/visit/interaction"
    private const val COURSE_LIST_HTML = "https://mooc2-ans.chaoxing.com/mooc2-ans/visit/courselistdata"
    private const val WORK_LIST = "https://mooc1.chaoxing.com/mooc2/work/list"
    private const val ACTIVE_LIST = "https://mobilelearn.chaoxing.com/v2/apis/active/student/activelist"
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
        try {
            CookieHttp.get(COURSE_REF)
        } catch (_: Throwable) {}

        val r = CookieHttp.get(
            COURSE_API,
            headers = mapOf("Referer" to COURSE_REF)
        )
        val txt = r.text()
        if (txt.contains("passport2.chaoxing.com/login")) {
            throw CxException("学习通登录已过期，请重新登录", "auth")
        }

        val parsed = try {
            val j = JSONObject(txt)
            parseCoursesJson(j)
        } catch (_: Throwable) {
            emptyList()
        }

        if (parsed.isNotEmpty()) return parsed

        // 回退 HTML 解析
        val hr = CookieHttp.get(
            "$COURSE_LIST_HTML?courseType=1&courseFolderId=0&query=&superstarClass=0",
            headers = mapOf("Referer" to COURSE_REF)
        )
        val hTxt = hr.text()
        if (hTxt.contains("passport2.chaoxing.com/login")) {
            throw CxException("学习通登录已过期，请重新登录", "auth")
        }
        return parseCoursesHtml(hTxt)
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
            // 🔴 auth 失效必须冒泡，否则 MainState 的「重登重试」永远不触发，
            //    最终把登录过期伪装成「已刷新，0 项待办」。
            try {
                works.addAll(fetchCourseWorks(c))
            } catch (e: CxException) {
                if (e.kind == "auth") throw e
                failed.add(c.title)
            } catch (_: Throwable) {
                failed.add(c.title)
            }
            try {
                signs.addAll(fetchCourseSigns(c))
            } catch (e: CxException) {
                if (e.kind == "auth") throw e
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
        val r = CookieHttp.get(url)
        val body = r.text()
        if (body.contains("passport2.chaoxing.com/login")) {
            throw CxException("学习通登录已过期，请重新登录", "auth")
        }
        val finalUrl = r.finalUrl.ifBlank { url }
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
        if (meta.stuenc.isBlank() || meta.workEnc.isBlank()) return emptyList()
        val url = "$WORK_LIST?courseId=${c.courseId}&classId=${c.classId}&cpi=${c.cpi}&ut=s&t=${System.currentTimeMillis()}&stuenc=${meta.stuenc}&enc=${meta.workEnc}"
        val r = CookieHttp.get(url, headers = mapOf("Referer" to meta.referer))
        val body = r.text()
        if (body.contains("passport2.chaoxing.com/login")) {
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
        if (headPart.contains("passport2.chaoxing.com", true) || headPart.contains("用户登录")) {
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

    private fun fetchCourseSigns(c: CxCourse): List<CxSignItem> {
        // 🔴 fid 是学校 id（belongSchoolId），硬编码 0 会拿到空活动列表。
        //    旧版 chaoxing.py:90-93 专门区分过 schoolId 与课程页的 id="fid"。
        val fid = c.schoolId.ifBlank { "-1" }
        val url = "$ACTIVE_LIST?fid=$fid&courseId=${c.courseId}&classId=${c.classId}&showNotStartedActive=0&_=${System.currentTimeMillis()}"
        val r = CookieHttp.get(url, headers = mapOf("Referer" to "https://mobilelearn.chaoxing.com/"))
        val body = r.text()
        if (body.contains("passport2.chaoxing.com/login")) {
            throw CxException("学习通登录已过期，请重新登录", "auth")
        }
        val j = try { JSONObject(body) } catch (_: Throwable) {
            throw CxException("签到列表暂时没读出来，点「重新检查」再试一次", "parse")
        }
        val arr = j.optJSONObject("data")?.optJSONArray("activeList") ?: return emptyList()
        val out = mutableListOf<CxSignItem>()
        for (i in 0 until arr.length()) {
            val a = arr.optJSONObject(i) ?: continue
            val atype = a.optInt("activeType", 0)
            val status = a.optInt("status", 0)
            if (atype == 2 && status == 1) {
                val name = a.optString("nameOne").ifBlank { "签到" }
                val aid = a.opt("id")?.toString().orEmpty()
                val signUrl = "https://mobilelearn.chaoxing.com/page/sign/signIn?courseId=${c.courseId}&classId=${c.classId}&activeId=$aid"
                out.add(CxSignItem(name, c.title, true, signUrl))
            }
        }
        return out
    }
}
