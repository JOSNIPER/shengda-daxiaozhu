package cc.ccwu.johan.daxiaozhu.ui.life

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cc.ccwu.johan.daxiaozhu.MainState
import cc.ccwu.johan.daxiaozhu.net.NoticeClient
import cc.ccwu.johan.daxiaozhu.ui.common.DzxCard
import cc.ccwu.johan.daxiaozhu.ui.theme.LocalBackdropEnabled
import cc.ccwu.johan.daxiaozhu.ui.theme.LocalDzxColors

/**
 * 公告页（原「生活」页）。
 *
 * 一卡通余额功能已放弃：接入需要服务端换 token（client_secret 不能放客户端），
 * 且充值/挂失本来就得在完美校园里完成，不值得为一行余额引入服务端。
 *
 * 数据源：`https://www.shengda.edu.cn/xxgg.htm`，**公开页面，不需要登录**。
 */
@Composable
fun LifeScreen(state: MainState) {
    val c = LocalDzxColors.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (LocalBackdropEnabled.current) Color.Transparent else c.bg)
    ) {
        Text(
            text = "公告",
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            color = c.text,
            modifier = Modifier.padding(start = 18.dp, top = 14.dp, bottom = 10.dp)
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp)
                .padding(bottom = 24.dp)
        ) {
            NoticeBlock(state, limit = 30)
            Text(
                "内容来自学校官网「学校公告」栏目，点条目跳转浏览器查看原文。",
                fontSize = 11.sp, color = c.ter,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp)
            )
        }
    }
}

/** 公告列表：公开页面，无需登录。加载失败就明说，不装成"没有公告"。 */
@Composable
fun NoticeBlock(state: MainState, limit: Int = 6) {
    val c = LocalDzxColors.current
    var items by remember { mutableStateOf<List<NoticeClient.Notice>>(emptyList()) }
    var failed by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        val r = runCatching { NoticeClient.fetch() }
        items = r.getOrDefault(emptyList())
        failed = r.isFailure || items.isEmpty()
        loading = false
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when {
            loading -> DzxCard {
                Text("加载中…", fontSize = 12.sp, color = c.ter, modifier = Modifier.padding(16.dp))
            }

            failed -> DzxCard {
                Column(
                    Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text("公告暂时读不到", fontSize = 13.sp, color = c.text)
                    Text("可能是网络不通或学校站点维护，稍后再试。", fontSize = 11.sp, color = c.ter)
                }
            }

            // 每条公告一张扁长卡片：标题一行、日期一行，整卡可点
            else -> items.take(limit).forEach { n ->
                DzxCard {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clickable {
                                // 应用内阅读，不跳系统浏览器
                                state.noticeDetail = n
                                state.subPage = cc.ccwu.johan.daxiaozhu.SubPage.NOTICE
                            }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                n.title, fontSize = 13.sp, color = c.text,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text("›", fontSize = 16.sp, color = c.ter, modifier = Modifier.padding(start = 6.dp))
                        }
                        if (n.date.isNotBlank()) {
                            Text(n.date, fontSize = 11.sp, color = c.ter)
                        }
                    }
                }
            }
        }
    }
}
