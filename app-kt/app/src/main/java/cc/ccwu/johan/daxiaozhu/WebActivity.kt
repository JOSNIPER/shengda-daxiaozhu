package cc.ccwu.johan.daxiaozhu

import android.annotation.SuppressLint
import android.os.Bundle
import android.webkit.CookieManager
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

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val url = intent.getStringExtra("url") ?: "https://i.chaoxing.com"
        val title = intent.getStringExtra("title") ?: "网页"

        // 把原生登录后拿到的 Cookie 注入 Android WebView CookieManager，免登录直达
        val wcm = CookieManager.getInstance()
        wcm.setAcceptCookie(true)
        CookieHttp.cookieManager.cookieStore.cookies.forEach { c ->
            val dom = (c.domain ?: "").trim()
            if (dom.isNotBlank()) {
                val hostUrl = "https://${dom.trimStart('.')}/"
                wcm.setCookie(hostUrl, "${c.name}=${c.value}; domain=$dom; path=${c.path ?: "/"}")
            }
        }
        wcm.flush()

        setContent {
            DaXiaoZhuTheme {
                val c = LocalDzxColors.current
                var curTitle by remember { mutableStateOf(title) }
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
                        Text(
                            curTitle,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = c.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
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
                                    override fun onPageFinished(view: WebView?, u: String?) {
                                        val pt = view?.title?.trim()
                                        if (!pt.isNullOrBlank()) curTitle = pt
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
