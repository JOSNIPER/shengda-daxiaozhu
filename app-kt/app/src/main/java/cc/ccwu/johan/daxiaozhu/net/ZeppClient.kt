package cc.ccwu.johan.daxiaozhu.net

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Zepp Life（原小米运动）刷步数客户端。
 * 协议逆向自 mimotion (TonyJiangWJ) / Zepp_API，纯 HTTP 实现：
 *  1. AES 加密账号表单 → api-user.zepp.com 登录（303 重定向取 access）
 *  2. account.huami.com/v2/client/login 换 login_token / app_token / user_id
 *  3. api-mifit-cn.huami.com/v1/data/band_data.json 提交步数（模板见 ZeppData.kt）
 */
object ZeppClient {

    /** 华米登录协议的固定密钥/IV（MiFit App 公开常量，非用户数据） */
    private const val HM_AES_KEY = "xeNtBVqzDc6tuNTh"
    private const val HM_AES_IV = "MAAAYAAAAAAAAABg"

    private const val UA = "MiFit6.14.0 (M2007J1SC; Android 12; Density/2.75)"

    data class StepResult(val ok: Boolean, val msg: String, val userId: String = "")

    /** 预提取的替换锚点正则（与 mimotion 的 re.sub 语义对齐） */
    private val dateRe = Regex("""date%22%3A%22(.*?)%22%2C%22data""")
    private val stepRe = Regex("""ttl%5C%22%3A(.*?)%2C%5C%22dis""")

    /** 手动/自动刷步数的统一入口 */
    fun sync(user: String, password: String, steps: Int): StepResult {
        if (user.isBlank() || password.isBlank()) return StepResult(false, "账号或密码为空")
        if (steps < 1 || steps > 100000) return StepResult(false, "步数要在 1~100000 之间")
        return try {
            val outcome = loginAccessToken(user, password)
            val access = outcome.access
                ?: return StepResult(false, "登录失败：${outcome.detail ?: "原因未知"}（可多试几次或切换网络）")
            val info = clientLogin(access)
                ?: return StepResult(false, "换票失败：协议可能已变更")
            val appToken = info.appToken
                ?: grantAppToken(info.loginToken)
                ?: return StepResult(false, "获取 app_token 失败")
            val ok = postBandData(appToken, info.userId, steps)
            if (ok) StepResult(true, "今日 $steps 步已同步", info.userId)
            else StepResult(false, "提交异常：服务端返回失败")
        } catch (e: Exception) {
            StepResult(false, "网络异常：${e.message ?: e.javaClass.simpleName}")
        }
    }

    // ── Step 1：登录拿 access ─────────────────────────────────────────

    private data class LoginOutcome(val access: String?, val detail: String?)

    /**
     * 登录并自动重试。华米接口对 IP/频率敏感（mimotion README 明说
     * 「提示密码错误时可以多试几次或切换网络」），所以失败后带退避重试 3 次，
     * 并解析 303 Location 里的 error= 码，把「密码错」和「网络不通」区分开。
     */
    private fun loginAccessToken(user: String, password: String): LoginOutcome {
        val form = listOf(
            "emailOrPhone" to user,
            "password" to password,
            "state" to "REDIRECTION",
            "client_id" to "HuaMi",
            "country_code" to "CN",
            "token" to "access",
            "redirect_uri" to "https://s3-us-west-2.amazonaws.com/hm-registration/successsignin.html"
        ).joinToString("&") { (k, v) ->
            "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
        }
        val body = hmAesEncrypt(form.toByteArray(Charsets.UTF_8))

        var lastDetail: String? = null
        for (attempt in 1..3) {
            val conn = open("https://api-user.zepp.com/v2/registrations/tokens", "POST")
            conn.setRequestProperty("content-type", "application/x-www-form-urlencoded; charset=UTF-8")
            conn.setRequestProperty("user-agent", UA)
            conn.setRequestProperty("app_name", "com.xiaomi.hm.health")
            conn.setRequestProperty("appname", "com.xiaomi.hm.health")
            conn.setRequestProperty("appplatform", "android_phone")
            conn.setRequestProperty("x-hm-ekv", "1")
            conn.setRequestProperty("hm-privacy-ceip", "false")
            conn.instanceFollowRedirects = false
            conn.setFixedLengthStreamingMode(body.size)
            conn.outputStream.use { it.write(body) }

            val code = conn.responseCode
            val location = conn.getHeaderField("Location")
            if (code == 303 && location != null) {
                val access = Regex("(?<=access=).*?(?=&)").find(location)?.value
                if (access != null) return LoginOutcome(access, null)
                val err = Regex("(?<=error=).*?(?=&)").find(location)?.value
                lastDetail = when (err) {
                    null -> "重定向异常（无 access）"
                    else -> "接口拒绝（error=$err）"
                }
            } else {
                lastDetail = "接口异常（HTTP $code）"
            }
            if (attempt < 3) {
                try { Thread.sleep(900L * attempt) } catch (_: InterruptedException) {}
            }
        }
        return LoginOutcome(null, lastDetail)
    }

    // ── Step 2：access 换三票 ─────────────────────────────────────────

    private data class TokenInfo(val loginToken: String, val appToken: String?, val userId: String)

    private fun clientLogin(access: String): TokenInfo? {
        val deviceId = UUID.randomUUID().toString()
        val form = mapOf(
            "allow_registration" to "false",
            "app_name" to "com.xiaomi.hm.health",
            "app_version" to "6.14.0",
            "code" to access,
            "country_code" to "CN",
            "device_id" to deviceId,
            "device_model" to "android_phone",
            "dn" to "account.zepp.com,api-user.zepp.com,api-mifit.zepp.com,api-watch.zepp.com,app-analytics.zepp.com,api-analytics.huami.com,auth.zepp.com",
            "grant_type" to "access_token",
            "lang" to "zh_CN",
            "os_version" to "1.5.0",
            "source" to "com.xiaomi.hm.health:6.14.0:50818",
            "third_name" to "email"
        ).entries.joinToString("&") { (k, v) ->
            "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
        }

        val conn = open("https://account.huami.com/v2/client/login", "POST")
        conn.setRequestProperty("app_name", "com.xiaomi.hm.health")
        conn.setRequestProperty("x-request-id", UUID.randomUUID().toString())
        conn.setRequestProperty("accept-language", "zh-CN")
        conn.setRequestProperty("appname", "com.xiaomi.hm.health")
        conn.setRequestProperty("cv", "50818_6.14.0")
        conn.setRequestProperty("v", "2.0")
        conn.setRequestProperty("appplatform", "android_phone")
        conn.setRequestProperty("content-type", "application/x-www-form-urlencoded; charset=UTF-8")
        conn.outputStream.use { it.write(form.toByteArray(Charsets.UTF_8)) }

        if (conn.responseCode != 200) return null
        val json = JSONObject(conn.inputStream.bufferedReader().readText())
        if (json.optString("result") != "ok") return null
        val ti = json.optJSONObject("token_info") ?: return null
        return TokenInfo(
            ti.optString("login_token"),
            ti.optString("app_token").ifBlank { null },
            ti.optString("user_id")
        )
    }

    /** 兜底：login_token 再换 app_token（正常走 Step 2 已带上） */
    private fun grantAppToken(loginToken: String): String? {
        val url = "https://account-cn.huami.com/v1/client/app_tokens" +
            "?app_name=com.xiaomi.hm.health" +
            "&dn=api-user.huami.com%2Capi-mifit.huami.com%2Capp-analytics.huami.com" +
            "&login_token=$loginToken"
        val conn = open(url, "GET")
        conn.setRequestProperty("User-Agent", "MiFit/5.3.0 (iPhone; iOS 14.7.1; Scale/3.00)")
        if (conn.responseCode != 200) return null
        val json = JSONObject(conn.inputStream.bufferedReader().readText())
        if (json.optString("result") != "ok") return null
        return json.optJSONObject("token_info")?.optString("app_token")?.ifBlank { null }
    }

    // ── Step 3：提交步数 ──────────────────────────────────────────────

    private fun postBandData(appToken: String, userId: String, steps: Int): Boolean {
        val bjTime = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("Asia/Shanghai")
        }
        val today = bjTime.format(Date())

        var dataJson = BAND_DATA_TEMPLATE
        // 与 mimotion 一致：找锚点值后全量字面替换
        dateRe.find(dataJson)?.let { m -> dataJson = dataJson.replace(m.groupValues[1], today) }
        stepRe.find(dataJson)?.let { m -> dataJson = dataJson.replace(m.groupValues[1], steps.toString()) }

        val body = "userid=$userId&last_sync_data_time=1597306380&device_type=0" +
            "&last_deviceid=DA932FFFFE8816E7&data_json=$dataJson"

        val t = System.currentTimeMillis()
        val url = "https://api-mifit-cn.huami.com/v1/data/band_data.json?&t=$t&r=${UUID.randomUUID()}"
        val conn = open(url, "POST")
        conn.setRequestProperty("apptoken", appToken)
        conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        conn.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }

        if (conn.responseCode != 200) return false
        val resp = JSONObject(conn.inputStream.bufferedReader().readText())
        return resp.optString("message") == "success"
    }

    // ── 底层工具 ─────────────────────────────────────────────────────

    private fun hmAesEncrypt(data: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(HM_AES_KEY.toByteArray(Charsets.UTF_8), "AES"),
            IvParameterSpec(HM_AES_IV.toByteArray(Charsets.UTF_8))
        )
        return cipher.doFinal(data)
    }

    private fun open(url: String, method: String): HttpURLConnection {
        return (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 10000
            readTimeout = 15000
            doInput = true
            if (method == "POST") doOutput = true
        }
    }

    @Suppress("unused")
    private fun readAll(stream: java.io.InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        stream.copyTo(out)
        return out.toByteArray()
    }
}
