package cc.ccwu.johan.daxiaozhu.ui.schedule

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.interaction.MutableInteractionSource

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cc.ccwu.johan.daxiaozhu.MainState
import cc.ccwu.johan.daxiaozhu.NextBannerState
import cc.ccwu.johan.daxiaozhu.data.CustomCourse
import cc.ccwu.johan.daxiaozhu.data.CustomEvent
import cc.ccwu.johan.daxiaozhu.data.ScheduleUtils
import cc.ccwu.johan.daxiaozhu.ui.common.DzxModePill
import cc.ccwu.johan.daxiaozhu.ui.theme.LocalBackdropEnabled
import cc.ccwu.johan.daxiaozhu.ui.theme.LocalDzxColors
import cc.ccwu.johan.daxiaozhu.ui.theme.mutedOnDark
import cc.ccwu.johan.daxiaozhu.ui.theme.parseHexColor
import kotlinx.coroutines.launch
import java.util.Calendar

private data class BlockRenderData(
    val startP: Int,
    val span: Int,
    val name: String,
    val room: String,
    val teacher: String,
    val bg: Color,
    val badge: String,
    val isCustomCourse: Boolean = false,
    val isCustomEvent: Boolean = false,
    val rawCustomCourse: CustomCourse? = null,
    val rawCustomEvent: CustomEvent? = null,
    val rawOcc: MainState.OccItem? = null
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ScheduleScreen(
    state: MainState,
    onOpenSemesterSheet: () -> Unit
) {
    val c = LocalDzxColors.current
    val totalWeeks = state.settings.totalWeeks.coerceAtLeast(1)
    val pagerState = rememberPagerState(
        initialPage = (state.selectedWeek - 1).coerceIn(0, totalWeeks - 1),
        pageCount = { totalWeeks }
    )

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            state.selectedWeek = page + 1
        }
    }
    LaunchedEffect(state.selectedWeek) {
        val target = (state.selectedWeek - 1).coerceIn(0, totalWeeks - 1)
        if (pagerState.currentPage != target && pagerState.targetPage != target) {
            pagerState.animateScrollToPage(target)
        }
    }

    var showJumpSheet by remember { mutableStateOf(false) }
    var detailTarget by remember { mutableStateOf<Triple<MainState.OccItem, Int, Pair<Int, Int>>?>(null) }
    var customAddTarget by remember { mutableStateOf<Triple<Int, Int, Int>?>(null) }
    var customEditCourse by remember { mutableStateOf<CustomCourse?>(null) }
    var customEditEvent by remember { mutableStateOf<CustomEvent?>(null) }

    val realWeek = state.currentRealWeek()
    // 🔴 日视图翻天后，标题的日期范围与门数必须跟着 dayCursor 走。
    //    旧版用 CFG.cursor；此前新版只改 dayCursor 而标题仍取 selectedWeek，
    //    出现「今天 12.10 周四」下面却写着上一周日期范围。
    // 日视图未夹紧的真实周次（可能 <1 或 >总周数），用于判断「还没开学/学期已结束」。
    val rawDayWeek = ScheduleUtils.weekOf(state.dayCursor, state.settings.startDate)
    val dayOutOfTerm = state.settings.viewMode == "day" && (rawDayWeek < 1 || rawDayWeek > totalWeeks)
    val titleWeek = if (state.settings.viewMode == "day") {
        rawDayWeek.coerceIn(1, totalWeeks)
    } else state.selectedWeek
    val ws = ScheduleUtils.addDays(ScheduleUtils.parseYmd(state.settings.startDate), (titleWeek - 1) * 7)
    val we = ScheduleUtils.addDays(ws, 6)
    val weekCourseCount = remember(titleWeek, state.courses, state.settings.hiddenCodes) {
        state.courses.count { it.code !in state.settings.hiddenCodes && titleWeek in it.weeks }
    }

    // 🔴 跨天自动跟进：App 常驻跨过午夜时，realWeek / isTodayDay 没有重组来源，
    //    定位按钮会滞后（该出现不出现、该消失不消失）。每分钟比一次日期：
    //    只有当用户还停在「当时的今天/本周」（说明没主动翻页）才自动跟随，
    //    用户主动翻到别的日期就尊重他的选择，不打断。
    var lastTodayYmd by remember { mutableStateOf(ScheduleUtils.formatYmd(ScheduleUtils.todayZero())) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(60_000L)
            val nowYmd = ScheduleUtils.formatYmd(ScheduleUtils.todayZero())
            if (nowYmd == lastTodayYmd) continue
            val oldYmd = lastTodayYmd
            lastTodayYmd = nowYmd
            val today = ScheduleUtils.todayZero()
            if (state.settings.viewMode == "day") {
                if (ScheduleUtils.formatYmd(state.dayCursor) == oldYmd) {
                    state.dayCursor = today
                    state.selectedWeek = state.currentRealWeek()
                }
            } else {
                val oldW = ScheduleUtils.weekOf(ScheduleUtils.parseYmd(oldYmd), state.settings.startDate)
                if (state.selectedWeek == oldW) state.selectedWeek = state.currentRealWeek()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (LocalBackdropEnabled.current) Color.Transparent else c.bg)
    ) {
        // 顶栏：标题 / 「今」 / 日周切换，三者都在同一条 Row 里排开。
        // 🔴 之前「今」是绝对定位（align CenterEnd + padding end 96dp），
        //    位置正好落在标题 Column 的 weight(1f) 区域内 —— 点「今」会连带触发
        //    标题的「跳周」点击和按下高亮，看起来就像被标题吞进去了。
        //    改成布局流里的兄弟节点后，热区各归各的，也不会互相遮挡。
        val isTodayDay = ScheduleUtils.formatYmd(state.dayCursor) ==
            ScheduleUtils.formatYmd(ScheduleUtils.todayZero())
        val showLocate = if (state.settings.viewMode == "day") !isTodayDay else state.selectedWeek != realWeek
        val locateLabel = if (state.settings.viewMode == "day") "回到今天" else "回到本周"

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // ① 标题（点击跳周）—— weight 只吃「除按钮外」剩下的宽度
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { showJumpSheet = true }
                    .padding(vertical = 2.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = if (state.settings.viewMode == "day") {
                            val d = state.dayCursor
                            val di = (d.get(Calendar.DAY_OF_WEEK) + 5) % 7
                            "${ScheduleUtils.formatMd(d)} 周${ScheduleUtils.DAY_CN[di]}"
                        } else {
                            "第 ${state.selectedWeek} 周"
                        },
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Bold,
                        color = c.text
                    )
                    Icon(
                        imageVector = Icons.Default.KeyboardArrowDown,
                        contentDescription = "跳周",
                        tint = c.text,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Text(
                    text = if (dayOutOfTerm) {
                        if (rawDayWeek < 1) "还没开学" else "学期已结束"
                    } else {
                        "${ScheduleUtils.formatMd(ws)} – ${ScheduleUtils.formatMd(we)} · $weekCourseCount 门课" +
                            if (titleWeek != realWeek) " · 非本周" else ""
                    },
                    fontSize = 11.sp,
                    color = c.sub
                )
            }

            // ② 「今」圆章：已经是今天/本周时隐藏
            if (showLocate) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(c.accentSoft)
                        .border(1.dp, c.accent.copy(alpha = 0.22f), CircleShape)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            val today = ScheduleUtils.todayZero()
                            state.dayCursor = today
                            state.selectedWeek = state.currentRealWeek()
                        }
                        .semantics { contentDescription = locateLabel },
                    contentAlignment = Alignment.Center
                ) {
                    Text("今", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.accent)
                }
            }

            // ③ 日/周切换：两格液态胶囊（样式同学习页），但整条是一个按钮 ——
            //    点任意位置都切到另一个视图，滑块跟着滑过去。
            val isDayMode = state.settings.viewMode == "day"
            DzxModePill(
                labels = listOf("日", "周"),
                selectedIndex = if (isDayMode) 0 else 1,
                desc = if (isDayMode) "当前日视图，点击切换到周视图" else "当前周视图，点击切换到日视图",
                onClick = {
                    state.updateSettings { it.copy(viewMode = if (isDayMode) "week" else "day") }
                }
            )
        }

        // 主体视图
        if (state.settings.viewMode == "day") {
            DayScheduleView(
                state = state,
                modifier = Modifier.weight(1f),
                onOpenCourse = { item, day, p, span -> detailTarget = Triple(item, day, p to span) },
                onEditCustomCourse = { customEditCourse = it },
                onEditCustomEvent = { customEditEvent = it }
            )
        } else {
            val tt = ScheduleUtils.timesForExt(state.settings, ws)
            val units = state.settings.unitCount
            val seps = ScheduleUtils.blockStarts(tt, units)
            val sepGap = 8.dp
            // 🔴 旧版 app.js:1324-1346 按可视高度动态算格高、铺满且不可滚。
            //    此前写死 54.dp：小屏塞不下要滚、大屏底部留白。这里按 Pager
            //    实测高度反推每节高度，夹在 [44, 110]dp 保护极端屏幕。
            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                val headH = 48.dp                       // 表头 Row 高度
                val safePad = 6.dp                      // 留一点呼吸位，避免临界溢出
                val gridAreaH = maxHeight - headH - safePad
                val rawCell = (gridAreaH - sepGap * seps.size) / units.coerceAtLeast(1)
                val cellH = rawCell.coerceIn(44.dp, 110.dp)

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize()
                ) { page ->
                    val wk = page + 1
                    // 每页独立滚动状态：此前所有页共用一个，翻周会继承旧页滚动位置。
                    WeekGridPage(
                        state = state,
                        week = wk,
                        units = units,
                        tt = tt,
                        seps = seps,
                        cellH = cellH,
                        sepGap = sepGap,
                        scrollState = rememberScrollState(),
                        onClickCourse = { item, day, p, span -> detailTarget = Triple(item, day, p to span) },
                        onEditCustomCourse = { customEditCourse = it },
                        onEditCustomEvent = { customEditEvent = it },
                        onDblTapEmpty = { day, period -> customAddTarget = Triple(day, period, wk) }
                    )
                }
            }
        }

        // 底部三态「下一节课」提示条
        // 🔴 旧版 app.js 每分钟 setInterval 刷新，「还剩 X 分钟」是活的。
        //    这里必须引入分钟级 tick，否则进入页面那刻算出的倒计时会一直冻住。
        var minuteTick by remember { mutableLongStateOf(System.currentTimeMillis() / 60000L) }
        LaunchedEffect(Unit) {
            while (true) {
                kotlinx.coroutines.delay(60_000L)
                minuteTick = System.currentTimeMillis() / 60000L
            }
        }
        val banner = remember(
            state.courses, state.customCourses, state.customEvents,
            state.courseNotes, state.settings, minuteTick
        ) { state.computeNextBanner() }
        NextClassBanner(banner)
    }

    if (showJumpSheet) {
        JumpWeekSheet(
            state = state,
            onJumpWeek = { w ->
                state.selectedWeek = w
                // 🔴 日视图的标题与课程都取 dayCursor，只改 selectedWeek 点了没反应。
                //    旧版 app.js 跳周会同步改写 CFG.cursor。
                if (state.settings.viewMode == "day") {
                    val base = ScheduleUtils.parseYmd(state.settings.startDate)
                    state.dayCursor = ScheduleUtils.addDays(base, (w - 1) * 7)
                }
            },
            onOpenSemester = onOpenSemesterSheet,
            onDismiss = { showJumpSheet = false }
        )
    }

    detailTarget?.let { (item, day, ps) ->
        CourseDetailSheet(
            state = state,
            course = item,
            day = day,
            startP = ps.first,
            span = ps.second,
            onDismiss = { detailTarget = null }
        )
    }

    customAddTarget?.let { (d, p, w) ->
        CustomScheduleSheet(
            state = state,
            initDay = d,
            initPeriod = p,
            initWeek = w,
            onDismiss = { customAddTarget = null }
        )
    }

    customEditCourse?.let { cc ->
        CustomScheduleSheet(
            state = state,
            initDay = cc.day,
            initPeriod = cc.periods.firstOrNull() ?: 0,
            initWeek = cc.weeks.firstOrNull() ?: state.selectedWeek,
            existingCourse = cc,
            onDismiss = { customEditCourse = null }
        )
    }

    customEditEvent?.let { ce ->
        CustomScheduleSheet(
            state = state,
            initDay = ce.day,
            initPeriod = ce.periods.firstOrNull() ?: 0,
            initWeek = ce.week,
            existingEvent = ce,
            onDismiss = { customEditEvent = null }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WeekGridPage(
    state: MainState,
    week: Int,
    units: Int,
    tt: List<Pair<String, String>>,
    seps: Set<Int>,
    cellH: Dp,
    sepGap: Dp,
    scrollState: androidx.compose.foundation.ScrollState,
    onClickCourse: (MainState.OccItem, Int, Int, Int) -> Unit,
    onEditCustomCourse: (CustomCourse) -> Unit,
    onEditCustomEvent: (CustomEvent) -> Unit,
    onDblTapEmpty: (Int, Int) -> Unit
) {
    val c = LocalDzxColors.current
    val cols = state.visibleDays()
    val ws = ScheduleUtils.addDays(ScheduleUtils.parseYmd(state.settings.startDate), (week - 1) * 7)
    val today = ScheduleUtils.todayZero()
    val realWk = state.currentRealWeek()
    val todayIdx = if (week == realWk) (today.get(Calendar.DAY_OF_WEEK) + 5) % 7 else -1

    val gScale = when (state.settings.gridFontScale) {
        "s" -> 0.88f
        "l" -> 1.13f
        else -> 1f
    }

    // 精确计算每一节顶部 Y 偏移（左右时间栏与网格共享同一套公式，虚线零误差对齐）
    fun yOffsetOf(period: Int): Dp {
        val sepsBefore = seps.count { it <= period }
        return cellH * period + sepGap * sepsBefore
    }

    val totalBodyH = cellH * units + sepGap * seps.size

    Column(Modifier.fillMaxSize()) {
        // 表头行：月份角标 + 周一~周日
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.width(38.dp), contentAlignment = Alignment.Center) {
                Text("${ws.get(Calendar.MONTH) + 1}月", fontSize = 10.sp, color = c.ter, maxLines = 1, softWrap = false)
            }
            cols.forEach { d ->
                val dd = ScheduleUtils.addDays(ws, d)
                val isToday = d == todayIdx
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 1.dp, vertical = 2.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isToday) c.accentSoft else Color.Transparent)
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        "周${ScheduleUtils.DAY_CN[d]}",
                        fontSize = 10.sp,
                        lineHeight = 12.sp,
                        fontWeight = if (isToday) FontWeight.SemiBold else FontWeight.Medium,
                        color = if (isToday) c.accent else c.sub,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        "${dd.get(Calendar.DAY_OF_MONTH)}",
                        fontSize = 13.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isToday) c.accent else c.text,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        // 纵向可滚动区域（时间栏 + 7列网格 + 课块 + 全宽虚线）
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(scrollState)
                .padding(horizontal = 4.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth().height(totalBodyH)) {
                // 左侧时间栏
                Box(modifier = Modifier.width(38.dp).fillMaxHeight()) {
                    for (p in 0 until units) {
                        val y = yOffsetOf(p)
                        Column(
                            modifier = Modifier
                                .offset(y = y)
                                .fillMaxWidth()
                                .height(cellH),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text("${p + 1}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = c.text.copy(alpha = 0.85f), maxLines = 1, softWrap = false)
                            val tPair = tt.getOrNull(p)
                            if (tPair != null) {
                                Text(tPair.first, fontSize = 8.sp, color = c.sub.copy(alpha = 0.72f), lineHeight = 9.sp, maxLines = 1, softWrap = false)
                                Text(tPair.second, fontSize = 8.sp, color = c.sub.copy(alpha = 0.72f), lineHeight = 9.sp, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                }

                // 右侧列网格
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    Row(Modifier.fillMaxSize()) {
                        cols.forEach { d ->
                            val isToday = d == todayIdx
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .let { m -> if (isToday) m.background(c.accent.copy(alpha = 0.04f), RoundedCornerShape(8.dp)) else m }
                            ) {
                                // 空白格子（支持双击新建自定义日程）
                                for (p in 0 until units) {
                                    val y = yOffsetOf(p)
                                    Box(
                                        modifier = Modifier
                                            .offset(y = y)
                                            .fillMaxWidth()
                                            .height(cellH)
                                            .padding(1.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(c.text.copy(alpha = if (c.isDark) 0.045f else 0.032f))
                                            .combinedClickable(
                                                onClick = {},
                                                onDoubleClick = { onDblTapEmpty(d, p) }
                                            )
                                    )
                                }

                                // 本列课程块（教务课 + 自定义课程 + 自定义事件）
                                val blocks = remember(week, d, state.courses, state.customCourses, state.customEvents, state.settings, state.courseNotes) {
                                    buildColumnBlocks(state, week, d, units)
                                }
                                blocks.forEach { blk ->
                                    val topY = yOffsetOf(blk.startP)
                                    val endY = yOffsetOf(blk.startP + blk.span - 1) + cellH
                                    val blockH = endY - topY

                                    Box(
                                        modifier = Modifier
                                            .offset(y = topY)
                                            .fillMaxWidth()
                                            .height(blockH)
                                            .padding(1.5.dp)
                                            .clip(RoundedCornerShape(9.dp))
                                            // 暗色模式下压一层灰，浅色马卡龙在深背景上不刺眼
                                            .background(if (c.isDark) blk.bg.mutedOnDark() else blk.bg)
                                            .let { m ->
                                                when {
                                                    blk.isCustomEvent -> m.border(1.5.dp, Color(0x48000000), RoundedCornerShape(9.dp))
                                                    blk.isCustomCourse -> m.border(1.5.dp, Color(0x30000000), RoundedCornerShape(9.dp))
                                                    else -> m
                                                }
                                            }
                                            .clickable {
                                                when {
                                                    blk.rawCustomCourse != null -> onEditCustomCourse(blk.rawCustomCourse)
                                                    blk.rawCustomEvent != null -> onEditCustomEvent(blk.rawCustomEvent)
                                                    blk.rawOcc != null -> onClickCourse(blk.rawOcc, d, blk.startP, blk.span)
                                                }
                                            }
                                            .padding(horizontal = 3.dp, vertical = 4.dp)
                                    ) {
                                        if (blk.badge.isNotEmpty()) {
                                            Box(
                                                modifier = Modifier
                                                    .align(Alignment.TopEnd)
                                                    .size(6.dp)
                                                    .clip(CircleShape)
                                                    .background(if (blk.badge == "todo") Color(0xFFE11D48) else Color(0xFF2563EB))
                                            )
                                        }
                                        Column(
                                            modifier = Modifier.fillMaxSize(),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text(
                                                text = blk.name,
                                                // 旧版定稿 13/11/10（课名/教室/老师）。此前 11.5/9.5/9
                                                // 全线小一档，密集小字正是用户说的「设计灾难」。
                                                fontSize = (13f * gScale).sp,
                                                lineHeight = (15f * gScale).sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Color(0xFF262122),
                                                textAlign = TextAlign.Center,
                                                maxLines = if (blk.span >= 2) 3 else 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (blk.room.isNotBlank()) {
                                                Spacer(Modifier.height(2.dp))
                                                Text(
                                                    text = "@${blk.room}",
                                                    fontSize = (11f * gScale).sp,
                                                    lineHeight = (12.5f * gScale).sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = Color(0xE6262122),
                                                    textAlign = TextAlign.Center,
                                                    maxLines = if (blk.span >= 2) 2 else 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            if (blk.span >= 2 && blk.teacher.isNotBlank()) {
                                                Spacer(Modifier.weight(1f))
                                                Text(
                                                    text = blk.teacher.split(",", "，", "、").first().trim(),
                                                    fontSize = (10f * gScale).sp,
                                                    color = Color(0x88262122),
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 贯穿左右时间栏与课表网格的虚线分隔线（同一条 Canvas 直线，绝不错位）
            val lineColor = c.text.copy(alpha = 0.25f)
            Canvas(modifier = Modifier.fillMaxWidth().height(totalBodyH)) {
                val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                seps.forEach { p ->
                    val yPx = (yOffsetOf(p) - sepGap / 2).toPx()
                    drawLine(
                        color = lineColor,
                        start = Offset(0f, yPx),
                        end = Offset(size.width, yPx),
                        strokeWidth = 2f,
                        pathEffect = dash
                    )
                }
            }
        }
    }
}

/** 把不连续的节次拆成若干连续段：1/3/5 → [1]、[3]、[5]，绝不画成 1-5 大块。 */
private fun consecutiveRuns(periods: List<Int>, units: Int): List<Pair<Int, Int>> {
    val a = periods.distinct().filter { it in 0 until units }.sorted()
    if (a.isEmpty()) return emptyList()
    val out = mutableListOf<Pair<Int, Int>>()
    var s = a[0]
    var prev = a[0]
    for (i in 1 until a.size) {
        if (a[i] == prev + 1) { prev = a[i]; continue }
        out.add(s to (prev - s + 1))
        s = a[i]; prev = a[i]
    }
    out.add(s to (prev - s + 1))
    return out
}

private fun buildColumnBlocks(
    state: MainState,
    week: Int,
    day: Int,
    units: Int
): List<BlockRenderData> {
    val out = mutableListOf<BlockRenderData>()
    val ttMap = mutableMapOf<Int, MutableList<MainState.OccItem>>()
    state.courses.forEach { c ->
        if (c.code in state.settings.hiddenCodes || week !in c.weeks) return@forEach
        c.slots.filter { it.day == day }.forEach { s ->
            ttMap.getOrPut(s.period) { mutableListOf() }
                .add(MainState.OccItem(c.name, c.room, c.teacher, c.code, false))
        }
    }
    var p = 0
    while (p < units) {
        val here = ttMap[p]
        if (here.isNullOrEmpty()) { p++; continue }
        val main = here.first()
        // 🔴 旧版 app.js:1719-1753 撞课会把所有课程名都渲染出来。
        //    这里原来只取 here.first()，第二门课既看不见也点不开。
        val names = here.map { it.name }.distinct()
        val displayName = names.joinToString("\n")
        val sig = here.joinToString("|") { "${it.name}@${it.room}" }
        var q = p + 1
        while (q < units) {
            val atQ = ttMap[q]
            if (atQ.isNullOrEmpty()) break
            val qSig = atQ.joinToString("|") { "${it.name}@${it.room}" }
            if (qSig != sig) break
            q++
        }
        out.add(
            BlockRenderData(
                startP = p,
                span = q - p,
                name = displayName,
                room = main.room,
                teacher = main.teacher,
                bg = state.courseColor(main.name),
                badge = names.firstOrNull { state.badgeKind(it).isNotEmpty() }?.let { state.badgeKind(it) } ?: "",
                rawOcc = main
            )
        )
        p = q
    }

    state.customCourses.filter { it.day == day && week in it.weeks }.forEach { cc ->
        // 🔴 按连续段画，选 1/3/5 节应画三个独立块，而非盖住 2/4 的大块。
        consecutiveRuns(cc.periods, units).forEach { (start, span) ->
            out.add(
                BlockRenderData(
                    startP = start,
                    span = span,
                    name = (if (cc.emoji.isNotBlank()) "${cc.emoji} " else "") + cc.name,
                    room = cc.room,
                    teacher = cc.teacher,
                    bg = parseHexColor(cc.colorHex),
                    badge = "",
                    isCustomCourse = true,
                    rawCustomCourse = cc
                )
            )
        }
    }

    state.customEvents.filter { it.day == day && it.week == week }.forEach { ce ->
        consecutiveRuns(ce.periods, units).forEach { (start, span) ->
            out.add(
                BlockRenderData(
                    startP = start,
                    span = span,
                    name = (if (ce.emoji.isNotBlank()) "${ce.emoji} " else "") + ce.name,
                    room = "",
                    teacher = ce.note,
                    bg = parseHexColor(ce.colorHex),
                    badge = "",
                    isCustomEvent = true,
                    rawCustomEvent = ce
                )
            )
        }
    }
    return out
}

@Composable
private fun DayScheduleView(
    state: MainState,
    modifier: Modifier = Modifier,
    onOpenCourse: (MainState.OccItem, Int, Int, Int) -> Unit,
    onEditCustomCourse: (CustomCourse) -> Unit,
    onEditCustomEvent: (CustomEvent) -> Unit
) {
    val c = LocalDzxColors.current
    val d = state.dayCursor
    val wk = ScheduleUtils.weekOf(d, state.settings.startDate)
    val dayIdx = (d.get(Calendar.DAY_OF_WEEK) + 5) % 7
    val tt = ScheduleUtils.timesForExt(state.settings, d)
    val blocks = remember(wk, dayIdx, state.courses, state.customCourses, state.customEvents, state.settings, state.courseNotes) {
        if (wk in 1..state.settings.totalWeeks) buildColumnBlocks(state, wk, dayIdx, state.settings.unitCount)
        else emptyList()
    }.sortedBy { it.startP }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // 🔴 日视图翻页必须同步 selectedWeek，否则翻到别的周后切回周视图会显示旧周。
        fun gotoDay(target: Calendar) {
            state.dayCursor = target
            val w = ScheduleUtils.weekOf(target, state.settings.startDate)
                .coerceIn(1, state.settings.totalWeeks.coerceAtLeast(1))
            state.selectedWeek = w
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton(onClick = { gotoDay(ScheduleUtils.addDays(d, -1)) }) { Text("← 前一天") }
            TextButton(onClick = { gotoDay(ScheduleUtils.todayZero()) }) { Text("今天") }
            TextButton(onClick = { gotoDay(ScheduleUtils.addDays(d, 1)) }) { Text("后一天 →") }
        }
        if (blocks.isEmpty()) {
            Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                Text("这天没课，好好休息一下", color = c.sub, fontSize = 14.sp)
            }
        } else {
            blocks.forEach { b ->
                val t1 = tt.getOrNull(b.startP)?.first ?: ""
                val t2 = tt.getOrNull(b.startP + b.span - 1)?.second ?: ""
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.width(46.dp), horizontalAlignment = Alignment.End) {
                        Text(t1, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                        Text(t2, fontSize = 11.sp, color = c.sub)
                    }
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (c.isDark) b.bg.mutedOnDark() else b.bg)
                            .clickable {
                                when {
                                    b.rawCustomCourse != null -> onEditCustomCourse(b.rawCustomCourse)
                                    b.rawCustomEvent != null -> onEditCustomEvent(b.rawCustomEvent)
                                    b.rawOcc != null -> onOpenCourse(b.rawOcc, dayIdx, b.startP, b.span)
                                }
                            }
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(b.name, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color(0xFF262122), modifier = Modifier.weight(1f))
                            Text(
                                ScheduleUtils.periodsText((0 until b.span).map { b.startP + it }),
                                fontSize = 11.sp, color = Color(0x99262122)
                            )
                        }
                        val meta = listOfNotNull(b.room.takeIf { it.isNotBlank() }, b.teacher.takeIf { it.isNotBlank() }).joinToString(" · ")
                        if (meta.isNotBlank()) Text(meta, fontSize = 12.sp, color = Color(0xCC262122))
                    }
                }
            }
        }
    }
}

@Composable
private fun NextClassBanner(banner: NextBannerState) {
    val c = LocalDzxColors.current
    // 🔴 原来 "soon" 用的是写死的琥珀色（#FAEEDA / #BA7517），换主题时不跟着变 ——
    //    在樱粉/苔绿主题下会突兀地蹦出一块橙色。现在三态全部从 accent 派生：
    //    live 最实、soon 淡一档、done 回到中性灰。
    val bg = when (banner.mode) {
        "live" -> c.accentSoft
        "soon" -> c.accent.copy(alpha = if (c.isDark) 0.10f else 0.07f)
        else -> c.card
    }
    val tagBg = when (banner.mode) {
        "live" -> c.accent
        "soon" -> c.accent.copy(alpha = if (c.isDark) 0.78f else 0.86f)
        else -> c.fill
    }
    val tagFg = if (banner.mode == "done") c.sub else c.onAccent

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = banner.tag,
            color = tagFg,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .clip(RoundedCornerShape(999.dp))
                .background(tagBg)
                .padding(horizontal = 8.dp, vertical = 3.dp)
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(banner.title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(banner.subtitle, fontSize = 11.sp, color = c.sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (banner.remindText.isNotBlank()) {
                Text(
                    text = "🔔 ${banner.remindText}",
                    fontSize = 11.sp,
                    color = c.warnText,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (banner.sideText.isNotBlank() && banner.mode == "live") {
                Text(banner.sideText, fontSize = 11.sp, color = c.accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (banner.sideText.isNotBlank() && banner.mode == "soon") {
            Text(banner.sideText, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF854F0B))
        }
    }
}

@Composable
private fun V1LocateIcon(tint: Color) {
    Canvas(modifier = Modifier.size(20.dp)) {
        val u = size.width / 24f
        val stroke = 1.9.dp.toPx()
        drawCircle(
            color = tint,
            radius = 3.2f * u,
            center = Offset(12f * u, 12f * u),
            style = Stroke(width = stroke)
        )
        drawLine(tint, Offset(12f * u, 3f * u), Offset(12f * u, 5.2f * u), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(12f * u, 18.8f * u), Offset(12f * u, 21f * u), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(3f * u, 12f * u), Offset(5.2f * u, 12f * u), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint, Offset(18.8f * u, 12f * u), Offset(21f * u, 12f * u), strokeWidth = stroke, cap = StrokeCap.Round)
    }
}

@Composable
private fun V1ViewToggleIcon(isDay: Boolean, tint: Color) {
    Canvas(modifier = Modifier.size(20.dp)) {
        val u = size.width / 24f
        val stroke = 1.9.dp.toPx()
        val style = Stroke(width = stroke)
        if (isDay) {
            // 当前为日视图 -> 显示周视图图标（2x2 圆角方格）
            val r = CornerRadius(2f * u, 2f * u)
            val s = Size(7.2f * u, 7.2f * u)
            drawRoundRect(tint, Offset(3.6f * u, 3.6f * u), s, r, style = style)
            drawRoundRect(tint, Offset(13.2f * u, 3.6f * u), s, r, style = style)
            drawRoundRect(tint, Offset(3.6f * u, 13.2f * u), s, r, style = style)
            drawRoundRect(tint, Offset(13.2f * u, 13.2f * u), s, r, style = style)
        } else {
            // 当前为周视图 -> 显示日视图图标（3条横排圆角矩形）
            val r = CornerRadius(2f * u, 2f * u)
            val s = Size(16f * u, 5f * u)
            drawRoundRect(tint, Offset(4f * u, 3f * u), s, r, style = style)
            drawRoundRect(tint, Offset(4f * u, 9.5f * u), s, r, style = style)
            drawRoundRect(tint, Offset(4f * u, 16f * u), s, r, style = style)
        }
    }
}
