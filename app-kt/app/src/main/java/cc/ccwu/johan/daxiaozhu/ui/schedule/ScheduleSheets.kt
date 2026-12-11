package cc.ccwu.johan.daxiaozhu.ui.schedule

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cc.ccwu.johan.daxiaozhu.MainState
import cc.ccwu.johan.daxiaozhu.data.*
import cc.ccwu.johan.daxiaozhu.ui.common.DzxButton
import cc.ccwu.johan.daxiaozhu.ui.common.DzxOptionCell
import cc.ccwu.johan.daxiaozhu.ui.common.DzxSheet
import cc.ccwu.johan.daxiaozhu.ui.common.MajorSegmentedBar
import cc.ccwu.johan.daxiaozhu.ui.common.SegmentedGlass
import cc.ccwu.johan.daxiaozhu.ui.theme.LocalDzxColors
import cc.ccwu.johan.daxiaozhu.ui.theme.MACARON_HEX
import cc.ccwu.johan.daxiaozhu.ui.theme.parseHexColor

private val CU_EMOJIS = listOf(
    "📚", "📖", "💻", "🧪", "📝", "🎨", "🎤", "🎵",
    "🏃", "⚽", "🏀", "🏸", "🏊", "🧘", "🚴", "🎬",
    "🍽️", "☕", "🏥", "📌", "⏰", "📅", "🎯", "✨"
)

/**
 * 从已有周次反推原本的「起止 + 单双周」模式，供编辑态还原。
 * 只有当一个等差为 1（每周）或 2（单/双周）的连续区间能完整覆盖所有周次时才认定，
 * 否则返回 null（说明是手动选的零散周，应保持 specWeeks 模式，避免静默改写）。
 */
private fun inferWeekParity(weeks: List<Int>): String? {
    val a = weeks.distinct().sorted()
    if (a.size < 2) return null
    val step = a[1] - a[0]
    if (step != 1 && step != 2) return null
    // 必须严格等差：任一相邻差不等就驳回（如 [1,3,4,5] 不是单周序列）
    for (i in 1 until a.size) if (a[i] - a[i - 1] != step) return null
    return when (step) {
        1 -> "all"
        2 -> if (a[0] % 2 == 1) "odd" else "even"
        else -> null
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun CourseDetailSheet(
    state: MainState,
    course: MainState.OccItem,
    day: Int,
    startP: Int,
    span: Int,
    onDismiss: () -> Unit
) {
    val c = LocalDzxColors.current
    val tt = ScheduleUtils.timesForExt(state.settings)
    val periods = (0 until span).map { startP + it }
    val t1 = tt.getOrNull(startP)?.first ?: ""
    val t2 = tt.getOrNull(startP + span - 1)?.second ?: ""
    val rawCourse = state.courses.firstOrNull { it.name == course.name && it.code == course.code }
    val weeks = rawCourse?.weeks ?: emptyList()

    val ckey = course.name.trim()
    val note = state.noteOf(ckey)
    var remindEditing by remember(ckey) { mutableStateOf(note.remind.isBlank()) }
    var remindInput by remember(ckey, note.remind) { mutableStateOf(note.remind) }
    var todoInput by remember(ckey) { mutableStateOf("") }

    DzxSheet(onDismiss = onDismiss, extra = 20.dp) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 标题 + 隐藏按钮（同一行，课程名只出现一次）
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    course.name,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = c.text,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                if (course.code.isNotBlank()) {
                    Text(
                        text = "隐藏这门课",
                        fontSize = 11.sp,
                        color = c.sub,
                        modifier = Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .border(1.dp, c.lineStrong, RoundedCornerShape(999.dp))
                            .clickable {
                                state.setHidden(course.code, true)
                                state.showToast("已隐藏，可在「我的」里恢复")
                                onDismiss()
                            }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            // 基本信息卡：两行对齐（第1行 教师 / 教室，第2行 周次 / 时间）
            // 旧版三行（教师教室、时间、周次）视觉散；压成对称两行更好读。
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.fill)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    InfoCell("教师", course.teacher.ifBlank { "—" }, Modifier.weight(1f))
                    InfoCell("教室", course.room.ifBlank { "—" }, Modifier.weight(1f))
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    InfoCell("周次", if (weeks.isNotEmpty()) ScheduleUtils.weeksText(weeks) else "—", Modifier.weight(1f))
                    InfoCell(
                        "时间",
                        "星期${ScheduleUtils.DAY_CN.getOrElse(day) { "一" }} ${ScheduleUtils.periodsText(periods)}" +
                            if (t1.isNotBlank()) "（$t1 - $t2）" else "",
                        Modifier.weight(1f)
                    )
                }
            }

            // 每次上课提醒（已保存时为紧凑提示条，双击/长按编辑）
            if (!remindEditing && note.remind.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.warnBg)
                        .border(1.dp, Color(0x38D97706), RoundedCornerShape(12.dp))
                        .combinedClickable(
                            onClick = {},
                            onDoubleClick = { remindInput = note.remind; remindEditing = true },
                            onLongClick = { remindInput = note.remind; remindEditing = true }
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("🔔", fontSize = 14.sp)
                    Text(
                        text = "每次上课提醒：${note.remind}",
                        color = c.warnText,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.weight(1f)
                    )
                    Text("长按/双击修改", fontSize = 10.sp, color = c.warnText.copy(alpha = 0.7f))
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(c.fill)
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("🔔 每次上课提醒", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                        Text("常驻提醒，如要带的物品", fontSize = 11.sp, color = c.sub)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // 与新建日程页同款紧凑输入框（DzxCompactField），去掉浮动 label。
                        DzxCompactField(
                            value = remindInput,
                            onValueChange = { remindInput = it },
                            placeholder = "如：带实验指导书、计算器…",
                            modifier = Modifier.weight(1f)
                        )
                        Button(
                            onClick = {
                                val next = remindInput.trim()
                                state.saveCourseNote(ckey, note.copy(remind = next))
                                remindEditing = false
                                state.showToast(if (next.isNotEmpty()) "上课提醒已保存" else "已清除上课提醒")
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Text("保存", fontSize = 12.sp)
                        }
                        if (note.remind.isNotBlank()) {
                            TextButton(
                                onClick = {
                                    remindInput = ""
                                    state.saveCourseNote(ckey, note.copy(remind = ""))
                                    remindEditing = true
                                    state.showToast("已清除上课提醒")
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) {
                                Text("清空", fontSize = 12.sp, color = c.sub)
                            }
                        }
                    }
                }
            }

            // 作业备注（每条一行，行末对号标记“已完成” + 删除）
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.fill)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val undone = note.todos.count { !it.done }
                val statText = when {
                    note.todos.isEmpty() -> ""
                    undone > 0 -> "$undone 项未完成"
                    else -> "全部已完成"
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("📝 作业备注", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.text)
                    if (statText.isNotEmpty()) Text(statText, fontSize = 11.sp, color = c.sub)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    DzxCompactField(
                        value = todoInput,
                        onValueChange = { todoInput = it },
                        placeholder = "记一条作业，如：明天交作文…",
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            val txt = todoInput.trim()
                            if (txt.isEmpty()) {
                                state.showToast("请输入作业内容")
                            } else {
                                val nextList = listOf(TodoNote("td_${System.currentTimeMillis()}", txt)) + note.todos
                                state.saveCourseNote(ckey, note.copy(todos = nextList))
                                todoInput = ""
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text("添加", fontSize = 12.sp)
                    }
                }

                if (note.todos.isEmpty()) {
                    Text("暂无作业备注，在上方输入后点「添加」", fontSize = 12.sp, color = c.ter)
                } else {
                    note.todos.forEach { t ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(9.dp))
                                .background(c.card)
                                .border(1.dp, c.line, RoundedCornerShape(9.dp))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = t.text,
                                fontSize = 13.sp,
                                color = if (t.done) c.sub else c.text,
                                textDecoration = if (t.done) TextDecoration.LineThrough else TextDecoration.None,
                                modifier = Modifier.weight(1f)
                            )
                            if (t.done) {
                                Text(
                                    text = "已完成",
                                    fontSize = 10.sp,
                                    color = c.ok,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(c.ok.copy(alpha = 0.14f))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(26.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(if (t.done) c.ok else Color.Transparent)
                                    .border(1.5.dp, if (t.done) c.ok else c.lineStrong, RoundedCornerShape(7.dp))
                                    .clickable {
                                        val nextList = note.todos.map { if (it.id == t.id) it.copy(done = !it.done) else it }
                                        state.saveCourseNote(ckey, note.copy(todos = nextList))
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text("✓", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (t.done) Color.White else c.sub)
                            }
                            Box(
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .clickable {
                                        val nextList = note.todos.filterNot { it.id == t.id }
                                        state.saveCourseNote(ckey, note.copy(todos = nextList))
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text("×", fontSize = 16.sp, color = c.sub)
                            }
                        }
                    }
                }
            }

            // 课表颜色单行横向滑动
            val curManual = state.settings.courseColors[ckey] ?: ""
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(c.fill)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("课表颜色", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = c.text, maxLines = 1)
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(c.rowBg)
                            .let { m -> if (curManual.isEmpty()) m.border(2.dp, c.accent, CircleShape) else m }
                            .clickable {
                                state.updateSettings { s ->
                                    val next = s.courseColors.toMutableMap().apply { remove(ckey) }
                                    s.copy(courseColors = next)
                                }
                                state.showToast("已恢复自动分配的颜色")
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("自", fontSize = 10.sp, color = c.sub)
                    }
                    MACARON_HEX.forEach { hex ->
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(parseHexColor(hex))
                                .let { m -> if (curManual == hex) m.border(2.dp, c.accent, CircleShape) else m }
                                .clickable {
                                    state.updateSettings { s ->
                                        val next = s.courseColors.toMutableMap().apply { put(ckey, hex) }
                                        s.copy(courseColors = next)
                                    }
                                    state.showToast("这门课的颜色已保存")
                                }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DzxCompactField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    val c = LocalDzxColors.current
    Box(
        modifier = modifier
            .height(40.dp)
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
            textStyle = TextStyle(fontSize = 14.sp, color = c.text),
            cursorBrush = SolidColor(c.accent),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun InfoCell(k: String, v: String, modifier: Modifier = Modifier) {
    val c = LocalDzxColors.current
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(k, fontSize = 12.sp, color = c.sub)
        Text(v, fontSize = 13.sp, color = c.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomScheduleSheet(
    state: MainState,
    initDay: Int,
    initPeriod: Int,
    initWeek: Int,
    existingCourse: CustomCourse? = null,
    existingEvent: CustomEvent? = null,
    onDismiss: () -> Unit
) {
    val c = LocalDzxColors.current
    val isEdit = existingCourse != null || existingEvent != null
    var isCourse by remember { mutableStateOf(existingEvent == null) }
    var name by remember { mutableStateOf(existingCourse?.name ?: existingEvent?.name ?: "") }
    var emoji by remember { mutableStateOf(existingCourse?.emoji ?: existingEvent?.emoji ?: "") }
    var emojiOpen by remember { mutableStateOf(false) }
    var room by remember { mutableStateOf(existingCourse?.room ?: "") }
    var teacher by remember { mutableStateOf(existingCourse?.teacher ?: "") }
    var note by remember { mutableStateOf(existingEvent?.note ?: "") }
    var day by remember { mutableIntStateOf(existingCourse?.day ?: existingEvent?.day ?: initDay) }
    var periods by remember {
        mutableStateOf((existingCourse?.periods ?: existingEvent?.periods ?: listOf(initPeriod)).toSet())
    }
    // 🔴 编辑时必须从已有 weeks 反推原本的周次模式，否则「什么都不改直接保存」
    //    会把 [1,3,5,7] 静默改写成 [1,2,3,4,5,6,7]（数据损坏）。
    //    对齐旧版 app.js:10089-10103 的 defParity/defDurMode 反推。
    val initialWeeks = existingCourse?.weeks ?: listOf(initWeek)
    val inferredParity = remember(initialWeeks) { inferWeekParity(initialWeeks) }
    var rangeMode by remember { mutableStateOf(inferredParity != null) }
    var wkFrom by remember { mutableStateOf((initialWeeks.minOrNull() ?: initWeek).toString()) }
    var wkTo by remember { mutableStateOf((initialWeeks.maxOrNull() ?: initWeek).toString()) }
    var parity by remember { mutableStateOf(inferredParity ?: "all") }
    var specWeeks by remember { mutableStateOf(initialWeeks.toSet()) }
    var evWeek by remember { mutableIntStateOf(existingEvent?.week ?: initWeek) }
    var colorHex by remember { mutableStateOf(existingCourse?.colorHex ?: existingEvent?.colorHex ?: MACARON_HEX[0]) }
    var delArmed by remember { mutableStateOf(false) }

    DzxSheet(onDismiss = onDismiss, extra = 20.dp) {
        // 🔴 自定义课程 / 临时事件两套内容高度差很大（周次区一个可选周网格、
        //    一个只有步进器），切换时弹窗高度乱跳影响手感。这里给内容区固定
        //    高度（屏幕 72%），两种模式共用，超出内部滚动 —— 高度恒定。
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.72f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(if (isEdit) "编辑日程" else "新建日程", fontSize = 18.sp, fontWeight = FontWeight.Bold)

            MajorSegmentedBar(
                items = listOf("自定义课程", "临时事件"),
                selectedIndex = if (isCourse) 0 else 1,
                onSelect = { isCourse = (it == 0) }
            )

            // 基本信息卡片
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.fill).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(c.card)
                            .border(1.dp, c.lineStrong, RoundedCornerShape(10.dp))
                            .clickable { emojiOpen = true },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(emoji.ifBlank { "😀" }, fontSize = 19.sp)
                    }
                    DzxCompactField(
                        value = name,
                        onValueChange = { name = it },
                        placeholder = "输入课程或事件名称（必填）",
                        modifier = Modifier.weight(1f)
                    )
                }

                if (isCourse) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        DzxCompactField(
                            value = room,
                            onValueChange = { room = it },
                            placeholder = "地点（选填）",
                            modifier = Modifier.weight(1f)
                        )
                        DzxCompactField(
                            value = teacher,
                            onValueChange = { teacher = it },
                            placeholder = "老师（选填）",
                            modifier = Modifier.weight(1f)
                        )
                    }
                } else {
                    DzxCompactField(
                        value = note,
                        onValueChange = { note = it },
                        placeholder = "备注内容（选填）",
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            if (emojiOpen) {
                AlertDialog(
                    onDismissRequest = { emojiOpen = false },
                    containerColor = c.card,
                    title = { Text("选择图标", fontSize = 16.sp, fontWeight = FontWeight.Bold) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            val allOpts = listOf("") + CU_EMOJIS
                            allOpts.chunked(6).forEach { row ->
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    row.forEach { em ->
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(36.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(if (emoji == em) c.accentSoft else c.fill)
                                                .clickable { emoji = em; emojiOpen = false },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(em.ifBlank { "无" }, fontSize = if (em.isBlank()) 12.sp else 18.sp, color = c.text)
                                        }
                                    }
                                    repeat(6 - row.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { emojiOpen = false }) { Text("关闭") }
                    }
                )
            }

            // 时间与周次卡片
            Column(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.fill).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("星期", fontSize = 12.sp, color = c.sub)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    ScheduleUtils.DAY_CN.forEachIndexed { idx, cn ->
                        DzxOptionCell(
                            text = cn,
                            selected = idx == day,
                            onClick = { day = idx },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Text("节次（可多选连堂）", fontSize = 12.sp, color = c.sub)
                (0 until state.settings.unitCount).chunked(5).forEach { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        row.forEach { p ->
                            DzxOptionCell(
                                text = "${p + 1}",
                                selected = p in periods,
                                onClick = { periods = if (p in periods) periods - p else periods + p },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }

                if (isCourse) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("周次", fontSize = 12.sp, color = c.sub)
                        Row(
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(c.card).padding(2.dp),
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            listOf(true to "起止范围", false to "手动选周").forEach { (rm, label) ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(if (rangeMode == rm) c.accent else Color.Transparent)
                                        .clickable { rangeMode = rm }
                                        .padding(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Text(label, fontSize = 11.sp, color = if (rangeMode == rm) c.onAccent else c.sub)
                                }
                            }
                        }
                    }

                    if (rangeMode) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            DzxCompactField(wkFrom, { wkFrom = it }, "起", Modifier.width(58.dp))
                            Text("~", color = c.sub)
                            DzxCompactField(wkTo, { wkTo = it }, "止", Modifier.width(58.dp))
                            Text("周", color = c.sub, fontSize = 12.sp)
                            Spacer(Modifier.weight(1f))
                            listOf("all" to "每", "odd" to "单", "even" to "双").forEach { (k, l) ->
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(if (parity == k) c.accent else c.card)
                                        .clickable { parity = k }
                                        .padding(horizontal = 9.dp, vertical = 6.dp)
                                ) {
                                    Text(l, fontSize = 11.sp, color = if (parity == k) c.onAccent else c.sub)
                                }
                            }
                        }
                    } else {
                        (1..state.settings.totalWeeks).chunked(7).forEach { row ->
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                row.forEach { w ->
                                    DzxOptionCell(
                                        text = "$w",
                                        selected = w in specWeeks,
                                        onClick = { specWeeks = if (w in specWeeks) specWeeks - w else specWeeks + w },
                                        modifier = Modifier.weight(1f),
                                        height = 28.dp,
                                        fontSize = 11
                                    )
                                }
                                repeat(7 - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        }
                    }
                } else {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("所在周次", fontSize = 12.sp, color = c.sub)
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { if (evWeek > 1) evWeek-- }, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(30.dp)) { Text("−") }
                            Text("第 $evWeek 周", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            OutlinedButton(onClick = { if (evWeek < state.settings.totalWeeks) evWeek++ }, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(30.dp)) { Text("+") }
                        }
                    }
                }
            }

            // 颜色
            Row(
                modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(c.fill).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("颜色", fontSize = 12.sp, color = c.sub)
                Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MACARON_HEX.forEach { hex ->
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(parseHexColor(hex))
                                .let { m -> if (colorHex == hex) m.border(2.dp, c.accent, CircleShape) else m }
                                .clickable { colorHex = hex }
                        )
                    }
                }
            }

            // 操作按钮
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (isEdit) {
                    OutlinedButton(
                        onClick = {
                            if (!delArmed) { delArmed = true; return@OutlinedButton }
                            existingCourse?.let { state.deleteCustomCourse(it.id) }
                            existingEvent?.let { state.deleteCustomEvent(it.id) }
                            state.showToast("已删除")
                            onDismiss()
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(if (delArmed) "确认删除？" else "删除", color = c.danger)
                    }
                } else {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f)) { Text("取消") }
                }
                Button(
                    onClick = {
                        val clean = name.trim()
                        if (clean.isEmpty()) { state.showToast("请填写名称"); return@Button }
                        val pList = periods.toList().sorted().ifEmpty { listOf(initPeriod) }
                        if (isCourse) {
                            val wList = if (rangeMode) {
                                var a = (wkFrom.toIntOrNull() ?: initWeek).coerceIn(1, state.settings.totalWeeks)
                                var b = (wkTo.toIntOrNull() ?: initWeek).coerceIn(1, state.settings.totalWeeks)
                                if (a > b) { val t = a; a = b; b = t }
                                (a..b).filter { w ->
                                    when (parity) {
                                        "odd" -> w % 2 == 1
                                        "even" -> w % 2 == 0
                                        else -> true
                                    }
                                }
                            } else specWeeks.toList().sorted()
                            state.saveCustomCourse(
                                CustomCourse(
                                    id = existingCourse?.id ?: "cc_${System.currentTimeMillis()}",
                                    name = clean, room = room.trim(), teacher = teacher.trim(),
                                    emoji = emoji, colorHex = colorHex, day = day, periods = pList,
                                    weeks = wList.ifEmpty { listOf(initWeek) }
                                )
                            )
                            existingEvent?.let { state.deleteCustomEvent(it.id) }
                        } else {
                            state.saveCustomEvent(
                                CustomEvent(
                                    id = existingEvent?.id ?: "ce_${System.currentTimeMillis()}",
                                    name = clean, note = note.trim(),
                                    emoji = emoji, colorHex = colorHex, day = day, periods = pList,
                                    week = evWeek
                                )
                            )
                            existingCourse?.let { state.deleteCustomCourse(it.id) }
                        }
                        state.showToast(if (isEdit) "已更新" else "已添加")
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = c.accent, contentColor = c.onAccent),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("保存")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JumpWeekSheet(
    state: MainState,
    onJumpWeek: (Int) -> Unit,
    onOpenSemester: () -> Unit,
    onDismiss: () -> Unit
) {
    val c = LocalDzxColors.current
    val realWk = state.currentRealWeek()
    // 🔴 2.2.4：改用 DzxSheet —— ModalBottomSheet 自建 Dialog 窗口读不到 Activity 的
    //    导航栏 insets，底部「显示周末 / 学期设置」被系统三键切掉一半。
    //    DzxSheet 用 Activity 窗口实测值补底部安全区，这里不再手写 padding(bottom)。
    DzxSheet(onDismiss = onDismiss, extra = 16.dp, fullyExpanded = true) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("跳到第几周", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text("共 ${state.settings.totalWeeks} 周，点一下直接跳过去", fontSize = 12.sp, color = c.sub)
            // 🔧 2.2.5：默认铺开全部周次，不做内部滚动。
            // 之前周次格固定 42dp 高，学期周数多时会把底部两个按钮顶出屏幕；
            // 现在按总周数自适应行高，让全部周次 + 按钮一次性完整露出。
            val rows = (state.settings.totalWeeks + 4) / 5
            val cellH = when {
                rows >= 7 -> 30.dp
                rows >= 6 -> 34.dp
                rows >= 5 -> 38.dp
                else -> 42.dp
            }
            (1..state.settings.totalWeeks).chunked(5).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { w ->
                        val isCur = w == state.selectedWeek
                        val isReal = w == realWk
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(cellH)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isCur) c.accent else c.fill)
                                .let { m -> if (isReal && !isCur) m.border(1.5.dp, c.accent, RoundedCornerShape(10.dp)) else m }
                                .clickable { onJumpWeek(w); onDismiss() },
                            contentAlignment = Alignment.Center
                        ) {
                            Text("$w", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (isCur) c.onAccent else c.text)
                        }
                    }
                    repeat(5 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DzxButton(
                    // 文案表明「点了会发生什么」，而不是只写「周末」让人猜
                    text = if (state.settings.fiveDay) "显示周末" else "隐藏周末",
                    primary = false,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        val next = !state.settings.fiveDay
                        state.updateSettings { it.copy(fiveDay = next) }
                        state.showToast(if (next) "已只看工作日" else "已显示周末")
                        onDismiss()
                    }
                )
                DzxButton(
                    text = "学期设置",
                    primary = true,
                    modifier = Modifier.weight(1f),
                    onClick = { onDismiss(); onOpenSemester() }
                )
            }
        }
    }
}
