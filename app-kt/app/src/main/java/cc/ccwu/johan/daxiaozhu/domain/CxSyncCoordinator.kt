package cc.ccwu.johan.daxiaozhu.domain

import cc.ccwu.johan.daxiaozhu.data.CxCourse
import cc.ccwu.johan.daxiaozhu.data.CxException
import cc.ccwu.johan.daxiaozhu.data.CxProgress
import cc.ccwu.johan.daxiaozhu.data.CxScanData
import cc.ccwu.johan.daxiaozhu.net.ChaoxingClient

/**
 * 学习通同步领域服务（2.2.30 分层解耦）。
 *
 * 职责边界：
 *  - 这里只放「怎么同步、登录过期怎么重登、旧数据怎么合并」这类业务规则；
 *  - 不持有 Compose 状态、不依赖 ui / MainState；
 *  - 网络与解析仍由 net.ChaoxingClient 负责，模型来自 data。
 * MainState 只负责把结果写入界面状态与本地缓存。
 */
object CxSyncCoordinator {

    /** 扫描全部课程；登录过期（auth）且有保存的密码时自动重登一次再扫。 */
    suspend fun scanWithRelogin(
        phone: String,
        pass: String,
        onProgress: (Int, Int, String) -> Unit
    ): CxScanData {
        return try {
            ChaoxingClient.scanAll(onProgress)
        } catch (e: CxException) {
            if (e.kind == "auth" && pass.isNotBlank()) {
                ChaoxingClient.login(phone, pass)
                ChaoxingClient.scanAll(onProgress)
            } else {
                throw e
            }
        }
    }

    data class ProgressFetchResult(
        val progresses: List<CxProgress>,
        val failed: List<String>
    )

    /**
     * 只读刷新章节进度；单门课失败记入 failed，不抛异常；
     * 登录过期（auth）时自动重登一次后再取该门课。
     */
    suspend fun refreshProgress(
        courses: List<CxCourse>,
        phone: String,
        pass: String,
        onCourse: suspend (index: Int, total: Int, title: String) -> Unit
    ): ProgressFetchResult {
        val list = mutableListOf<CxProgress>()
        val failed = mutableListOf<String>()
        for ((i, crs) in courses.withIndex()) {
            onCourse(i, courses.size, crs.title)
            try {
                list.add(ChaoxingClient.fetchCourseProgress(crs))
            } catch (e: CxException) {
                if (e.kind == "auth" && pass.isNotBlank()) {
                    ChaoxingClient.login(phone, pass)
                    list.add(ChaoxingClient.fetchCourseProgress(crs))
                } else {
                    failed.add(crs.title)
                }
            } catch (_: Throwable) {
                failed.add(crs.title)
            }
        }
        return ProgressFetchResult(list, failed)
    }

    /**
     * 全量扫描结果与旧缓存合并：全量扫描不抓章节进度，
     * 必须按 courseId 保留仍存在的旧进度，避免刷新作业时把进度清零。
     */
    fun mergeScanProgress(previous: CxScanData?, scan: CxScanData): CxScanData {
        val keep = previous?.progresses.orEmpty().filter { p ->
            scan.courses.any { it.courseId == p.courseId }
        }
        return if (keep.isEmpty()) scan else scan.copy(progresses = keep)
    }

    /**
     * 进度刷新结果与缓存合并：本次读到的按 courseId 覆盖旧值，
     * 本次没读到的保留旧值（修复旧版整表覆盖导致的「越刷越少」）。
     */
    fun mergeProgress(
        current: CxScanData?,
        fresh: List<CxProgress>,
        failed: List<String>
    ): CxScanData? {
        if (current == null) return null
        val byId = current.progresses.associateBy { it.courseId }.toMutableMap()
        fresh.forEach { byId[it.courseId] = it }
        return current.copy(
            progresses = byId.values.toList(),
            failed = (current.failed + failed).distinct()
        )
    }
}
