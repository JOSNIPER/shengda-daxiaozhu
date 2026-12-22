package cc.ccwu.johan.daxiaozhu

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import cc.ccwu.johan.daxiaozhu.net.CookieHttp
import cc.ccwu.johan.daxiaozhu.ui.theme.DaXiaoZhuTheme
import cc.ccwu.johan.daxiaozhu.ui.theme.LocalDzxColors

class WebActivity : ComponentActivity() {

    private var webView: WebView? = null
    private var desktopMode = false

    /** 🔴 安全：内置 WebView 只放行本校与学习通，Cookie 也只注入这两个域。 */
    private fun isAllowed(host: String?): Boolean {
        val h = (host ?: "").lowercase().trim().trimStart('.')
        return h == "shengda.edu.cn" || h.endsWith(".shengda.edu.cn") ||
            h == "chaoxing.com" || h.endsWith(".chaoxing.com")
    }

    private fun hostOf(url: String?): String = try {
        Uri.parse(url ?: "").host.orEmpty()
    } catch (_: Throwable) { "" }

    /** 白名单外的链接交系统浏览器，App 内 WebView 不加载、不注入 Cookie。 */
    private fun openInSystemBrowser(url: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (_: Throwable) { /* 没装浏览器就算了，不崩 */ }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        var url = intent.getStringExtra("url") ?: "https://i.chaoxing.com"
        val title = intent.getStringExtra("title") ?: "网页"

        // 入口 URL 校验：非白名单域名直接丢给系统浏览器，本页关闭
        if (!isAllowed(hostOf(url))) {
            openInSystemBrowser(url)
            finish()
            return
        }

        // 把原生登录后拿到的 Cookie 注入 WebView CookieManager（仅白名单域），免登录直达
        val wcm = CookieManager.getInstance()
        wcm.setAcceptCookie(true)
        // 🔴 2.2.29：先清掉 WebView 里的旧 Cookie 再注入。
        //    之前只做 add，WebView 残留的旧 space 会话 Cookie（spaceFidEnc/siteRole 等）
        //    会和刚注入的 _uid/vc3 冲突，i.chaoxing.com 判定会话失效 → 跳回登录页。
        //    清空后只保留原生会话，个人主页恢复免登录直达。
        wcm.removeAllCookies(null)
        wcm.flush()
        CookieHttp.cookieManager.cookieStore.cookies.forEach { c ->
            val dom = (c.domain ?: "").trim()
            if (dom.isNotBlank() && isAllowed(dom)) {
                val hostUrl = "https://${dom.trimStart('.')}/"
                wcm.setCookie(hostUrl, "${c.name}=${c.value}; domain=$dom; path=${c.path ?: "/"}")
            }
        }
        wcm.flush()

        setContent {
            DaXiaoZhuTheme {
                val c = LocalDzxColors.current
                var curTitle by remember { mutableStateOf(title) }
                var curHost by remember { mutableStateOf(hostOf(url)) }
                BackHandler {
                    val wv = webView
                    if (wv != null && wv.canGoBack()) {
                        wv.goBack()
                    } else {
                        finish()
                    }
                }
                Column(Modifier.fillMaxSize().background(c.bg)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(c.card)
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { finish() }) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "关闭", tint = c.text)
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                curTitle,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = c.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            // 🔴 安全：标题下显示当前域名，方便分辨真页与钓鱼页
                            Text(
                                curHost,
                                fontSize = 10.sp,
                                color = c.sub,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = {
                            desktopMode = !desktopMode
                            webView?.settings?.apply {
                                userAgentString = if (desktopMode) {
                                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/124.0.0.0 Safari/537.36"
                                } else {
                                    WebSettings.getDefaultUserAgent(this@WebActivity)
                                }
                                useWideViewPort = desktopMode
                                loadWithOverviewMode = desktopMode
                            }
                            webView?.reload()
                        }) {
                            Icon(Icons.Default.DesktopWindows, contentDescription = "电脑版", tint = c.sub)
                        }
                        IconButton(onClick = { webView?.reload() }) {
                            Icon(Icons.Default.Refresh, contentDescription = "刷新", tint = c.text)
                        }
                    }

                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.useWideViewPort = true
                                settings.loadWithOverviewMode = true
                                settings.builtInZoomControls = true
                                settings.displayZoomControls = false
                                wcm.setAcceptThirdPartyCookies(this, true)
                                webViewClient = object : WebViewClient() {
                                    /** 页面内跳转也守白名单：非本校/学习通链接交系统浏览器。 */
                                    override fun shouldOverrideUrlLoading(
                                        view: WebView?, request: WebResourceRequest?
                                    ): Boolean {
                                        val u = request?.url?.toString().orEmpty()
                                        if (u.startsWith("http://") || u.startsWith("https://")) {
                                            if (!isAllowed(hostOf(u))) {
                                                openInSystemBrowser(u)
                                                return true
                                            }
                                        }
                                        return false
                                    }

                                    override fun onPageFinished(view: WebView?, u: String?) {
                                        val pt = view?.title?.trim()
                                        if (!pt.isNullOrBlank()) curTitle = pt
                                        u?.let { curHost = hostOf(it) }
                                    }
                                }
                                loadUrl(url)
                                webView = this
                            }
                        }
                    )
                }
            }
        }
    }

    override fun onDestroy() {
        webView?.destroy()
        webView = null
        super.onDestroy()
    }
}
