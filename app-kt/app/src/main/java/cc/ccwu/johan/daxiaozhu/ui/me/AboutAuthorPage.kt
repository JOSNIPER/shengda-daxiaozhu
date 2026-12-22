package cc.ccwu.johan.daxiaozhu.ui.me

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cc.ccwu.johan.daxiaozhu.BuildConfig
import cc.ccwu.johan.daxiaozhu.MainState
import cc.ccwu.johan.daxiaozhu.R
import cc.ccwu.johan.daxiaozhu.ui.common.DzxCard
import cc.ccwu.johan.daxiaozhu.ui.common.SubPageHeader
import cc.ccwu.johan.daxiaozhu.ui.theme.LocalBackdropEnabled
import cc.ccwu.johan.daxiaozhu.ui.theme.LocalDzxColors

/**
 * 关于作者与更新（2.2.30：从底部浮窗改为独立页面）。
 *
 * 更新记录集中放在这里，按版本倒序展示；2.2.28 起的更新都保留。
 */
@Composable
fun AboutAuthorPage(state: MainState, onBack: () -> Unit) {
    val c = LocalDzxColors.current
    Column(Modifier.fillMaxSize().background(if (LocalBackdropEnabled.current) Color.Transparent else c.bg)) {
        SubPageHeader("关于作者与更新", onBack)
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 作者卡
            DzxCard {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier.size(46.dp).clip(CircleShape).background(c.accent),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = androidx.compose.ui.res.painterResource(R.drawable.author_avatar),
                            contentDescription = "作者头像",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.size(46.dp).clip(CircleShape)
                        )
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("JOSNIPER", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = c.text)
                        Text("独立开发者", fontSize = 12.sp, color = c.sub)
                    }
                }
            }

            // 版本：直接读 BuildConfig，避免每次发版忘记改这里的硬编码。
            DzxCard {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("版本", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.sub)
                    Text(
                        "达小助 v${BuildConfig.VERSION_NAME}（code ${BuildConfig.VERSION_CODE}）· Kotlin + Jetpack Compose 原生重构版",
                        fontSize = 13.sp,
                        color = c.text
                    )
                }
            }

            // 链接（GitHub 仓库 / 作者主页）
            DzxCard {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("链接", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.sub)
                    listOf(
                        Triple("GitHub 开源仓库", "github.com/JOSNIPER/shengda-daxiaozhu", "https://github.com/JOSNIPER/shengda-daxiaozhu"),
                        Triple("作者主页", "johan.ccwu.cc", "https://johan.ccwu.cc/")
                    ).forEach { (title, sub, url) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(c.fill)
                                .clickable { state.openWeb(url, title) }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                Text(title, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = c.text)
                                Text(sub, fontSize = 11.sp, color = c.sub)
                            }
                            Text("↗", fontSize = 14.sp, color = c.accent)
                        }
                    }
                }
            }

            // 更新记录（2.2.28 起）
            Text(
                "更新记录",
                fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.sub,
                modifier = Modifier.padding(start = 2.dp)
            )
            ReleaseCard(
                version = "v${BuildConfig.VERSION_NAME}",
                tag = "当前版本",
                items = listOf(
                    "默认学期总周数由 16 周改为 18 周",
                    "关于作者与更新改为独立页面，不再用底部浮窗",
                    "同步被风控拦截或失败时，概览会持续提示当前显示的是上次同步的数据",
                    "项目分层解耦：数据模型与配色下沉 data 层，学习通同步规则抽到 domain 层",
                    "清理失效的活动列表作业抓取代码，修复同步偶发显示 0 项待办的问题",
                    "关于页更新记录补齐 2.2.28 起的全部更新"
                )
            )
            ReleaseCard(
                version = "v2.2.29",
                tag = null,
                items = listOf(
                    "学习页改为「学习通 / 课程 / 成绩」三段，可左右滑动切换",
                    "学习通页的课程与作业分类互换位置",
                    "学习通概览同步时间移到课程数后面；「章节进度」改名为「刷新进度」；隐藏签到模块",
                    "微调主题背景，让浅色主题下卡片轮廓更清晰",
                    "修复个人主页打开后跳到登录页的问题（清理 WebView 残留旧 Cookie）",
                    "修复作业抓取被误判为 0 项的问题，恢复真实作业读取"
                )
            )
            ReleaseCard(
                version = "v2.2.28",
                tag = null,
                items = listOf(
                    "「出门散个步」新增刷步记录，手动和自动刷的结果都能查，失败也留痕",
                    "修复每日自动刷成功后「上次步数」不更新，并防止闹钟断链",
                    "修复章节进度反复刷新后越刷越少的问题",
                    "修复首次同步被误判成空课表、登录过期被当成 0 门课程的问题",
                    "账号密码、Cookie 与个人信息改为本机加密保存，密钥不可导出",
                    "学习通页面按钮与课程搜索框统一为全局风格"
                )
            )

            // 免责声明
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(c.fill).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("说明", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.sub)
                Text(
                    "本应用是纯只读的校园工具，直接读取教务与学习通公开页面，绝不代替你提交任何教务、考试或签到操作。数据仅保存在本机，换机或升级前可在「我的 → 备份数据与导入」导出 JSON 恢复。",
                    fontSize = 12.sp, color = c.text, lineHeight = 18.sp
                )
            }
        }
    }
}

@Composable
private fun ReleaseCard(version: String, tag: String?, items: List<String>) {
    val c = LocalDzxColors.current
    DzxCard {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(version, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                if (tag != null) {
                    Text(
                        tag,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium,
                        color = c.accent,
                        modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(c.fill)
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            items.forEach {
                Text("· $it", fontSize = 12.sp, color = c.text, lineHeight = 18.sp)
            }
        }
    }
}
