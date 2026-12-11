package cc.ccwu.johan.daxiaozhu.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * 校历来源配置。
 *
 * 🔴 学校官网「校历信息」栏目的校历是一张图片，没有结构化接口。旧 WebView 版
 *    （app.js CAL_OFFICIAL_URL）也是每学期人工把通知地址抄进代码。这里照做：
 *    换学期只改下面三行，不用改界面代码。
 *
 * 当前：2026–2027 学年第一学期
 *   文章：https://www.shengda.edu.cn/info/1069/67602.htm
 *   图片：该文章正文里的校历原图（orisrc）
 */
object CalendarConfig {

    /** 官网原文地址（校历页底部「查看官方原文」跳这里）。 */
    const val OFFICIAL_URL = "https://www.shengda.edu.cn/info/1069/67602.htm"

    /**
     * 校历图片直链。取自上面文章正文 <img> 的 orisrc（原图，1314×1776）。
     * 换学期时：打开新学期那篇文章 → 复制正文校历图的原图地址 → 替换这一行。
     */
    const val IMAGE_URL =
        "https://www.shengda.edu.cn/__local/7/45/46/177837C5120BAE15CF20E2F8F15_66D0D761_5C2C0.png"

    /** 页面标题，显示在校历图上方。 */
    const val TITLE = "2026–2027 学年第一学期校历"

    /** 图片缓存有效期：校历一学期基本不变，7 天足够，避免每次进页面都下载。 */
    private const val CACHE_TTL_MS = 7L * 24 * 3600 * 1000

    private fun cacheFile(ctx: Context): File =
        File(ctx.filesDir, "calendar_" + IMAGE_URL.hashCode() + ".png")

    /**
     * 读校历图：优先用未过期缓存，否则联网下载并落盘。
     * @param force 忽略缓存强制重下（用户点「重新加载」时传 true）
     * @return 位图；失败返回 null（调用方显示重试 + 官方原文入口，不编造内容）
     */
    fun loadBitmap(ctx: Context, force: Boolean = false): Bitmap? {
        val f = cacheFile(ctx)
        val fresh = f.exists() && (System.currentTimeMillis() - f.lastModified() < CACHE_TTL_MS)
        if (!force && fresh) {
            BitmapFactory.decodeFile(f.absolutePath)?.let { return it }
        }
        if (force && f.exists()) f.delete()
        val downloaded = download(IMAGE_URL)
        if (downloaded != null) {
            runCatching {
                f.outputStream().use { out ->
                    downloaded.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
            }
            return downloaded
        }
        // 下载失败但本地有旧缓存：退回旧图，总比空白强
        if (f.exists()) BitmapFactory.decodeFile(f.absolutePath)?.let { return it }
        return null
    }

    private fun download(url: String): Bitmap? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 20_000
                instanceFollowRedirects = true
                // 学校站点对空 UA 可能返回 403
                setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36"
                )
                setRequestProperty("Referer", OFFICIAL_URL)
            }
            if (conn.responseCode !in 200..299) return null
            conn.inputStream.use { BitmapFactory.decodeStream(it) }
        } catch (_: Throwable) {
            null
        } finally {
            conn?.disconnect()
        }
    }
}
