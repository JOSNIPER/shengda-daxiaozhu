package cc.ccwu.johan.daxiaozhu.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class LocalStore(context: Context) {
    private val ctx: Context = context.applicationContext
    private val sp = ctx.getSharedPreferences("daxiaozhu_v2_local", Context.MODE_PRIVATE)

    fun loadSettings(): AppSettings {
        val raw = sp.getString("settings", null) ?: return AppSettings()
        return try {
            val o = JSONObject(raw)
            val hidden = mutableSetOf<String>()
            o.optJSONArray("hiddenCodes")?.let { arr ->
                for (i in 0 until arr.length()) hidden.add(arr.optString(i))
            }
            val cColors = mutableMapOf<String, String>()
            o.optJSONObject("courseColors")?.let { obj ->
                obj.keys().forEach { k -> cColors[k] = obj.optString(k) }
            }
            val aColors = mutableMapOf<String, String>()
            o.optJSONObject("autoColors")?.let { obj ->
                obj.keys().forEach { k -> aColors[k] = obj.optString(k) }
            }
            // 🔧 2.2.6：迁移老用户的背景色默认值。
            //    2.2.6 之前「第 1 个套餐·暖棕」用的是 bg=pure（纯白 #FFFFFF），
            //    现在第 1 个改成「米白」（bg=warm #F3EFEA）。老用户库里存着
            //    themePreset="warm" + bgTheme="pure"，不迁移的话他们看到的还是纯白，
            //    拿不到米白 —— 这里按「是否命中旧暖棕套餐的三通道组合」来判断，
            //    命中才改，用户自己挑过别的组合则不动。
            val rawPreset = o.optString("themePreset", "warm")
            val rawBg = o.optString("bgTheme", "pure")
            val rawSurface = o.optString("surfaceTheme", "warm")
            val rawAccent = o.optString("accentTheme", "brown")
            val isLegacyWarmPreset = rawPreset == "warm" &&
                rawBg == "pure" && rawSurface == "warm" && rawAccent == "brown"

            // 🔧 2.2.29：其余套餐的浅背景从 soft/pure 换成带色调的 *-tint，
            //    让卡片轮廓可见。仅当「套餐 id + 三通道」完整命中旧组合才迁移，
            //    用户自己搭配过的组合一律不动。
            val legacyPresetBg = mapOf(
                "cool" to ("soft" to "cool-tint"),
                "moss" to ("soft" to "mint-tint"),
                "sakura" to ("pure" to "rose-tint"),
                "ink" to ("pure" to "gray-tint"),
                "violet" to ("soft" to "violet-tint")
            )
            val migratedBg = when {
                isLegacyWarmPreset -> "warm"
                rawPreset == "warm" -> rawBg
                else -> {
                    val (oldBg, newBg) = legacyPresetBg[rawPreset] ?: ("" to rawBg)
                    if (rawBg == oldBg) newBg else rawBg
                }
            }

            AppSettings(
                semester = o.optString("semester", "2026-2027 学年 第一学期"),
                startDate = o.optString("startDate", "2026-09-07"),
                totalWeeks = o.optInt("totalWeeks", 18).coerceIn(1, 60),
                unitCount = o.optInt("unitCount", 10).coerceIn(8, 14),
                fiveDay = o.optBoolean("fiveDay", false),
                viewMode = o.optString("viewMode", "week"),
                schedMode = o.optString("schedMode", "auto"),
                fontScale = o.optString("fontScale", "std"),
                gridFontScale = o.optString("gridFontScale", "std"),
                colorTheme = o.optString("colorTheme", "macaron"),
                themeMode = o.optString("themeMode", "auto"),
                accentTheme = rawAccent,
                surfaceTheme = rawSurface,
                themePreset = rawPreset,
                bgTheme = migratedBg,
                fontFollowSystem = o.optBoolean("fontFollowSystem", true),
                bottomBarStyle = o.optString("bottomBarStyle", "floating"),
                liquidMotion = o.optBoolean("liquidMotion", true),
                bgImageName = o.optString("bgImageName", ""),
                zeppUser = o.optString("zeppUser", ""),
                zeppPassEnc = o.optString("zeppPassEnc", ""),
                quickSteps = o.optInt("quickSteps", 8011),
                dailySteps = o.optInt("dailySteps", 8011),
                stepDailyStart = o.optString("stepDailyStart", "06:30"),
                stepDailyEnd = o.optString("stepDailyEnd", "07:10"),
                lastSteps = o.optInt("lastSteps", 8011),
                stepAutoDaily = o.optBoolean("stepAutoDaily", false),
                // 🔧 2.3.0 外校模式
                externalMode = o.optBoolean("externalMode", false),
                customTimes = (0 until (o.optJSONArray("customTimes")?.length() ?: 0))
                    .mapNotNull { o.optJSONArray("customTimes")?.optString(it) },
                classNotify = o.optBoolean("classNotify", false),
                classNotifyMinutes = o.optInt("classNotifyMinutes", 15).coerceIn(1, 120),
                hiddenCodes = hidden,
                courseColors = cColors,
                autoColors = aColors,
            )
        } catch (_: Throwable) {
            AppSettings()
        }
    }

    fun saveSettings(s: AppSettings) {
        val o = JSONObject().apply {
            put("semester", s.semester)
            put("startDate", s.startDate)
            put("totalWeeks", s.totalWeeks)
            put("unitCount", s.unitCount)
            put("fiveDay", s.fiveDay)
            put("viewMode", s.viewMode)
            put("schedMode", s.schedMode)
            put("fontScale", s.fontScale)
            put("gridFontScale", s.gridFontScale)
            put("colorTheme", s.colorTheme)
            put("themeMode", s.themeMode)
            put("accentTheme", s.accentTheme)
            put("surfaceTheme", s.surfaceTheme)
            put("themePreset", s.themePreset)
            put("bgTheme", s.bgTheme)
            put("fontFollowSystem", s.fontFollowSystem)
            put("bottomBarStyle", s.bottomBarStyle)
            put("liquidMotion", s.liquidMotion)
            put("bgImageName", s.bgImageName)
            put("zeppUser", s.zeppUser)
            put("zeppPassEnc", s.zeppPassEnc)
            put("quickSteps", s.quickSteps)
            put("dailySteps", s.dailySteps)
            put("stepDailyStart", s.stepDailyStart)
            put("stepDailyEnd", s.stepDailyEnd)
            put("lastSteps", s.lastSteps)
            put("stepAutoDaily", s.stepAutoDaily)
            // 🔧 2.3.0 外校模式
            put("externalMode", s.externalMode)
            put("customTimes", JSONArray(s.customTimes))
            put("classNotify", s.classNotify)
            put("classNotifyMinutes", s.classNotifyMinutes)
            put("hiddenCodes", JSONArray(s.hiddenCodes.toList()))
            put("courseColors", JSONObject(s.courseColors))
            put("autoColors", JSONObject(s.autoColors))
        }
        sp.edit().putString("settings", o.toString()).apply()
    }

    /** 是否处于外校模式（从 settings JSON 直读，避免依赖 loadSettings 全量解析）。 */
    fun isExternalMode(): Boolean {
        val raw = sp.getString("settings", null) ?: return false
        return try { JSONObject(raw).optBoolean("externalMode", false) } catch (_: Throwable) { false }
    }

    fun loadProfile(): StudentProfile {
        // 🔧 2.3.0 外校模式 / ext 版：没有教务账号也要能读到导入或用户编辑过的个人信息
        if (!isExternalMode() && !EXT_EDITION && sp.getString("jw_user", "").isNullOrBlank()) return StudentProfile()
        val stored = sp.getString("profile", null) ?: return StudentProfile()
        // 🔴 安全：姓名/学号/班级/专业整体加密落盘；旧明文读到即迁移重写。
        val raw = CredentialCipher.decrypt(ctx, stored)
            ?: return StudentProfile()
        if (!CredentialCipher.isEncrypted(stored)) {
            sp.edit().putString("profile", CredentialCipher.encrypt(ctx, raw)).apply()
        }
        return try {
            val o = JSONObject(raw)
            StudentProfile(
                name = o.optString("name", "体验同学"),
                studentId = o.optString("studentId", ""),
                major = o.optString("major", ""),
                className = o.optString("className", ""),
                college = o.optString("college", ""),
                enrolledYear = o.optInt("enrolledYear", 2026)
            )
        } catch (_: Throwable) {
            StudentProfile()
        }
    }

    fun saveProfile(p: StudentProfile) {
        val o = JSONObject().apply {
            put("name", p.name)
            put("studentId", p.studentId)
            put("major", p.major)
            put("className", p.className)
            put("college", p.college)
            put("enrolledYear", p.enrolledYear)
        }
        sp.edit().putString("profile", CredentialCipher.encrypt(ctx, o.toString())).apply()
    }

    fun saveJwCred(user: String, pass: String) {
        // 🔴 不再明文落盘：AES-GCM + Android Keystore（见 CredentialCipher）。
        sp.edit()
            .putString("jw_user", user)
            .putString("jw_pass", CredentialCipher.encrypt(ctx, pass))
            .apply()
    }
    fun loadJwCred(): Pair<String, String> {
        val u = sp.getString("jw_user", "") ?: ""
        val p = CredentialCipher.decrypt(ctx, sp.getString("jw_pass", "") ?: "") ?: ""
        return u to p
    }
    fun clearJwCred() {
        sp.edit().remove("jw_user").remove("jw_pass").remove("jw_synced_at").apply()
    }

    fun saveJwSyncedAt(ts: Long) { sp.edit().putLong("jw_synced_at", ts).apply() }
    fun loadJwSyncedAt(): Long = sp.getLong("jw_synced_at", 0L)

    fun saveCxCred(phone: String, pass: String) {
        sp.edit()
            .putString("cx_phone", phone)
            .putString("cx_pass", CredentialCipher.encrypt(ctx, pass))
            .apply()
    }
    fun loadCxCred(): Pair<String, String> {
        val p = sp.getString("cx_phone", "") ?: ""
        val pw = CredentialCipher.decrypt(ctx, sp.getString("cx_pass", "") ?: "") ?: ""
        return p to pw
    }
    fun clearCxCred() {
        sp.edit().remove("cx_phone").remove("cx_pass").remove("cx_data").apply()
    }

    /**
     * 🔴 安全：http_cookies 含 CASTGC（等价免密登录凭证），必须加密落盘。
     * 读到旧明文自动加密重写；解密失败降级为空 Cookie 触发重新登录，不崩溃。
     */
    fun saveCookiesJson(json: String) {
        sp.edit().putString("http_cookies", CredentialCipher.encrypt(ctx, json)).apply()
    }

    fun loadCookiesJson(): String {
        val stored = sp.getString("http_cookies", "") ?: ""
        if (stored.isBlank()) return "[]"
        val plain = CredentialCipher.decrypt(ctx, stored) ?: return "[]"
        if (!CredentialCipher.isEncrypted(stored)) {
            sp.edit().putString("http_cookies", CredentialCipher.encrypt(ctx, plain)).apply()
        }
        return plain
    }

    fun clearJwSyncedData() {
        sp.edit().remove("profile").remove("courses").remove("grades").apply()
    }

    fun loadCourses(): List<CourseItem> {
        val ext = isExternalMode()
        // 🔧 2.3.0 外校模式：课表来自导入的 JSON，不走「未登录=演示数据」的回退；
        //    ext 版导入前也显示演示课表，避免首屏全空
        if (!ext && sp.getString("jw_user", "").isNullOrBlank()) {
            return defaultDemoCourses()
        }
        val raw = sp.getString("courses", null) ?: return defaultDemoCourses()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val wArr = o.optJSONArray("weeks") ?: JSONArray()
                val sArr = o.optJSONArray("slots") ?: JSONArray()
                CourseItem(
                    code = o.optString("code"),
                    name = o.optString("name"),
                    teacher = o.optString("teacher"),
                    room = o.optString("room"),
                    weeks = (0 until wArr.length()).map { wArr.optInt(it) },
                    slots = (0 until sArr.length()).mapNotNull { si ->
                        val so = sArr.optJSONObject(si)
                        if (so == null) null else CourseSlot(so.optInt("day"), so.optInt("period"))
                    }
                )
            }
        } catch (_: Throwable) {
            defaultDemoCourses()
        }
    }

    fun saveCourses(list: List<CourseItem>) {
        val arr = JSONArray()
        list.forEach { c ->
            arr.put(JSONObject().apply {
                put("code", c.code)
                put("name", c.name)
                put("teacher", c.teacher)
                put("room", c.room)
                put("weeks", JSONArray(c.weeks))
                put("slots", JSONArray().apply {
                    c.slots.forEach { s ->
                        put(JSONObject().put("day", s.day).put("period", s.period))
                    }
                })
            })
        }
        sp.edit().putString("courses", arr.toString()).apply()
    }

    fun loadGrades(): List<GradeItem> {
        if (sp.getString("jw_user", "").isNullOrBlank()) return defaultDemoGrades()
        val raw = sp.getString("grades", null) ?: return defaultDemoGrades()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                GradeItem(
                    term = o.optString("term"),
                    name = o.optString("name"),
                    code = o.optString("code"),
                    score = o.optString("score"),
                    gpa = o.optString("gpa"),
                    credit = o.optString("credit"),
                    examType = o.optString("examType", "初修")
                )
            }
        } catch (_: Throwable) {
            defaultDemoGrades()
        }
    }

    fun saveGrades(list: List<GradeItem>) {
        val arr = JSONArray()
        list.forEach { g ->
            arr.put(JSONObject().apply {
                put("term", g.term)
                put("name", g.name)
                put("code", g.code)
                put("score", g.score)
                put("gpa", g.gpa)
                put("credit", g.credit)
                put("examType", g.examType)
            })
        }
        sp.edit().putString("grades", arr.toString()).apply()
    }

    fun saveCxData(d: CxScanData?) {
        if (d == null) {
            sp.edit().remove("cx_data").apply()
            return
        }
        val o = JSONObject().apply {
            put("updatedAt", d.updatedAt)
            put("courses", JSONArray().apply {
                d.courses.forEach { c ->
                    put(JSONObject().apply {
                        put("courseId", c.courseId)
                        put("classId", c.classId)
                        put("cpi", c.cpi)
                        put("title", c.title)
                        put("url", c.url)
                        put("createTimeSec", c.createTimeSec)
                        put("schoolId", c.schoolId)
                    })
                }
            })
            put("works", JSONArray().apply {
                d.works.forEach { w ->
                    put(JSONObject().apply {
                        put("title", w.title)
                        put("courseTitle", w.courseTitle)
                        put("status", w.status)
                        put("bucket", w.bucket)
                        put("leftText", w.leftText)
                        // 🔧 2.2.2beta3：这两个字段以前没落盘，导致更新解析器后
                        // 旧缓存一读回来又变回「剩余2138小时」和老 urgent 档位。
                        w.leftHours?.let { put("leftHours", it) }
                        put("leftPretty", w.leftPretty)
                        put("url", w.url)
                    })
                }
            })
            put("signs", JSONArray().apply {
                d.signs.forEach { s ->
                    put(JSONObject().apply {
                        put("title", s.title)
                        put("courseTitle", s.courseTitle)
                        put("active", s.active)
                        put("url", s.url)
                    })
                }
            })
            put("failed", JSONArray(d.failed))
            // 2.2.12：章节进度单独落盘；老缓存没有这个键时读出空列表。
            put("progresses", JSONArray().apply {
                d.progresses.forEach { p ->
                    put(JSONObject().apply {
                        put("courseId", p.courseId)
                        put("courseTitle", p.courseTitle)
                        put("done", p.done)
                        put("total", p.total)
                        put("pending", p.pending)
                        put("url", p.url)
                    })
                }
            })
        }
        sp.edit().putString("cx_data", o.toString()).apply()
    }

    fun loadCxData(): CxScanData? {
        val raw = sp.getString("cx_data", null) ?: return null
        return try {
            val o = JSONObject(raw)
            val cArr = o.optJSONArray("courses") ?: JSONArray()
            val wArr = o.optJSONArray("works") ?: JSONArray()
            val sArr = o.optJSONArray("signs") ?: JSONArray()
            CxScanData(
                courses = (0 until cArr.length()).mapNotNull { i ->
                    val co = cArr.optJSONObject(i) ?: return@mapNotNull null
                    CxCourse(co.optString("courseId"), co.optString("classId"), co.optString("cpi"),
                        co.optString("title"), co.optString("url"), co.optLong("createTimeSec"),
                        co.optString("schoolId"))
                },
                works = (0 until wArr.length()).mapNotNull { i ->
                    val wo = wArr.optJSONObject(i) ?: return@mapNotNull null
                    val title = wo.optString("title")
                    val courseTitle = wo.optString("courseTitle")
                    val status = wo.optString("status")
                    val leftText = wo.optString("leftText")
                    // 🔧 2.2.2beta3：不信任缓存里存的旧 bucket / leftPretty。
                    // 每次读缓存都从 leftText 重新解析并重新分档，
                    // 这样老用户不用重新登录刷新也能立刻看到「X天X小时」和正确紧急度。
                    val leftHours = CxWorkItem.parseLeftHours(leftText)
                    CxWorkItem(
                        title = title,
                        courseTitle = courseTitle,
                        status = status,
                        bucket = CxWorkItem.bucketOf(status, leftText),
                        leftText = leftText,
                        url = wo.optString("url"),
                        leftHours = leftHours,
                        leftPretty = leftHours?.let { CxWorkItem.prettyLeft(it) } ?: leftText
                    )
                },
                signs = (0 until sArr.length()).mapNotNull { i ->
                    val so = sArr.optJSONObject(i) ?: return@mapNotNull null
                    CxSignItem(so.optString("title"), so.optString("courseTitle"), so.optBoolean("active"), so.optString("url"))
                },
                updatedAt = o.optLong("updatedAt", 0L),
                failed = (0 until (o.optJSONArray("failed")?.length() ?: 0)).mapNotNull { i ->
                    o.optJSONArray("failed")?.optString(i)
                },
                progresses = (0 until (o.optJSONArray("progresses")?.length() ?: 0)).mapNotNull { i ->
                    val po = o.optJSONArray("progresses")?.optJSONObject(i) ?: return@mapNotNull null
                    CxProgress(
                        courseId = po.optString("courseId"),
                        courseTitle = po.optString("courseTitle"),
                        done = po.optInt("done", -1),
                        total = po.optInt("total", -1),
                        pending = po.optInt("pending", -1),
                        url = po.optString("url")
                    )
                }
            )
        } catch (_: Throwable) {
            null
        }
    }

    fun loadCustomCourses(): List<CustomCourse> {
        val raw = sp.getString("customCourses", "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val pArr = o.optJSONArray("periods") ?: JSONArray()
                val wArr = o.optJSONArray("weeks") ?: JSONArray()
                CustomCourse(
                    id = o.optString("id"),
                    name = o.optString("name"),
                    room = o.optString("room"),
                    teacher = o.optString("teacher"),
                    emoji = o.optString("emoji"),
                    colorHex = o.optString("color", "#f8d1c5"),
                    day = o.optInt("day", 0),
                    periods = (0 until pArr.length()).map { pArr.optInt(it) },
                    weeks = (0 until wArr.length()).map { wArr.optInt(it) },
                    createdAt = o.optLong("createdAt", System.currentTimeMillis())
                )
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun saveCustomCourses(list: List<CustomCourse>) {
        val arr = JSONArray()
        list.forEach { c ->
            arr.put(JSONObject().apply {
                put("id", c.id)
                put("type", "course")
                put("name", c.name)
                put("room", c.room)
                put("teacher", c.teacher)
                put("emoji", c.emoji)
                put("color", c.colorHex)
                put("day", c.day)
                put("periods", JSONArray(c.periods))
                put("weeks", JSONArray(c.weeks))
                put("createdAt", c.createdAt)
            })
        }
        sp.edit().putString("customCourses", arr.toString()).apply()
    }

    fun loadCustomEvents(): List<CustomEvent> {
        val raw = sp.getString("customEvents", "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val pArr = o.optJSONArray("periods") ?: JSONArray()
                CustomEvent(
                    id = o.optString("id"),
                    name = o.optString("name"),
                    note = o.optString("note"),
                    emoji = o.optString("emoji"),
                    colorHex = o.optString("color", "#ace2e9"),
                    day = o.optInt("day", 0),
                    periods = (0 until pArr.length()).map { pArr.optInt(it) },
                    week = o.optInt("week", 1),
                    createdAt = o.optLong("createdAt", System.currentTimeMillis())
                )
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun saveCustomEvents(list: List<CustomEvent>) {
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(JSONObject().apply {
                put("id", e.id)
                put("type", "event")
                put("name", e.name)
                put("note", e.note)
                put("emoji", e.emoji)
                put("color", e.colorHex)
                put("day", e.day)
                put("periods", JSONArray(e.periods))
                put("week", e.week)
                put("createdAt", e.createdAt)
            })
        }
        sp.edit().putString("customEvents", arr.toString()).apply()
    }

    // ── 刷步历史（明文即可：只有步数/时间/结果，不含账号密码或个人信息） ──
    companion object {
        private const val STEP_HISTORY_KEY = "stepHistory"
        private const val STEP_HISTORY_MAX = 50
    }

    fun loadStepHistory(): List<StepRecord> {
        val raw = sp.getString(STEP_HISTORY_KEY, "[]") ?: "[]"
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                StepRecord(
                    time = o.optLong("time"),
                    steps = o.optInt("steps"),
                    source = o.optString("source", "manual"),
                    ok = o.optBoolean("ok", true),
                    msg = o.optString("msg")
                )
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    /** 追加一条，保留最近 STEP_HISTORY_MAX 条（数组头是最新） */
    fun appendStepRecord(r: StepRecord) {
        val list = loadStepHistory().toMutableList()
        list.add(0, r)
        saveStepHistory(list.take(STEP_HISTORY_MAX))
    }

    fun saveStepHistory(list: List<StepRecord>) {
        val arr = JSONArray()
        list.forEach { r ->
            arr.put(JSONObject().apply {
                put("time", r.time)
                put("steps", r.steps)
                put("source", r.source)
                put("ok", r.ok)
                put("msg", r.msg)
            })
        }
        sp.edit().putString(STEP_HISTORY_KEY, arr.toString()).apply()
    }

    fun clearStepHistory() {
        sp.edit().remove(STEP_HISTORY_KEY).apply()
    }

    fun loadCourseNotes(): Map<String, CourseNote> {
        val raw = sp.getString("courseNotes", "{}") ?: "{}"
        return try {
            val obj = JSONObject(raw)
            val map = mutableMapOf<String, CourseNote>()
            obj.keys().forEach { k ->
                val no = obj.optJSONObject(k) ?: return@forEach
                val tArr = no.optJSONArray("todos") ?: JSONArray()
                val todos = (0 until tArr.length()).mapNotNull { i ->
                    val to = tArr.optJSONObject(i) ?: return@mapNotNull null
                    TodoNote(
                        id = to.optString("id"),
                        text = to.optString("text"),
                        done = to.optBoolean("done", false),
                        ts = to.optLong("ts", System.currentTimeMillis())
                    )
                }
                map[k] = CourseNote(remind = no.optString("remind", ""), todos = todos)
            }
            map
        } catch (_: Throwable) {
            emptyMap()
        }
    }

    fun saveCourseNotes(map: Map<String, CourseNote>) {
        val obj = JSONObject()
        map.forEach { (k, v) ->
            if (v.remind.isNotBlank() || v.todos.isNotEmpty()) {
                obj.put(k, JSONObject().apply {
                    put("remind", v.remind)
                    put("todos", JSONArray().apply {
                        v.todos.forEach { t ->
                            put(JSONObject().apply {
                                put("id", t.id)
                                put("text", t.text)
                                put("done", t.done)
                                put("ts", t.ts)
                            })
                        }
                    })
                })
            }
        }
        sp.edit().putString("courseNotes", obj.toString()).apply()
    }

    fun exportBackupJson(): String {
        val root = JSONObject().apply {
            put("app", "daxiaozhu")
            put("version", "2.0beta3")
            put("exportedAt", System.currentTimeMillis())
            put("customCourses", JSONArray(sp.getString("customCourses", "[]") ?: "[]"))
            put("customEvents", JSONArray(sp.getString("customEvents", "[]") ?: "[]"))
            put("courseNotes", JSONObject(sp.getString("courseNotes", "{}") ?: "{}"))
        }
        return root.toString(2)
    }

    fun importBackupJson(raw: String): Result<Int> {
        return try {
            val obj = JSONObject(raw.trim())
            var added = 0
            obj.optJSONArray("customCourses")?.let { arr ->
                val cur = loadCustomCourses().toMutableList()
                val ids = cur.map { it.id }.toMutableSet()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val name = o.optString("name")
                    if (name.isBlank()) continue
                    val id = o.optString("id").ifBlank { "cc_${System.currentTimeMillis()}_$i" }
                    if (ids.add(id)) {
                        val pArr = o.optJSONArray("periods") ?: JSONArray().put(0)
                        val wArr = o.optJSONArray("weeks") ?: JSONArray().put(1)
                        cur.add(
                            CustomCourse(
                                id = id,
                                name = name,
                                room = o.optString("room"),
                                teacher = o.optString("teacher"),
                                emoji = o.optString("emoji"),
                                colorHex = o.optString("color", "#f8d1c5"),
                                day = o.optInt("day", 0),
                                periods = (0 until pArr.length()).map { pArr.optInt(it) },
                                weeks = (0 until wArr.length()).map { wArr.optInt(it) }
                            )
                        )
                        added++
                    }
                }
                saveCustomCourses(cur)
            }
            obj.optJSONArray("customEvents")?.let { arr ->
                val cur = loadCustomEvents().toMutableList()
                val ids = cur.map { it.id }.toMutableSet()
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val name = o.optString("name")
                    if (name.isBlank()) continue
                    val id = o.optString("id").ifBlank { "ce_${System.currentTimeMillis()}_$i" }
                    if (ids.add(id)) {
                        val pArr = o.optJSONArray("periods") ?: JSONArray().put(0)
                        cur.add(
                            CustomEvent(
                                id = id,
                                name = name,
                                note = o.optString("note"),
                                emoji = o.optString("emoji"),
                                colorHex = o.optString("color", "#ace2e9"),
                                day = o.optInt("day", 0),
                                periods = (0 until pArr.length()).map { pArr.optInt(it) },
                                week = o.optInt("week", 1)
                            )
                        )
                        added++
                    }
                }
                saveCustomEvents(cur)
            }
            obj.optJSONObject("courseNotes")?.let { nObj ->
                val cur = loadCourseNotes().toMutableMap()
                nObj.keys().forEach { k ->
                    val inc = nObj.optJSONObject(k) ?: return@forEach
                    val ex = cur[k] ?: CourseNote()
                    val remind = if (ex.remind.isBlank()) inc.optString("remind").trim() else ex.remind
                    if (ex.remind.isBlank() && remind.isNotBlank()) added++
                    val todos = ex.todos.toMutableList()
                    val texts = todos.map { it.text }.toMutableSet()
                    inc.optJSONArray("todos")?.let { tArr ->
                        for (i in 0 until tArr.length()) {
                            val to = tArr.optJSONObject(i) ?: continue
                            val txt = to.optString("text")
                            if (txt.isNotBlank() && texts.add(txt)) {
                                todos.add(
                                    TodoNote(
                                        id = to.optString("id").ifBlank { "td_${System.currentTimeMillis()}_$i" },
                                        text = txt,
                                        done = to.optBoolean("done", false),
                                        ts = to.optLong("ts", System.currentTimeMillis())
                                    )
                                )
                                added++
                            }
                        }
                    }
                    cur[k] = CourseNote(remind = remind, todos = todos)
                }
                saveCourseNotes(cur)
            }
            Result.success(added)
        } catch (e: Throwable) {
            Result.failure(e)
        }
    }

    fun assignAutoColors(courses: List<CourseItem>, current: AppSettings): AppSettings {
        val map = current.autoColors.toMutableMap()
        val used = (current.courseColors.values + map.values).toMutableSet()
        var changed = false
        courses.forEach { c ->
            val key = c.name.trim()
            if (key.isNotEmpty() && !map.containsKey(key)) {
                val pool = MACARON_HEX.filter { it !in used }.ifEmpty { MACARON_HEX }
                val idx = (key.hashCode().toLong() and 0x7fffffffL) % pool.size
                val pick = pool[idx.toInt()]
                map[key] = pick
                used.add(pick)
                changed = true
            }
        }
        return if (changed) current.copy(autoColors = map).also { saveSettings(it) } else current
    }

    private fun defaultDemoCourses(): List<CourseItem> {
        val w1to18 = (1..18).toList()
        return listOf(
            CourseItem("DEMO101", "高等数学（示例）", "李老师", "教学楼 A101", w1to18,
                listOf(CourseSlot(0, 0), CourseSlot(0, 1), CourseSlot(2, 4), CourseSlot(2, 5))),
            CourseItem("DEMO102", "大学英语（示例）", "王老师", "教学楼 B203", w1to18,
                listOf(CourseSlot(1, 2), CourseSlot(1, 3), CourseSlot(3, 0), CourseSlot(3, 1))),
            CourseItem("DEMO103", "程序设计基础（示例）", "陈老师", "实验楼 C305", w1to18,
                listOf(CourseSlot(2, 0), CourseSlot(2, 1))),
            CourseItem("DEMO104", "线性代数（示例）", "张老师", "教学楼 A204", w1to18,
                listOf(CourseSlot(4, 2), CourseSlot(4, 3))),
        )
    }

    private fun defaultDemoGrades(): List<GradeItem> = listOf(
        GradeItem("2025-2026 学年 第二学期（示例）", "高等数学（示例）", "DEMO101", "90", "4.0", "4.0", "初修"),
        GradeItem("2025-2026 学年 第二学期（示例）", "大学英语（示例）", "DEMO102", "86", "3.6", "3.0", "初修"),
        GradeItem("2025-2026 学年 第一学期（示例）", "程序设计基础（示例）", "DEMO103", "92", "4.2", "4.0", "初修"),
        GradeItem("2025-2026 学年 第一学期（示例）", "线性代数（示例）", "DEMO104", "88", "3.8", "3.0", "初修"),
    )
}
