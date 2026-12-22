package cc.ccwu.johan.daxiaozhu.data

/**
 * 学习通数据模型（2.2.30 分层解耦：从 net/ChaoxingClient 移入 data 层）。
 *
 * 依赖方向：ui → MainState → domain → net / data。
 * 模型归 data 层后，LocalStore、domain、ui 都只依赖 data，不再反向依赖 net。
 */

class CxException(message: String, val kind: String = "net") : Exception(message)

data class CxCourse(
    val courseId: String,
    val classId: String,
    val cpi: String,
    val title: String,
    val url: String,
    val createTimeSec: Long,
    // 学校 id（课程数据 belongSchoolId），活动列表接口的 fid 要用它。
    // 🔴 不是课程页那个 id="fid"（那是别的含义）。带默认值兼容历史备份。
    val schoolId: String = ""
)

data class CxWorkItem(
    val title: String,
    val courseTitle: String,
    val status: String,
    val bucket: String, // urgent(<1天) | soon(<3天) | remind(<7天) | open | done
    val leftText: String,
    val url: String,
    /** 距离截止的小时数，用于排序与「X天X小时」显示；解析不出为 null。 */
    val leftHours: Double? = null,
    /** 把 leftText 规整成「3天5小时 / 5小时20分」，避免出现 2138 小时这种。 */
    val leftPretty: String = leftText
) {
    companion object {
        /** 从「剩余158小时9分钟」「剩余12天3小时」这类文本里解析出总小时数。 */
        fun parseLeftHours(text: String): Double? {
            if (text.isBlank()) return null
            val d = Regex("(\\d+)\\s*天").find(text)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val h = Regex("(\\d+)\\s*(?:小时|时)").find(text)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            val m = Regex("(\\d+)\\s*分").find(text)?.groupValues?.get(1)?.toIntOrNull() ?: 0
            if (d == 0 && h == 0 && m == 0) return null
            return d * 24.0 + h + m / 60.0
        }

        /** 小时数 → 人话。≥1天显示「X天X小时」，否则「X小时X分」。 */
        fun prettyLeft(hours: Double): String {
            val totalMin = Math.round(hours * 60).toInt()
            if (totalMin <= 0) return "已截止"
            if (totalMin < 60) return "$totalMin 分钟"
            if (totalMin < 24 * 60) {
                val h = totalMin / 60
                val m = totalMin % 60
                return if (m > 0) "$h 小时 $m 分" else "$h 小时"
            }
            val d = totalMin / (24 * 60)
            val h = (totalMin % (24 * 60)) / 60
            return if (h > 0) "$d 天 $h 小时" else "$d 天"
        }

        /**
         * 紧急度唯一入口：解析文本 + 判完成/截止 + 分档。
         * 抓取和读缓存都走这里，避免「抓的时候修好了，缓存里还是老档位」。
         *
         * <1天 紧急 / <3天 较急 / <7天 提醒 / 其余 不标 / 已完成或已结束 done
         */
        fun bucketOf(status: String, leftText: String): String {
            val doneStates = listOf("已完成", "已提交", "已交", "待批阅", "已批阅", "已互评")
            val endedStates = listOf("已过期", "已截止", "已结束", "已取消")
            if (doneStates.any { status.contains(it) } || endedStates.any { status.contains(it) }) return "done"
            val h = parseLeftHours(leftText) ?: return "open"
            return when {
                h < 24 -> "urgent"
                h < 72 -> "soon"
                h < 168 -> "remind"
                else -> "open"
            }
        }
    }
}

data class CxSignItem(
    val title: String,
    val courseTitle: String,
    val active: Boolean,
    val url: String
)

/** 章节页「已完成任务点: N/M」进度（2.2.12 新增，只读） */
data class CxProgress(
    val courseId: String,
    val courseTitle: String,
    val done: Int,          // 已完成；total<0 时这个值无意义
    val total: Int,         // -1 = 页面没有表头；0 = 表头读到 0/0；>0 = 正常
    val pending: Int,       // 剩余任务点；旧版页面没有表头时唯一可靠信息，-1 = 没读到
    val url: String         // 章节页直达链接（点课程行可跳过去核对）
) {
    val hasRatio: Boolean get() = total >= 0
    val percent: Float get() = if (hasRatio && total > 0) (done.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
    val label: String get() = when {
        total >= 0 -> "$done/$total"
        pending > 0 -> "剩 $pending 个"
        else -> "—"
    }
}

data class CxScanData(
    val courses: List<CxCourse>,
    val works: List<CxWorkItem>,
    val signs: List<CxSignItem>,
    val updatedAt: Long,
    // 🔴 读失败≠没有。旧版 chaoxing.py 会如实记下失败的课程，
    //    绝不把「没读到」悄悄变成「0 条待办」。
    val failed: List<String> = emptyList(),
    // 章节任务点进度（2.2.12 新增；老缓存读不到就空列表，不报错）
    val progresses: List<CxProgress> = emptyList()
)
