package cc.ccwu.johan.daxiaozhu.net

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.*
import java.nio.charset.Charset

data class HttpResp(
    val code: Int,
    val bodyBytes: ByteArray,
    val headers: Map<String, List<String>>,
    val finalUrl: String
) {
    fun text(preferGbk: Boolean = false): String {
        val ct = headers.entries.firstOrNull { it.key.equals("Content-Type", ignoreCase = true) }
            ?.value?.joinToString(";") ?: ""
        val cs = when {
            ct.contains("gbk", true) || ct.contains("gb2312", true) -> Charset.forName("GBK")
            ct.contains("utf-8", true) -> Charsets.UTF_8
            preferGbk -> Charset.forName("GBK")
            else -> Charsets.UTF_8
        }
        return String(bodyBytes, cs)
    }

    fun header(name: String): String =
        headers.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value?.firstOrNull() ?: ""

    /**
     * 🔴 登录态判断（2026-12-21 修复）：不能只看正文里有没有
     *    "passport2.chaoxing.com/login" —— 跟随重定向后登录页正文只有 <title>登录</title>，
     *    那个字符串在 URL 里不在正文里；API 未登录时正文是
     *    {"result":0,"msg":"请重新登录","status":false}，也不含该字符串。
     *    旧检测漏掉这两种，把「登录过期」误判成「空课程」写进缓存，
     *    表现成「点一次同步课表清空、再点一次才有」。
     *    三处一起看：finalUrl / 正文 / API 的 status:false。
     */
    val isLoginPage: Boolean
        get() {
            if (finalUrl.contains("passport2.chaoxing.com", true) ||
                finalUrl.contains("/login", true) && finalUrl.contains("chaoxing", true)) return true
            val t = text()
            if (t.contains("passport2.chaoxing.com/login", true)) return true
            if (t.contains("<title>登录</title>", true)) return true
            if (t.contains("请重新登录")) return true
            // API 未登录：{"result":0,"status":false,...}
            if (t.contains("\"status\":false") && t.contains("result")) return true
            return false
        }
}

object CookieHttp {

    val cookieManager: CookieManager = CookieManager(null, CookiePolicy.ACCEPT_ALL).also {
        CookieHandler.setDefault(it)
    }

    private const val UA =
        "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"

    fun get(
        url: String,
        headers: Map<String, String> = emptyMap(),
        followRedirects: Boolean = true,
        timeoutMs: Int = 15000
    ): HttpResp = request("GET", url, null, headers, followRedirects, timeoutMs)

    fun postForm(
        url: String,
        form: Map<String, String> = emptyMap(),
        headers: Map<String, String> = emptyMap(),
        followRedirects: Boolean = true,
        timeoutMs: Int = 15000
    ): HttpResp {
        val encoded = form.entries.joinToString("&") { (k, v) ->
            "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
        }
        return request("POST", url, encoded.toByteArray(Charsets.UTF_8), headers, followRedirects, timeoutMs)
    }

    private fun request(
        method: String,
        url: String,
        body: ByteArray?,
        headers: Map<String, String>,
        followRedirects: Boolean,
        timeoutMs: Int,
        hops: Int = 0
    ): HttpResp {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            instanceFollowRedirects = false
            setRequestProperty("User-Agent", UA)
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
            if (body != null) {
                doOutput = true
                if (!headers.keys.any { it.equals("Content-Type", true) }) {
                    setRequestProperty("Content-Type", "application/x-www-form-urlencoded; charset=UTF-8")
                }
                outputStream.use { it.write(body) }
            }
        }
        val code = conn.responseCode
        val respHeaders = conn.headerFields.filterKeys { it != null }
        val stream: InputStream? = if (code in 200..399) conn.inputStream else conn.errorStream
        val bytes = stream?.use { readAll(it) } ?: ByteArray(0)
        conn.disconnect()

        if (followRedirects && code in listOf(301, 302, 303, 307, 308) && hops < 8) {
            val loc = respHeaders.entries.firstOrNull { it.key.equals("Location", true) }?.value?.firstOrNull()
            if (!loc.isNullOrBlank()) {
                val nextUrl = URL(URL(url), loc).toString()
                // 🔴 重定向时保留 UA / Referer：学习通会校验来源，丢掉 Referer 容易被判异常。
                //    但跨域名（跳 passport 登录页）时不能把原站 Referer 带过去。
                val sameHost = try {
                    URL(nextUrl).host.equals(URL(url).host, true) ||
                        URL(nextUrl).host.endsWith("." + URL(url).host.removePrefix("www."), true)
                } catch (_: Throwable) { false }
                val carried = if (sameHost) {
                    headers.filterKeys { it.equals("User-Agent", true) || it.equals("Referer", true) }
                } else {
                    headers.filterKeys { it.equals("User-Agent", true) }
                }
                return request("GET", nextUrl, null, carried, true, timeoutMs, hops + 1)
            }
        }
        return HttpResp(code, bytes, respHeaders, url)
    }

    private fun readAll(ins: InputStream): ByteArray {
        val bos = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        while (true) {
            val n = ins.read(buf)
            if (n <= 0) break
            bos.write(buf, 0, n)
        }
        return bos.toByteArray()
    }

    fun setCookie(domain: String, name: String, value: String) {
        // 先删所有同名 Cookie 再写：历史上可能留下 domain 写法不同的同名项
        // （如 .cas.shengda.edu.cn），只 add 会被 getCookie 的 firstOrNull 取到旧值。
        cookieManager.cookieStore.cookies
            .filter { it.name == name }
            .forEach { cookieManager.cookieStore.remove(URI("https://${it.domain ?: domain}/"), it) }
        val c = HttpCookie(name, value).apply {
            this.domain = domain
            path = "/"
        }
        cookieManager.cookieStore.add(URI("https://$domain/"), c)
    }

    fun getCookie(name: String): String {
        return cookieManager.cookieStore.cookies.firstOrNull { it.name == name }?.value ?: ""
    }

    fun dumpCookies(): String {
        val arr = JSONArray()
        cookieManager.cookieStore.cookies.forEach { c ->
            arr.put(JSONObject().apply {
                put("name", c.name)
                put("value", c.value)
                put("domain", c.domain ?: "")
                put("path", c.path ?: "/")
            })
        }
        return arr.toString()
    }

    fun loadCookies(json: String) {
        try {
            val arr = JSONArray(json)
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val dom = o.optString("domain")
                val name = o.optString("name")
                val value = o.optString("value")
                if (dom.isNotBlank() && name.isNotBlank()) {
                    val host = dom.trimStart('.')
                    val c = HttpCookie(name, value).apply {
                        domain = dom
                        path = o.optString("path", "/")
                    }
                    cookieManager.cookieStore.add(URI("https://$host/"), c)
                }
            }
        } catch (_: Throwable) {}
    }

    fun clearDomainCookies(keyword: String) {
        val store = cookieManager.cookieStore
        val toRemove = store.cookies.filter { (it.domain ?: "").contains(keyword, true) }
        toRemove.forEach { c ->
            try {
                val dom = (c.domain ?: "").trimStart('.')
                store.remove(URI("https://$dom/"), c)
            } catch (_: Throwable) {}
        }
    }
}
