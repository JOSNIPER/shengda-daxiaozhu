package cc.ccwu.johan.daxiaozhu.ui.study

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cc.ccwu.johan.daxiaozhu.MainState
import cc.ccwu.johan.daxiaozhu.MainTab
import cc.ccwu.johan.daxiaozhu.SubPage
import cc.ccwu.johan.daxiaozhu.data.ScheduleUtils
import cc.ccwu.johan.daxiaozhu.ui.common.DzxCard
import cc.ccwu.johan.daxiaozhu.ui.common.DzxChip
import cc.ccwu.johan.daxiaozhu.ui.common.MajorSegmentedBar
import cc.ccwu.johan.daxiaozhu.ui.common.SegmentedGlass
import cc.ccwu.johan.daxiaozhu.ui.theme.DzxPalette
import cc.ccwu.johan.daxiaozhu.ui.theme.LocalBackdropEnabled
import cc.ccwu.johan.daxiaozhu.ui.theme.LocalDzxColors
import kotlinx.coroutines.launch

/**
 * 学期排序键：学年起始年 × 10 + 学期序号（第一学期=1，第二学期=2）。
 * 用于把「2025-2026 学年 第二学期」这类字符串按 大一上→大四 的时间正序排。
 * 对齐旧版 app.js:2982 的 sortKey = y0 * 10 + t0。
 */
private fun gradeTermKey(term: String): Int {
    val y = Regex("(\\d{4})\\s*[-–—]\\s*\\d{4}").find(term)?.groupValues?.get(1)?.toIntOrNull()
        ?: Regex("(\\d{4})").find(term)?.groupValues?.get(1)?.toIntOrNull()
        ?: 0
    val half = when {
        term.contains("第二学期") || term.contains("下") -> 2
        else -> 1
    }
    return y * 10 + half
}

/**
 * 学期短标签：「2025-2026 学年 第二学期」→「25~26下」。
 * 用户要求横轴/筛选条统一写成「25~26上 / 25~26下」这种形式。
 */
private fun gradeTermShort(term: String): String {
    val m = Regex("(\\d{4})\\s*[-–—]\\s*(\\d{4})").find(term)
    val yearPart = if (m != null) {
        m.groupValues[1].takeLast(2) + "~" + m.groupValues[2].takeLast(2)
    } else {
        term.replace("学年", "").replace(" ", "").take(7)
    }
    val half = when {
        term.contains("第二学期") -> "下"
        term.contains("第一学期") -> "上"
        else -> ""
    }
    return yearPart + half
}

/** 成绩分色，对齐 V1.0：≥85 绿、60–84 橙、<60 红（深色模式用同色系的亮版）。 */
private fun scoreColor(score: String, c: DzxPalette): Color {
    val n = score.trim().toDoubleOrNull() ?: return c.text
    return when {
        n >= 85f -> if (c.isDark) Color(0xFF55D39A) else Color(0xFF1F8A5B)
        n >= 60f -> if (c.isDark) Color(0xFFE8B559) else Color(0xFFB07A12)
        else -> c.danger
    }
}

@Composable
fun StudyScreen(state: MainState) {
    val c = LocalDzxColors.current
    // 🔧 2.3.0 外校模式 / ext 版：没有教务课程/成绩，学习页只留「学习通」
    val external = state.settings.externalMode || cc.ccwu.johan.daxiaozhu.data.EXT_EDITION

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (LocalBackdropEnabled.current) Color.Transparent else c.bg)
    ) {
        Text(
            text = "学习",
            fontSize = 30.sp,
            fontWeight = FontWeight.Bold,
            color = c.text,
            modifier = Modifier.padding(start = 18.dp, top = 14.dp, bottom = 10.dp)
        )

        if (external) {
            // 外校模式：单 tab 也保持同一套胶囊视觉，但不可切换
            MajorSegmentedBar(
                items = listOf("学习通"),
                selectedIndex = 0,
                onSelect = {},
                modifier = Modifier.padding(horizontal = 14.dp).padding(bottom = 12.dp),
                glass = SegmentedGlass.GLASS,
                backdrop = LocalBackdropEnabled.current
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 14.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ChaoxingTab(state)
            }
        } else {
            // 🔧 2.2.29：学习通移到最左 →「学习通 / 课程 / 成绩」，整页支持左右滑动。
            //   studyTab 与 pager 双向同步：点标签跳页、滑动也更新标签选中态。
            val pagerState = rememberPagerState(initialPage = state.studyTab, pageCount = { 3 })
            val scope = rememberCoroutineScope()
            // pager 是唯一权威：页面滑动/动画落位后同步 studyTab。
            LaunchedEffect(pagerState.currentPage) { state.studyTab = pagerState.currentPage }
            // 外部（如学习通登录成功）直接改 studyTab 时，把 pager 带过去。
            // 用 targetPage 判断，避免动画进行中被旧值回滚。
            LaunchedEffect(state.studyTab) {
                if (pagerState.targetPage != state.studyTab) {
                    pagerState.animateScrollToPage(state.studyTab)
                }
            }

            MajorSegmentedBar(
                items = listOf("学习通", "课程", "成绩"),
                selectedIndex = state.studyTab,
                onSelect = { idx ->
                    // 同步写 studyTab 并驱动 pager；targetPage 会让 external effect 视为已到位。
                    state.studyTab = idx
                    scope.launch { pagerState.animateScrollToPage(idx) }
                },
                modifier = Modifier.padding(horizontal = 14.dp).padding(bottom = 12.dp),
                glass = SegmentedGlass.GLASS,
                backdrop = LocalBackdropEnabled.current
            )

            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) { page ->
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp)
                        .padding(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    when (page) {
                        0 -> ChaoxingTab(state)
                        1 -> CoursesTab(state)
                        else -> GradesTab(state)
                    }
                }
            }
        }
    }
}

@Composable
private fun CoursesTab(state: MainState) {
    val c = LocalDzxColors.current
    val visible = state.courses.filter { it.code !in state.settings.hiddenCodes }
    val grouped = remember(visible) { visible.groupBy { it.name } }

    if (grouped.isEmpty()) {
        DzxCard {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("还没有课程", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                Text("绑定教务账号后会自动同步本学期课程。", fontSize = 13.sp, color = c.sub)
            }
        }
        return
    }

    DzxCard {
        Column(Modifier.padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            grouped.forEach { (name, list) ->
                val first = list.first()
                val weeklySlots = list.sumOf { it.slots.size }
                var open by remember(name) { mutableStateOf(false) }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.rowBg)
                        .clickable { open = !open }
                        .padding(horizontal = 12.dp, vertical = 12.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .width(4.dp)
                                .height(20.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(state.courseColor(name))
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            name,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium,
                            color = c.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            "${first.teacher.ifBlank { "—" }} · ${weeklySlots}节/周",
                            fontSize = 12.sp,
                            color = c.sub
                        )
                    }
                    if (open) {
                        Spacer(Modifier.height(8.dp))
                        list.forEach { item ->
                            Text(
                                "教室：${item.room.ifBlank { "—" }} · 周次：${ScheduleUtils.weeksText(item.weeks)}",
                                fontSize = 12.sp,
                                color = c.sub
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GradesTab(state: MainState) {
    val c = LocalDzxColors.current
    // 学期按时间正序（大一上 → 大四），筛选条也照这个顺序。
    val terms = remember(state.grades) {
        state.grades.map { it.term }.distinct().sortedBy { gradeTermKey(it) }
    }
    var selectedTerm by remember { mutableStateOf<String?>(null) }
    val visibleGrades = remember(state.grades, selectedTerm) {
        if (selectedTerm == null) state.grades else state.grades.filter { it.term == selectedTerm }
    }
    // 筛选后的列表也按时间正序分组（LinkedHashMap 保留插入顺序）。
    val grouped = remember(visibleGrades) {
        visibleGrades.sortedBy { gradeTermKey(it.term) }.groupBy { it.term }
    }

    // 🔴 趋势图基于**全部**成绩，不随下方学期筛选变化 —— 它代表整个大学的走向。
    //    之前用 grouped（受筛选影响），选某一学期后只剩 1 个点，size>=2 不成立就整块消失。
    val termPoints = remember(state.grades) {
        state.grades.groupBy { it.term }
            .entries.sortedBy { gradeTermKey(it.key) }
            .mapNotNull { (term, items) ->
                var sumW = 0.0
                var sumC = 0.0
                items.forEach { g ->
                    val gpa = g.gpa.toDoubleOrNull()
                    val cr = g.credit.toDoubleOrNull()
                    if (gpa != null && cr != null && cr > 0) {
                        sumW += gpa * cr
                        sumC += cr
                    }
                }
                if (sumC > 0) term to (sumW / sumC) else null
            }
    }

    // 只要有一个学期就显示趋势（单学期时画一个点，不再整块隐藏）。
    if (termPoints.isNotEmpty()) {
        DzxCard {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("绩点趋势", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                    val latest = termPoints.last().second
                    Text("最新 ${"%.2f".format(latest)}", fontSize = 12.sp, color = c.accent, fontWeight = FontWeight.SemiBold)
                }
                val accent = c.accent
                val minG = (termPoints.minOf { it.second } - 0.3).coerceAtLeast(0.0)
                val maxG = (termPoints.maxOf { it.second } + 0.2).coerceAtLeast(minG + 0.5)
                Canvas(modifier = Modifier.fillMaxWidth().height(90.dp).padding(horizontal = 12.dp, vertical = 8.dp)) {
                    val stepX = if (termPoints.size > 1) size.width / (termPoints.size - 1) else 0f
                    val startX = if (termPoints.size == 1) size.width / 2f else 0f
                    val pts = termPoints.mapIndexed { idx, (_, v) ->
                        val ratio = ((v - minG) / (maxG - minG)).toFloat().coerceIn(0f, 1f)
                        Offset(startX + idx * stepX, size.height * (1f - ratio))
                    }
                    if (pts.size > 1) {
                        val path = Path()
                        pts.forEachIndexed { idx, pt ->
                            if (idx == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
                        }
                        drawPath(path, color = accent, style = Stroke(width = 5f, cap = StrokeCap.Round))
                    }
                    pts.forEach { pt ->
                        drawCircle(color = Color.White, radius = 9f, center = pt)
                        drawCircle(color = accent, radius = 6f, center = pt)
                    }
                }
                // 横轴标签：25~26上 / 25~26下，按时间正序从左到右。
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    termPoints.forEach { (term, v) ->
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("%.2f".format(v), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                            Text(gradeTermShort(term), fontSize = 9.sp, color = c.sub, maxLines = 1)
                        }
                    }
                }
            }
        }
    }

    // 学期分类筛选条（整行右对齐，与下方列表的学期标题对齐）
    if (terms.isNotEmpty()) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(null to "全部").plus(terms.map { it to gradeTermShort(it) }).forEach { (term, label) ->
                DzxChip(text = label, selected = selectedTerm == term, onClick = { selectedTerm = term })
            }
        }
    }

    grouped.forEach { (term, items) ->
        Text(term, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.sub, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
        DzxCard {
            Column(Modifier.padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                items.forEach { g ->
                    var open by remember(g.term + g.name) { mutableStateOf(false) }
                    val gpaNum = g.gpa.toDoubleOrNull()
                    val gpaWarn = gpaNum != null && gpaNum > 0 && gpaNum < 2
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(c.rowBg)
                            .clickable { open = !open }
                            .padding(horizontal = 12.dp, vertical = 12.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                g.name,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                color = c.text,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            // 绩点 < 2 标红加粗（对齐 V1.0 的 gpa-warn）
                            Text(
                                "绩点 ${g.gpa}",
                                fontSize = 12.sp,
                                color = if (gpaWarn) c.danger else c.sub,
                                fontWeight = if (gpaWarn) FontWeight.SemiBold else FontWeight.Normal
                            )
                            Spacer(Modifier.width(10.dp))
                            // 分数按高低分色：≥85 绿 / 60–84 橙 / <60 红
                            Text(
                                g.score,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = scoreColor(g.score, c)
                            )
                        }
                        if (open) {
                            Spacer(Modifier.height(6.dp))
                            Text("学分 ${g.credit} · ${g.examType} · ${g.term}", fontSize = 12.sp, color = c.sub)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OverviewMetric(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    val c = LocalDzxColors.current
    Column(
        modifier = modifier.clip(RoundedCornerShape(10.dp)).background(c.rowBg).padding(horizontal = 10.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(value, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = color)
        Text(label, fontSize = 10.sp, color = c.sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun ChaoxingAction(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val c = LocalDzxColors.current
    val background = if (primary) c.accent else c.rowBg
    val foreground = if (primary) c.onAccent else c.text
    Column(
        modifier = modifier
            .height(68.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(background)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(icon, contentDescription = null, tint = foreground, modifier = Modifier.size(20.dp))
        Spacer(Modifier.height(4.dp))
        Text(
            title,
            fontSize = 11.sp,
            color = foreground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ChaoxingTab(state: MainState) {
    val c = LocalDzxColors.current
    val scope = rememberCoroutineScope()
    // 课程进度按 courseId 对齐，显示在每门课「进入」左边；按钮也用得到已读门数
    val progressByCourse = state.cxData?.progresses?.associateBy { it.courseId }.orEmpty()

    if (state.cxPhone.isBlank()) {
        DzxCard {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("绑定学习通", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = c.text)
                Text("绑定后可在本地扫描全部课程的待办作业、一键刷新进度，并免登录直达学习通网页。", fontSize = 13.sp, color = c.sub, lineHeight = 19.sp)
                Button(
                    onClick = {
                        state.currentTab = MainTab.ME
                        state.subPage = SubPage.ACCOUNTS
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("去账号管理绑定")
                }
            }
        }
        return
    }

    // 三个操作收进同一操作栏，等宽对齐；同步用强调色，其余保持轻量。
    DzxCard {
        Row(
            Modifier.fillMaxWidth().padding(8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ChaoxingAction(
                title = if (state.cxScanning) "正在同步" else "同步数据",
                icon = Icons.Outlined.Sync,
                primary = true,
                enabled = !state.cxScanning,
                modifier = Modifier.weight(1f)
            ) {
                scope.launch {
                    val res = state.rescanCx()
                    res.onSuccess { state.showToast(it) }
                        .onFailure { state.showToast(it.message ?: "刷新失败") }
                }
            }
            ChaoxingAction(
                title = if (state.cxProgressBusy) "刷新中" else "刷新进度",
                icon = Icons.Outlined.MenuBook,
                enabled = !state.cxProgressBusy && state.cxData?.courses?.isNotEmpty() == true,
                modifier = Modifier.weight(1f),
                onClick = { state.refreshCxProgressInBackground() }
            )
            ChaoxingAction(
                title = "个人主页",
                icon = Icons.Outlined.OpenInBrowser,
                modifier = Modifier.weight(1f),
                onClick = { state.openWeb("https://i.chaoxing.com", "学习通") }
            )
        }
    }

    if (state.cxScanning) {
        DzxCard {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    state.cxProgressText.ifBlank { "正在加载学习通课程…" },
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = c.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (state.cxProgressTotal > 0) {
                    val progress = (state.cxProgressCurrent.toFloat() / state.cxProgressTotal.toFloat()).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)),
                        color = c.accent,
                        trackColor = c.fill
                    )
                } else {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(999.dp)),
                        color = c.accent,
                        trackColor = c.fill
                    )
                }
            }
        }
    }

    if (state.cxProgressBusy) {
        DzxCard {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    state.cxProgressBusyText.ifBlank { "正在刷新进度…" },
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = c.accent,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }

    val data = state.cxData
    if (data == null) {
        if (!state.cxScanning) {
            DzxCard {
                Column(Modifier.padding(18.dp)) {
                    Text("暂无缓存数据，点击上方「重新检查」拉取作业与课程。", fontSize = 13.sp, color = c.sub)
                }
            }
        }
        return
    }

    val pendingWorks = data.works.filter { it.bucket != "done" }
    val urgentWorks = pendingWorks.count { it.bucket == "urgent" }
    val completedCourses = data.progresses.count { it.hasRatio && it.total > 0 && it.done >= it.total }
    val ageMinutes = ((System.currentTimeMillis() - data.updatedAt) / 60_000L).coerceAtLeast(0L)
    val updatedLabel = when {
        data.updatedAt <= 0L -> "尚未同步"
        ageMinutes < 1 -> "刚刚同步"
        ageMinutes < 60 -> "$ageMinutes 分钟前同步"
        ageMinutes < 24 * 60 -> "${ageMinutes / 60} 小时前同步"
        else -> "${ageMinutes / (24 * 60)} 天前同步"
    }

    // 先给出账户的整体状态，用户打开页面就能判断是否有待办、签到或过期数据。
    DzxCard {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("学习通概览", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                // 2.2.29：同步时间跟课程数放同一行，跟在课程数后面
                Text("${data.courses.size} 门课程  ·  $updatedLabel", fontSize = 12.sp, color = c.sub)
            }
            // 2.2.30：同步失败（风控/登录过期等）时持续提示，避免把旧数据误当成刚刷新成功
            state.cxLastSyncError?.let { err ->
                Column(
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .background(c.danger.copy(alpha = 0.10f)).padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text("本次同步未完成：$err", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.danger, lineHeight = 17.sp)
                    Text("当前显示的是上次同步的数据（$updatedLabel）", fontSize = 11.sp, color = c.sub)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OverviewMetric("待办", pendingWorks.size.toString(), if (urgentWorks > 0) c.danger else c.accent, Modifier.weight(1f))
                OverviewMetric("课程完成", "$completedCourses/${data.progresses.size}", c.accent, Modifier.weight(1f))
            }
        }
    }

    if (data.failed.isNotEmpty()) {
        DzxCard {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("有 ${data.failed.distinct().size} 门课程暂未读取完整", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.danger)
                Text("其他课程仍可正常查看。点「重新检查」重试；未读到的数据不会按 0 项处理。", fontSize = 12.sp, color = c.sub, lineHeight = 17.sp)
            }
        }
    }

    // 2.2.29：按要求隐藏签到模块（日常用不到）

    // 大分类按钮：课程 / 作业（2.2.29：按用户要求互换，课程在前）
    MajorSegmentedBar(
        items = listOf("课程", "作业"),
        selectedIndex = state.cxTab,
        onSelect = { state.cxTab = it },
        glass = SegmentedGlass.GLASS,
        backdrop = LocalBackdropEnabled.current
    )

    // cxTab：0=课程（默认），1=作业
    if (state.cxTab == 1) {
        // 待交作业按剩余时间升序：最急的在最上面。解析不出时间的排最后。
        val pending = data.works.filter { it.bucket != "done" }
            .sortedBy { it.leftHours ?: Double.MAX_VALUE }
        val done = data.works.filter { it.bucket == "done" }
        if (pending.isEmpty()) {
            DzxCard {
                Column(Modifier.padding(16.dp)) {
                    Text("暂无待交作业", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = c.text)
                }
            }
        } else {
            DzxCard {
                Column(Modifier.padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    pending.forEach { w ->
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
                                .clip(RoundedCornerShape(12.dp)).background(c.rowBg)
                                .clickable { state.openWeb(w.url, w.courseTitle) }
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(w.title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = c.text, modifier = Modifier.weight(1f))
                                // 🔧 2.2.2beta3：四级优先级
                                //   <1天「紧急」红 / <3天「较急」橙 / <7天「提醒」主色 / 其余不标
                                when (w.bucket) {
                                    "urgent" -> Text("紧急", fontSize = 10.sp, color = c.danger, fontWeight = FontWeight.Bold)
                                    "soon" -> Text(
                                        "较急", fontSize = 10.sp, fontWeight = FontWeight.Bold,
                                        color = if (c.isDark) Color(0xFFE8B559) else Color(0xFFB07A12)
                                    )
                                    "remind" -> Text(
                                        "提醒", fontSize = 10.sp, fontWeight = FontWeight.Bold,
                                        color = c.accent
                                    )
                                }
                            }
                            Text(
                                // 用 leftPretty（「3 天 5 小时」）而不是原始的「158 小时 9 分钟」
                                listOfNotNull(
                                    w.courseTitle,
                                    w.status,
                                    w.leftPretty.takeIf { it.isNotBlank() }
                                ).joinToString(" · "),
                                fontSize = 12.sp, color = c.sub
                            )
                        }
                    }
                }
            }
        }
        if (done.isNotEmpty()) {
            var showDone by remember { mutableStateOf(false) }
            Text(
                if (showDone) "收起已完成作业（${done.size}）" else "查看已完成作业（${done.size}）",
                fontSize = 12.sp, color = c.sub,
                modifier = Modifier.padding(start = 4.dp).clickable { showDone = !showDone }
            )
            if (showDone) {
                DzxCard {
                    Column(Modifier.padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        done.forEach { w ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
                                    .clip(RoundedCornerShape(12.dp)).background(c.rowBg)
                                    .clickable { state.openWeb(w.url, w.courseTitle) }
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("${w.courseTitle} · ${w.title}", fontSize = 13.sp, color = c.sub, modifier = Modifier.weight(1f))
                                Text(w.status, fontSize = 11.sp, color = c.ter)
                            }
                        }
                    }
                }
            }
        }
    } else {
        var showAllCourses by remember { mutableStateOf(false) }
        var courseQuery by remember(data.courses) { mutableStateOf("") }
        val nowSec = System.currentTimeMillis() / 1000L
        val recent = data.courses.filter { it.createTimeSec == 0L || (nowSec - it.createTimeSec) < 200 * 86400L }
        val baseCourses = if (showAllCourses || recent.isEmpty() || courseQuery.isNotBlank()) data.courses else recent
        val showing = baseCourses.filter { it.title.contains(courseQuery.trim(), ignoreCase = true) }
        val olderCount = data.courses.size - recent.size

        DzxSearchField(
            value = courseQuery,
            onValueChange = { courseQuery = it },
            placeholder = "搜索课程"
        )

        DzxCard {
            Column(Modifier.padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (showing.isEmpty()) {
                    Text(
                        if (courseQuery.isBlank()) "暂无课程" else "没有匹配的课程",
                        fontSize = 13.sp, color = c.sub,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                    )
                }
                showing.forEach { crs ->
                    val progress = progressByCourse[crs.courseId]
                    val isComplete = progress?.let { it.hasRatio && it.total > 0 && it.pending == 0 } == true
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)
                            .clip(RoundedCornerShape(12.dp)).background(c.rowBg)
                            .clickable { state.openWeb(crs.url, crs.title) }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(crs.title, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            // 固定保留这一行：同步前后课程条高度不变；只写 15/15 这类进度文字，不放进度条。
                            Text(
                                progress?.label ?: "—/—",
                                fontSize = 11.sp,
                                color = if (isComplete) c.accent else c.sub
                            )
                        }
                        Text(if (isComplete) "已完成" else "进入 ›", fontSize = 12.sp, color = if (isComplete) c.accent else c.sub, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        }
        if (olderCount > 0 && recent.isNotEmpty()) {
            Text(
                if (showAllCourses) "收起半年以前课程（$olderCount 门）" else "查看全部课程（另有 $olderCount 门更早课程）",
                fontSize = 12.sp, color = c.accent,
                modifier = Modifier.padding(start = 4.dp).clickable { showAllCourses = !showAllCourses }
            )
        }
    }
}

/** 和全局 DzxBindField 同款：扁平小圆角、上/下小字、44dp 高，不用 Material 浮动 label。 */
@Composable
private fun DzxSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    val c = LocalDzxColors.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(c.card)
            .border(1.dp, c.lineStrong, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        if (value.isEmpty()) {
            Text(placeholder, fontSize = 13.sp, color = c.ter, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(fontSize = 13.sp, color = c.text, lineHeight = 19.sp),
            cursorBrush = SolidColor(c.accent),
            modifier = Modifier.fillMaxWidth()
        )
    }
}
