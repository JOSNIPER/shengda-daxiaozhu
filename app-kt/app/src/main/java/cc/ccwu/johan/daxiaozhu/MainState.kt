package cc.ccwu.johan.daxiaozhu

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import cc.ccwu.johan.daxiaozhu.data.*
import cc.ccwu.johan.daxiaozhu.net.*
import cc.ccwu.johan.daxiaozhu.notify.ClassAlarmReceiver
import cc.ccwu.johan.daxiaozhu.ui.theme.MACARON_HEX
import cc.ccwu.johan.daxiaozhu.ui.theme.TEA_HEX
import cc.ccwu.johan.daxiaozhu.ui.theme.parseHexColor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

enum class MainTab { SCHEDULE, STUDY, LIFE, ME }
enum class SubPage { NONE, CALENDAR, ABOUT, ACCOUNTS, SETTINGS, DISPLAY, NOTICE, STEPS, ARCHIVE, CLASS_NOTIFY }

data class NextBannerState(
    val tag: String,
    val title: String,
    val subtitle: String,
    val sideText: String = "",
    val remindText: String = "",
    val mode: String = "done" // live | soon | done
)

class MainState(private val ctx: Context) {
    val store = LocalStore(ctx)

    var settings by mutableStateOf(store.loadSettings())
    var profile by mutableStateOf(store.loadProfile())
    var courses by mutableStateOf(store.loadCourses())
    var grades by mutableStateOf(store.loadGrades())
    var customCourses by mutableStateOf(store.loadCustomCourses())
    var customEvents by mutableStateOf(store.loadCustomEvents())
    var courseNotes by mutableStateOf(store.loadCourseNotes())

    var jwUser by mutableStateOf(store.loadJwCred().first)
    var jwSyncedAt by mutableStateOf(store.loadJwSyncedAt())
    var jwSyncing by mutableStateOf(false)

    private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** Activity 销毁时取消后台协程，避免持有旧 Context 泄漏、重复弹 toast。 */
    fun dispose() { bgScope.cancel() }

    var cxPhone by mutableStateOf(store.loadCxCred().first)
    var cxData by mutableStateOf(store.loadCxData())
    var cxScanning by mutableStateOf(false)
    var cxProgressText by mutableStateOf("")
    var cxProgressCurrent by mutableIntStateOf(0)
    var cxProgressTotal by mutableIntStateOf(0)
    /** 2.2.12：章节进度是单独一键刷新的，跟全量扫描的进度条分开。 */
    var cxProgressBusy by mutableStateOf(false)
    var cxProgressBusyText by mutableStateOf("")
    var cxSignHide by mutableStateOf(false)
    var cxTab by mutableIntStateOf(0) // 0=作业, 1=课程

    var currentTab by mutableStateOf(MainTab.SCHEDULE)
    var studyTab by mutableIntStateOf(0) // 0=课程, 1=成绩, 2=学习通
    var subPage by mutableStateOf(SubPage.NONE)
    /** 显示设置的浮窗形态开关（整页里可以切回来做快速调整）。 */
    var showDisplaySheet by mutableStateOf(false)
    /** 正在阅读的公告（用于应用内正文页）。 */
    var noticeDetail by mutableStateOf<cc.ccwu.johan.daxiaozhu.net.NoticeClient.Notice?>(null)

    /** 兜底：用系统浏览器打开某个网址。 */
    fun openInBrowser(url: String) {
        runCatching {
            ctx.startActivity(
                android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))
            )
        }
    }

    var selectedWeek by mutableIntStateOf(currentRealWeek())
    var dayCursor by mutableStateOf(ScheduleUtils.todayZero())
    var toastText by mutableStateOf<String?>(null)

    init {
        CookieHttp.loadCookies(store.loadCookiesJson())
        // 🔧 ext 版（外校精简版）：只有一个作息来源。首启没有导入作息时给默认模板
        //    （第1节 08:00 起、每节 45 分钟、课间 10 分钟），导入 JSON 或自定义编辑后覆盖。
        if (cc.ccwu.johan.daxiaozhu.data.EXT_EDITION && settings.customTimes.isEmpty()) {
            settings = settings.copy(
                customTimes = TimetableJson.defaultCustomTimes(settings.unitCount)
            )
            store.saveSettings(settings)
        }
        settings = store.assignAutoColors(courses, settings)
        syncAlarms()
    }

    fun showToast(msg: String) {
        toastText = msg
    }

    fun openWeb(url: String, title: String) {
        val it = Intent(ctx, WebActivity::class.java).apply {
            putExtra("url", url)
            putExtra("title", title)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ctx.startActivity(it)
    }

    fun currentRealWeek(): Int {
        val w = ScheduleUtils.weekOf(ScheduleUtils.todayZero(), settings.startDate)
        return w.coerceIn(1, settings.totalWeeks.coerceAtLeast(1))
    }

    fun updateSettings(block: (AppSettings) -> AppSettings) {
        settings = block(settings)
        store.saveSettings(settings)
        syncAlarms()
    }

    fun courseColor(courseName: String): Color {
        val key = courseName.trim()
        val manual = settings.courseColors[key]
        if (!manual.isNullOrBlank()) return parseHexColor(manual)
        return if (settings.colorTheme == "tea") {
            val idx = (key.hashCode().toLong() and 0x7fffffffL) % TEA_HEX.size
            parseHexColor(TEA_HEX[idx.toInt()])
        } else {
            // 🔴 abs(Int.MIN_VALUE) 仍为负，取模会得到负下标导致整页组合崩溃。
            //    用 toLong() & 0x7fffffff 保证非负（旧版 JS 的 Math.abs 无此问题）。
            val idx = (key.hashCode().toLong() and 0x7fffffffL) % MACARON_HEX.size
            val auto = settings.autoColors[key] ?: MACARON_HEX[idx.toInt()]
            parseHexColor(auto)
        }
    }

    fun noteOf(courseName: String): CourseNote = courseNotes[courseName.trim()] ?: CourseNote()

    fun saveCourseNote(courseName: String, note: CourseNote) {
        val key = courseName.trim()
        if (key.isEmpty()) return
        val next = courseNotes.toMutableMap()
        if (note.remind.isBlank() && note.todos.isEmpty()) next.remove(key)
        else next[key] = note
        courseNotes = next
        store.saveCourseNotes(next)
        syncAlarms()
    }

    fun badgeKind(courseName: String): String {
        val n = noteOf(courseName)
        if (n.todos.any { !it.done }) return "todo"
        if (n.remind.isNotBlank()) return "remind"
        return ""
    }

    fun saveCustomCourse(item: CustomCourse) {
        val next = customCourses.filterNot { it.id == item.id } + item
        customCourses = next
        store.saveCustomCourses(next)
        syncAlarms()
    }

    fun deleteCustomCourse(id: String) {
        val next = customCourses.filterNot { it.id == id }
        customCourses = next
        store.saveCustomCourses(next)
        syncAlarms()
    }

    fun saveCustomEvent(item: CustomEvent) {
        val next = customEvents.filterNot { it.id == item.id } + item
        customEvents = next
        store.saveCustomEvents(next)
        syncAlarms()
    }

    fun deleteCustomEvent(id: String) {
        val next = customEvents.filterNot { it.id == id }
        customEvents = next
        store.saveCustomEvents(next)
        syncAlarms()
    }

    fun setHidden(code: String, hide: Boolean) {
        updateSettings { s ->
            val next = s.hiddenCodes.toMutableSet()
            if (hide) next.add(code) else next.remove(code)
            s.copy(hiddenCodes = next)
        }
    }

    fun importBackup(raw: String): Result<Int> {
        val res = store.importBackupJson(raw)
        if (res.isSuccess) {
            customCourses = store.loadCustomCourses()
            customEvents = store.loadCustomEvents()
            courseNotes = store.loadCourseNotes()
            syncAlarms()
        }
        return res
    }

    /* ---------------- 2.3.0 外校模式：AI 课表 JSON 导入 ---------------- */

    /**
     * 导出档案 JSON（路线 B：实时派生视图）。
     * 只含学期作息、课表（含待办/提醒）、自定义日程、颜色等学习数据；
     * 🔴 不含姓名/学号/班级等个人信息，也不含任何账号密码凭据。
     * UI 每次修改后导出的都是最新值。
     */
    fun exportProfileJson(): String = ProfileJson.export(
        profile = profile,
        settings = settings,
        courses = courses,
        courseNotes = courseNotes,
        customCourses = customCourses,
        customEvents = customEvents
    )

    /**
     * 应用解析好的档案。
     * full=false（仅导入课表）：只覆盖 课表/学期设置/作息/个人信息（JSON 给了才动），
     *   待办备注、自定义日程、颜色全部保留 —— 给 AI 生成的课表用。
     * full=true（全量恢复）：整体覆盖内部数据 —— 给换机复制粘贴的完整档案用。
     */
    fun applyProfileImport(res: ProfileJson.Parsed, full: Boolean) {
        if (full) {
            // 个人信息
            res.profile?.let {
                profile = it
                store.saveProfile(it)
            }
            // 学期设置 + 作息 + 外校模式标志（档案恢复后课表就是自己的，无需再导）
            updateSettings { s ->
                s.copy(
                    externalMode = true,
                    semester = res.semesterName ?: s.semester,
                    startDate = res.startDate ?: s.startDate,
                    totalWeeks = res.totalWeeks ?: s.totalWeeks,
                    unitCount = res.unitCount ?: s.unitCount,
                    customTimes = res.customTimes ?: s.customTimes,
                    hiddenCodes = res.hiddenCodes ?: s.hiddenCodes,
                    courseColors = res.courseColors ?: s.courseColors
                )
            }
            // 课表 + 待办备注（整体替换）
            res.courses?.let {
                courses = it
                store.saveCourses(it)
            }
            res.courseNotes?.let {
                courseNotes = it
                store.saveCourseNotes(it)
            }
            // 自定义日程（整体替换）
            res.customCourses?.let {
                customCourses = it
                store.saveCustomCourses(it)
            }
            res.customEvents?.let {
                customEvents = it
                store.saveCustomEvents(it)
            }
        } else {
            // 仅导入课表：个人信息也允许带过来（AI 会填），但自定义日程/待办/颜色不动
            res.profile?.let {
                if (it.name.isNotBlank() || it.className.isNotBlank()) {
                    profile = it
                    store.saveProfile(it)
                }
            }
            updateSettings { s ->
                s.copy(
                    externalMode = true,
                    semester = res.semesterName ?: s.semester,
                    startDate = res.startDate ?: s.startDate,
                    totalWeeks = res.totalWeeks ?: s.totalWeeks,
                    unitCount = res.unitCount ?: s.unitCount,
                    customTimes = res.customTimes ?: s.customTimes
                )
            }
            res.courses?.let {
                courses = it
                store.saveCourses(it)
            }
            // AI 课表里带了待办就合并进来（仅新增课名，不覆盖已有）
            res.courseNotes?.let { incoming ->
                val next = courseNotes.toMutableMap()
                incoming.forEach { (k, v) -> if (!next.containsKey(k)) next[k] = v }
                courseNotes = next
                store.saveCourseNotes(next)
            }
        }
        settings = store.assignAutoColors(courses, settings)
        selectedWeek = currentRealWeek()
        syncAlarms()
    }

    /** 个人信息编辑（ProfileSheet 保存用，ext 版/std 版都可改）。 */
    fun saveProfileInfo(p: StudentProfile) {
        profile = p
        store.saveProfile(p)
        showToast("个人信息已保存")
    }

    /**
     * 应用一份解析好的课表 JSON：覆盖 courses + profile + 学期设置，
     * 开启 externalMode。startDate 由导入预览保证非空（JSON 缺失时用户补填）。
     */
    fun applyTimetableImport(res: TimetableJson.Result, startDate: String) {
        profile = res.profile
        store.saveProfile(res.profile)
        courses = res.courses
        store.saveCourses(res.courses)
        updateSettings { s ->
            s.copy(
                externalMode = true,
                semester = res.semesterName.ifBlank { s.semester },
                startDate = startDate,
                totalWeeks = res.totalWeeks,
                unitCount = res.unitCount,
                customTimes = res.customTimes
            )
        }
        settings = store.assignAutoColors(res.courses, settings)
        selectedWeek = currentRealWeek()
        syncAlarms()
        showToast("导入成功，已进入外校模式")
    }

    /** 退出外校模式：清掉导入的课表与外校标志，回到本校教务（未登录=演示数据）。 */
    fun exitExternalMode() {
        store.clearJwSyncedData()
        updateSettings { s -> s.copy(externalMode = false, customTimes = emptyList()) }
        profile = store.loadProfile()
        courses = store.loadCourses()
        grades = store.loadGrades()
        syncAlarms()
        showToast("已退出外校模式")
    }

    /* ---------------- 教务系统真实登录与同步 ---------------- */
    suspend fun bindAndSyncJw(user: String, pass: String, code: String, uid: String): Result<String> {
        if (jwSyncing) return Result.failure(Exception("正在同步中，请稍候"))
        jwSyncing = true
        return try {
            val res = withContext(Dispatchers.IO) {
                KingoClient.loginCas(user.trim(), pass, code.trim(), uid)
                KingoClient.syncAll(user.trim())
            }
            store.saveJwCred(user.trim(), pass)
            store.saveCookiesJson(CookieHttp.dumpCookies())
            applyJwResult(user.trim(), res)
            Result.success("同步成功，共 ${res.courses.size} 条排课")
        } catch (e: Throwable) {
            Result.failure(e)
        } finally {
            jwSyncing = false
        }
    }

    suspend fun syncJwQuick(): Result<String> {
        val (u, _) = store.loadJwCred()
        if (u.isBlank()) return Result.failure(KingoException("请先绑定教务账号", "auth"))
        if (jwSyncing) return Result.failure(Exception("正在同步中"))
        jwSyncing = true
        return try {
            val res = withContext(Dispatchers.IO) {
                KingoClient.syncAll(u)
            }
            store.saveCookiesJson(CookieHttp.dumpCookies())
            applyJwResult(u, res)
            Result.success("同步成功，共 ${res.courses.size} 条排课")
        } catch (e: Throwable) {
            Result.failure(e)
        } finally {
            jwSyncing = false
        }
    }

    private fun applyJwResult(user: String, res: KingoClient.SyncResult) {
        jwUser = user
        profile = res.profile
        store.saveProfile(res.profile)
        courses = res.courses
        store.saveCourses(res.courses)
        if (res.grades.isNotEmpty()) {
            grades = res.grades
            store.saveGrades(res.grades)
        }
        val now = System.currentTimeMillis()
        jwSyncedAt = now
        store.saveJwSyncedAt(now)
        updateSettings { s ->
            s.copy(
                semester = res.semester.ifBlank { s.semester },
                totalWeeks = res.totalWeeks,
                unitCount = res.unitCount
            )
        }
        settings = store.assignAutoColors(res.courses, settings)
        selectedWeek = currentRealWeek()
        syncAlarms()
    }

    fun unbindJw() {
        store.clearJwCred()
        store.clearJwSyncedData()
        CookieHttp.clearDomainCookies("shengda.edu.cn")
        store.saveCookiesJson(CookieHttp.dumpCookies())
        jwUser = ""
        jwSyncedAt = 0L
        profile = StudentProfile()
        courses = store.loadCourses()
        grades = store.loadGrades()
        syncAlarms()
        showToast("已解除教务绑定，恢复示例数据")
    }

    /* ---------------- 学习通真实登录与扫描 ---------------- */
    suspend fun loginCx(phone: String, pass: String): Result<Unit> {
        val cleanPhone = phone.trim()
        return try {
            withContext(Dispatchers.IO) {
                ChaoxingClient.login(cleanPhone, pass)
            }
            val changedUser = cxPhone.isNotBlank() && cxPhone != cleanPhone
            store.saveCxCred(cleanPhone, pass)
            store.saveCookiesJson(CookieHttp.dumpCookies())
            cxPhone = cleanPhone
            if (changedUser) {
                cxData = null
                store.saveCxData(null)
            }
            Result.success(Unit)
        } catch (e: Throwable) {
            Result.failure(e)
        }
    }

    fun startCxRescanInBackground() {
        bgScope.launch {
            rescanCx().onSuccess { scanMsg ->
                showToast("$scanMsg，正在读章节进度")
                // 登录成功后顺手刷一次进度：很多用户不会主动去找那个小按钮，
                // 直接在学习页看到 0/0 或 15/15，才知道有这个功能。
                refreshCxProgress().onSuccess { p -> showToast(p) }
                    .onFailure { showToast("进度稍后可在学习页点「刷新进度」重试") }
            }.onFailure { showToast(it.message ?: "学习通扫描失败") }
        }
    }

    suspend fun rescanCx(): Result<String> {
        val (phone, pass) = store.loadCxCred()
        if (phone.isBlank()) return Result.failure(CxException("请先在「账号管理」绑定学习通", "auth"))
        if (cxScanning) return Result.failure(Exception("正在检查中"))
        cxScanning = true
        cxProgressCurrent = 0
        cxProgressTotal = 0
        cxProgressText = "正在获取学习通课程列表…"
        // 🔴 进度回调来自 IO 线程，不能直接写 Compose State。用开关收集后
        //    统一在主线程写入，避免快照异常/进度条不刷新。
        var paused = false
        var pendingI = 0
        var pendingN = 0
        var pendingTitle = ""
        fun report(i: Int, n: Int, title: String) {
            pendingI = i; pendingN = n; pendingTitle = title
            if (!paused) {
                paused = true
                // 拼到主线程节流刷新；连续回调只保留最新值
                bgScope.launch {
                    cxProgressCurrent = pendingI
                    cxProgressTotal = pendingN
                    cxProgressText = "正在加载第 $pendingI / $pendingN 门：$pendingTitle"
                    paused = false
                }
            }
        }
        return try {
            val scan = withContext(Dispatchers.IO) {
                try {
                    ChaoxingClient.scanAll { i, n, title -> report(i, n, title) }
                } catch (e: CxException) {
                    if (e.kind == "auth" && pass.isNotBlank()) {
                        ChaoxingClient.login(phone, pass)
                        ChaoxingClient.scanAll { i, n, title -> report(i, n, title) }
                    } else throw e
                }
            }
            store.saveCookiesJson(CookieHttp.dumpCookies())
            // 🔴 进度是「一键刷新」单独抓的，全量扫描不带这个字段。
            //    直接覆盖会把老进度清零，所以按课程 id 保留还存在的那些。
            val keep = cxData?.progresses.orEmpty().filter { p ->
                scan.courses.any { it.courseId == p.courseId }
            }
            val merged = if (keep.isEmpty()) scan else scan.copy(progresses = keep)
            cxData = merged
            store.saveCxData(merged)
            val failedHint = if (merged.failed.isEmpty()) "" else "，${merged.failed.size} 门没读到"
            Result.success("已刷新，${scan.works.count { it.bucket != "done" }} 项待办$failedHint")
        } catch (e: Throwable) {
            Result.failure(e)
        } finally {
            cxScanning = false
            cxProgressCurrent = 0
            cxProgressTotal = 0
            cxProgressText = ""
        }
    }

    fun refreshCxProgressInBackground() {
        bgScope.launch {
            refreshCxProgress()
                .onSuccess { showToast(it) }
                .onFailure { showToast(it.message ?: "进度刷新失败") }
        }
    }

    /**
     * 2.2.12：只读刷新全部课程的章节任务点进度。
     * 跟「重新检查」分开：那条链路要抓作业+签到，慢；这里只问进度，而且不改任何学习记录。
     */
    suspend fun refreshCxProgress(): Result<String> {
        val courses = cxData?.courses.orEmpty()
        if (courses.isEmpty()) return Result.failure(Exception("请先点「重新检查」拉取课程列表"))
        if (cxProgressBusy) return Result.failure(Exception("正在刷新进度"))
        cxProgressBusy = true
        val (phone, pass) = store.loadCxCred()
        return try {
            val result = withContext(Dispatchers.IO) {
                val list = mutableListOf<CxProgress>()
                val failed = mutableListOf<String>()
                for ((i, crs) in courses.withIndex()) {
                    withContext(Dispatchers.Main) {
                        cxProgressBusyText = "正在读取第 ${i + 1}/${courses.size} 门：${crs.title}"
                    }
                    try {
                        list.add(ChaoxingClient.fetchCourseProgress(crs))
                    } catch (e: CxException) {
                        if (e.kind == "auth" && pass.isNotBlank()) {
                            // 登录过期就重登一次；这里再失败会冒泡到最外层，直接提示用户重新绑定
                            ChaoxingClient.login(phone, pass)
                            list.add(ChaoxingClient.fetchCourseProgress(crs))
                        } else {
                            failed.add(crs.title)
                        }
                    } catch (_: Throwable) {
                        failed.add(crs.title)
                    }
                }
                list.toList() to failed.toList()
            }
            val (list, failed) = result
            store.saveCookiesJson(CookieHttp.dumpCookies())
            // 全军覆没时如实报错，别把旧进度清掉又弹「已刷新 0 门」这种假成功
            if (list.isEmpty() && failed.isNotEmpty()) {
                return Result.failure(CxException(
                    "${failed.size} 门全没读到，先看「${failed.first()}」：可能登录过期或页面改版", "parse"
                ))
            }
            cxData?.let { cur ->
                val merged = cur.copy(
                    progresses = if (list.isEmpty()) cur.progresses else list,
                    failed = (cur.failed + failed).distinct()
                )
                cxData = merged
                store.saveCxData(merged)
            }
            val hint = if (failed.isEmpty()) "" else "，${failed.size} 门没读到"
            Result.success("已刷新 ${list.size} 门进度$hint")
        } catch (e: Throwable) {
            Result.failure(e)
        } finally {
            cxProgressBusy = false
            cxProgressBusyText = ""
        }
    }

    fun unbindCx() {
        store.clearCxCred()
        CookieHttp.clearDomainCookies("chaoxing.com")
        store.saveCookiesJson(CookieHttp.dumpCookies())
        cxPhone = ""
        cxData = null
        showToast("已断开学习通")
    }

    fun visibleDays(): List<Int> = if (settings.fiveDay) listOf(0, 1, 2, 3, 4) else listOf(0, 1, 2, 3, 4, 5, 6)

    data class OccItem(
        val name: String,
        val room: String,
        val teacher: String,
        val code: String = "",
        val isCustom: Boolean = false
    )

    fun occupancyWithCustom(week: Int): Map<String, List<OccItem>> {
        val map = mutableMapOf<String, MutableList<OccItem>>()
        courses.forEach { c ->
            if (c.code in settings.hiddenCodes) return@forEach
            if (week !in c.weeks) return@forEach
            val item = OccItem(c.name, c.room, c.teacher, c.code, false)
            c.slots.forEach { s ->
                map.getOrPut("${s.day}:${s.period}") { mutableListOf() }.add(item)
            }
        }
        customCourses.forEach { cc ->
            if (week !in cc.weeks) return@forEach
            val label = (if (cc.emoji.isNotBlank()) "${cc.emoji} " else "") + cc.name
            val item = OccItem(label, cc.room, cc.teacher, "", true)
            cc.periods.forEach { p ->
                map.getOrPut("${cc.day}:$p") { mutableListOf() }.add(item)
            }
        }
        customEvents.forEach { ce ->
            if (ce.week != week) return@forEach
            val label = (if (ce.emoji.isNotBlank()) "${ce.emoji} " else "") + ce.name
            val item = OccItem(label, ce.note.ifBlank { "自定义日程" }, "", "", true)
            ce.periods.forEach { p ->
                map.getOrPut("${ce.day}:$p") { mutableListOf() }.add(item)
            }
        }
        return map
    }

    fun computeNextBanner(): NextBannerState {
        val today = ScheduleUtils.todayZero()
        val wk = ScheduleUtils.weekOf(today, settings.startDate)
        val total = settings.totalWeeks
        if (wk < 1 || wk > total) {
            return NextBannerState(
                tag = "今天",
                title = if (wk < 1) "还没开学" else "学期已结束",
                subtitle = if (wk < 1) "开学日期：${settings.startDate}" else "本学期课程已结束"
            )
        }
        val tt = ScheduleUtils.timesForExt(settings, today)
        val occ = occupancyWithCustom(wk)
        val nowCal = Calendar.getInstance()
        val nowMin = nowCal.get(Calendar.HOUR_OF_DAY) * 60 + nowCal.get(Calendar.MINUTE)
        val dayIdx = (today.get(Calendar.DAY_OF_WEEK) + 5) % 7

        var curP = -1
        var curItems: List<OccItem>? = null
        var curS = 0; var curE = 0
        var nextP = -1
        var nextItems: List<OccItem>? = null
        var nextS = 0

        for (p in 0 until minOf(settings.unitCount, tt.size)) {
            val here = occ["$dayIdx:$p"] ?: continue
            val s = ScheduleUtils.toMin(tt[p].first) ?: continue
            val e = ScheduleUtils.toMin(tt[p].second) ?: continue
            if (nowMin in s..e) {
                curP = p; curItems = here; curS = s; curE = e
                continue
            }
            if (s > nowMin && nextItems == null) {
                nextP = p; nextItems = here; nextS = s
                break
            }
        }

        fun hhmm(m: Int) = "%02d:%02d".format(m / 60, m % 60)

        if (curItems != null && curP >= 0) {
            val main = curItems.first()
            val left = curE - nowMin
            val remind = if (!main.isCustom) noteOf(main.name).remind else ""
            val nxtText = if (nextItems != null) {
                val nm = nextItems.first()
                "下一节 ${hhmm(nextS)} ${nm.name}" + if (nm.room.isNotBlank()) " @${nm.room}" else ""
            } else ""
            return NextBannerState(
                tag = "正在上",
                title = main.name,
                subtitle = "${main.room.ifBlank { "教室没写" }} · ${hhmm(curS)}–${hhmm(curE)} · 还剩 $left 分钟",
                sideText = nxtText,
                remindText = remind,
                mode = "live"
            )
        }

        if (nextItems != null && nextP >= 0) {
            val main = nextItems.first()
            val gap = nextS - nowMin
            val remind = if (!main.isCustom) noteOf(main.name).remind else ""
            return NextBannerState(
                tag = "下一节",
                title = main.name,
                subtitle = "${hhmm(nextS)} – ${main.room.ifBlank { "教室没写" }}",
                sideText = if (gap <= 60) "$gap 分钟后上课" else "",
                remindText = remind,
                mode = "soon"
            )
        }

        for (off in 1..14) {
            val d2 = ScheduleUtils.addDays(today, off)
            val w2 = ScheduleUtils.weekOf(d2, settings.startDate)
            if (w2 < 1 || w2 > total) break
            val tt2 = ScheduleUtils.timesForExt(settings, d2)
            val occ2 = occupancyWithCustom(w2)
            val di2 = (d2.get(Calendar.DAY_OF_WEEK) + 5) % 7
            for (p in 0 until minOf(settings.unitCount, tt2.size)) {
                val here2 = occ2["$di2:$p"] ?: continue
                val main = here2.first()
                val tag = (if (off == 1) "明天" else "周${ScheduleUtils.DAY_CN[di2]}") + " " + ScheduleUtils.formatMd(d2)
                val remind = if (!main.isCustom) noteOf(main.name).remind else ""
                return NextBannerState(
                    tag = tag,
                    title = "${tt2[p].first} ${main.name}",
                    subtitle = main.room.ifBlank { "教室没写" },
                    remindText = remind,
                    mode = "done"
                )
            }
        }

        return NextBannerState("今天", "课上完了", "近期暂无更多安排")
    }

    fun syncAlarms(): Int {
        if (!settings.classNotify) {
            ClassAlarmReceiver.syncAlarms(ctx.applicationContext, emptyList())
            return 0
        }
        val list = mutableListOf<AlarmEntry>()
        val base = ScheduleUtils.todayZero()
        val nowMs = System.currentTimeMillis()
        val aheadMin = settings.classNotifyMinutes.coerceIn(1, 120)
        for (off in 0 until 6) {
            val d = ScheduleUtils.addDays(base, off)
            val w = ScheduleUtils.weekOf(d, settings.startDate)
            if (w < 1 || w > settings.totalWeeks) continue
            val tt = ScheduleUtils.timesForExt(settings, d)
            val occ = occupancyWithCustom(w)
            val di = (d.get(Calendar.DAY_OF_WEEK) + 5) % 7
            var prevSig = ""
            for (p in 0 until minOf(settings.unitCount, tt.size)) {
                val here = occ["$di:$p"]
                if (here.isNullOrEmpty()) { prevSig = ""; continue }
                val c = here.first()
                val sig = "${c.name}@${c.room}"
                if (sig == prevSig) continue
                prevSig = sig
                val min = ScheduleUtils.toMin(tt[p].first) ?: continue
                val cal = (d.clone() as Calendar).apply {
                    set(Calendar.HOUR_OF_DAY, min / 60)
                    set(Calendar.MINUTE, min % 60)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                val triggerAt = cal.timeInMillis - aheadMin * 60 * 1000L
                if (triggerAt <= nowMs) continue
                val remind = if (!c.isCustom) noteOf(c.name).remind else ""
                val parts = mutableListOf(tt[p].first)
                if (c.room.isNotBlank()) parts.add("@${c.room}")
                if (remind.isNotBlank()) parts.add("🔔 $remind")
                list.add(
                    AlarmEntry(
                        id = off * 100 + p + 1,
                        triggerAtMs = triggerAt,
                        title = "$aheadMin 分钟后上课 · ${c.name}",
                        body = parts.joinToString(" · ")
                    )
                )
            }
        }
        ClassAlarmReceiver.syncAlarms(ctx.applicationContext, list)
        return list.size
    }
}
