package cc.ccwu.johan.daxiaozhu.net

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 学校通知公告。
 *
 * 数据源 `https://www.shengda.edu.cn/xxgg.htm` —— **公开页面，不需要登录**。
 * 列表结构（实测 2026-12-04）：
 *
 * ```html
 * <ul class="main_list">
 *   <li class="clearfix" id="line_u12_0">
 *     <div class="time"><i>02</i> 2026-12</div>
 *     <div class="info">
 *       <h3><a href="info/1024/69249.htm" title="标题">标题</a></h3>
 *       <p>摘要…</p>
 *     </div>
 *   </li>
 * ```
 *
 * 注意：日期是「日 + 年-月」两段拆开的，要拼成 YYYY-MM-DD。
 * 只抓列表，不抓正文 —— 正文等用户点开再取，一次抓几十篇会把学校服务器打疼。
 */
object NoticeClient {

    private const val BASE = "https://www.shengda.edu.cn"
    private const val LIST_URL = "$BASE/xxgg.htm"

    data class Notice(
        val title: String,
        val url: String,
        val date: String,
        val summary: String,
    )

    /** 内存缓存，避免每次进页面都请求（10 分钟有效）。 */
    @Volatile
    private var cache: Pair<Long, List<Notice>>? = null

    suspend fun fetch(force: Boolean = false): List<Notice> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        cache?.let { (at, list) ->
            if (!force && now - at < 10 * 60_000L) return@withContext list
        }
        val html = runCatching { CookieHttp.get(LIST_URL).text() }.getOrNull() ?: return@withContext emptyList()
        val list = parseList(html)
        if (list.isNotEmpty()) cache = now to list
        list
    }

    /**
     * 🔴 同一个网址会按 **UA** 返回两套完全不同结构的页面：
     *
     * 桌面版（40 KB）：
     * `<li class="clearfix"><div class="time"><i>02</i> 2026-12</div>`
     * `<div class="info"><h3><a href="info/1024/x.htm" title="标题">…</a></h3><p>摘要</p></div></li>`
     *
     * 手机版（19 KB）：
     * `<li id="69249"><i>2026-12-02</i><a href="info/1024/x.htm">标题</a></li>`
     *
     * App 用移动 UA，只能拿到手机版——之前只按桌面版写解析，
     * 一条都匹配不上，界面就显示"读不到"。两套都得支持。
     */
    private fun parseList(html: String): List<Notice> {
        val out = mutableListOf<Notice>()

        // ① 手机版：<li id="69249"><i>2026-12-02</i><a href="info/1024/69249.htm">标题</a></li>
        Regex(
            """<li[^>]*id="\d+"[^>]*>\s*<i[^>]*>(\d{4}-\d{2}-\d{2})</i>\s*<a[^>]*href="([^"]+)"[^>]*>([^<]+)</a>"""
        ).findAll(html).forEach { m ->
            val title = m.groupValues[3].trim()
            if (title.isNotEmpty()) {
                out.add(Notice(title, absUrl(m.groupValues[2]), m.groupValues[1], ""))
            }
        }

        // ② 桌面版兜底（万一 UA 策略变化）
        if (out.isEmpty()) {
            Regex("""<li[^>]*class="clearfix"[^>]*>([\s\S]{0,2500}?)</li>""").findAll(html).forEach { b ->
                val seg = b.groupValues[1]
                val a = Regex("""<a[^>]*href="([^"]*info/\d+/\d+\.htm)"[^>]*title="([^"]+)"""")
                    .find(seg)
                    ?: Regex("""<a[^>]*href="([^"]*info/\d+/\d+\.htm)"[^>]*>([^<]+)<""").find(seg)
                    ?: return@forEach
                val title = a.groupValues[2].trim()
                if (title.isEmpty()) return@forEach
                val day = Regex("""<div[^>]*class="time"[^>]*>\s*<i[^>]*>(\d{1,2})</i>\s*(\d{4}-\d{2})""").find(seg)
                val date = if (day != null) {
                    "${day.groupValues[2]}-${day.groupValues[1].padStart(2, '0')}"
                } else {
                    Regex("""(\d{4}-\d{2}-\d{2})""").find(seg)?.groupValues?.get(1) ?: ""
                }
                val summary = Regex("""<p[^>]*>([\s\S]*?)</p>""").find(seg)?.groupValues?.get(1)
                    ?.replace(Regex("<[^>]+>"), "")?.replace(Regex("\\s+"), " ")?.trim()?.take(80) ?: ""
                out.add(Notice(title, absUrl(a.groupValues[1]), date, summary))
            }
        }

        return out.distinctBy { it.url }
    }

    private fun absUrl(href: String): String =
        if (href.startsWith("http")) href else "$BASE/${href.removePrefix("/")}"

    // ───────────────────────── 正文 ─────────────────────────

    /** 正文缓存，避免来回点同一条重复请求。 */
    private val detailCache = HashMap<String, String>()

    /**
     * 抓公告正文。
     *
     * 学校用的是维赛思 CMS，正文在 `<div id="vsb_content_N"><div class="v_news_content">…` 里。
     * 正文内部**还有嵌套 div**（实测 4 层），所以不能用非贪婪匹配到第一个 `</div>`，
     * 必须做标签配对。
     */
    suspend fun fetchDetail(url: String): String = withContext(Dispatchers.IO) {
        detailCache[url]?.let { return@withContext it }
        val html = runCatching { CookieHttp.get(url).text() }.getOrNull() ?: ""
        if (html.isBlank()) return@withContext ""
        val body = extractBalanced(html, "class=\"v_news_content\"")
            .ifBlank { extractBalanced(html, "class=\"dpzw\"") }
        if (body.isNotBlank()) detailCache[url] = body
        body
    }

    /** 从某个 class 标记开始，做 div 配对，返回内部 HTML。 */
    private fun extractBalanced(html: String, marker: String): String {
        val mi = html.indexOf(marker)
        if (mi < 0) return ""
        val gt = html.indexOf('>', mi)
        if (gt < 0) return ""
        var depth = 1
        var i = gt + 1
        val re = Regex("""<div\b|</div>""", RegexOption.IGNORE_CASE)
        while (i < html.length) {
            val m = re.find(html, i) ?: return ""
            if (m.value.startsWith("</")) {
                depth--
                if (depth == 0) return html.substring(gt + 1, m.range.first)
            } else {
                depth++
            }
            i = m.range.last + 1
        }
        return ""
    }
}