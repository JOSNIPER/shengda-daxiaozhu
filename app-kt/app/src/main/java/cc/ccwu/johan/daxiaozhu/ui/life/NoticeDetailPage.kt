package cc.ccwu.johan.daxiaozhu.ui.life

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.WebView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import cc.ccwu.johan.daxiaozhu.MainState
import cc.ccwu.johan.daxiaozhu.net.NoticeClient
import cc.ccwu.johan.daxiaozhu.ui.common.DzxButton
import cc.ccwu.johan.daxiaozhu.ui.common.SubPageHeader
import cc.ccwu.johan.daxiaozhu.ui.theme.LocalBackdropEnabled
import cc.ccwu.johan.daxiaozhu.ui.theme.LocalDzxColors

/**
 * 公告正文阅读页 —— 应用内打开，不再跳系统浏览器。
 *
 * 用 WebView 渲染正文 HTML（学校公告里有图片、表格、附件样式，原生渲染成本太高），
 * 但只加载**提取出来的正文块**，不带导航栏、页脚、备案信息。
 * 样式用注入的 CSS 统一：字号跟随 App 的字体设置，深色模式跟着主题走。
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun NoticeDetailPage(state: MainState, notice: NoticeClient.Notice, onBack: () -> Unit) {
    val c = LocalDzxColors.current
    var html by remember(notice.url) { mutableStateOf<String?>(null) }
    var loading by remember(notice.url) { mutableStateOf(true) }

    LaunchedEffect(notice.url) {
        html = NoticeClient.fetchDetail(notice.url)
        loading = false
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(if (LocalBackdropEnabled.current) Color.Transparent else c.bg)
    ) {
        SubPageHeader("公告", onBack)

        // 标题区（正文里不含标题，标题在列表里，单独显示更清楚）
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 6.dp)) {
            Text(
                notice.title,
                fontSize = 19.sp,
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                color = c.text,
                lineHeight = 27.sp
            )
            if (notice.date.isNotBlank()) {
                Text(notice.date, fontSize = 12.sp, color = c.ter, modifier = Modifier.padding(top = 6.dp))
            }
        }

        Box(Modifier.fillMaxSize()) {
            when {
                loading -> CircularProgressIndicator(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    color = c.accent
                )

                html.isNullOrBlank() -> Column(
                    Modifier.fillMaxSize().padding(24.dp),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)
                ) {
                    Text("正文没能读到", fontSize = 14.sp, color = c.text)
                    Text(
                        "可能是网络不通，或这篇公告用了特殊排版。",
                        fontSize = 12.sp, color = c.sub
                    )
                    DzxButton(
                        text = "用浏览器打开",
                        primary = false,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            runCatching {
                                state.openInBrowser(notice.url)
                            }
                        }
                    )
                }

                else -> NoticeWebView(html = html!!, dark = c.isDark, fontScale = state.settings.fontScale)
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun NoticeWebView(html: String, dark: Boolean, fontScale: String) {
    val bodySize = when (fontScale) {
        "s" -> 14
        "l" -> 18
        else -> 16
    }
    val textColor = if (dark) "#EDEAE6" else "#2B2728"
    val subColor = if (dark) "#9E9A99" else "#6B6562"
    val linkColor = if (dark) "#B9A7AC" else "#6B5059"

    // 正文片段 + 统一排版。图片、表格都限制在屏幕宽度内，避免横向滚动。
    val full = """
        <!DOCTYPE html><html><head>
        <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0">
        <style>
          * { box-sizing: border-box; }
          body {
            margin: 0; padding: 4px 18px 48px;
            font-size: ${bodySize}px; line-height: 1.85;
            color: $textColor; background: transparent;
            -webkit-text-size-adjust: 100%;
            word-wrap: break-word;
          }
          p { margin: 0.85em 0; }
          img { max-width: 100% !important; height: auto !important; display: block; margin: 12px auto; }
          table { width: 100% !important; border-collapse: collapse; font-size: 0.92em; }
          td, th { padding: 6px 8px; border: 1px solid ${if (dark) "#3A3638" else "#E2DCD6"}; }
          a { color: $linkColor; text-decoration: none; }
          span { color: inherit !important; background: transparent !important; }
          .vsbcontent_start { margin-top: 0; }
        </style></head><body>$html</body></html>
    """.trimIndent()

    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            WebView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT
                )
                settings.javaScriptEnabled = false
                settings.domStorageEnabled = false
                settings.loadWithOverviewMode = true
                settings.useWideViewPort = true
                settings.builtInZoomControls = false
                settings.displayZoomControls = false
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                isVerticalScrollBarEnabled = false
                loadDataWithBaseURL(
                    "https://www.shengda.edu.cn/",
                    full,
                    "text/html",
                    "UTF-8",
                    null
                )
            }
        },
        update = { wv ->
            // 用户切换深色/字号后重新注入，避免"改了设置要退出重进"
            if (wv.tag != "$dark-$bodySize") {
                wv.tag = "$dark-$bodySize"
                wv.loadDataWithBaseURL(
                    "https://www.shengda.edu.cn/",
                    full,
                    "text/html",
                    "UTF-8",
                    null
                )
            }
        }
    )
}
