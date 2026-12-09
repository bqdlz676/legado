package io.legado.app.core.host.readstats.snapshot

import io.legado.app.core.host.readstats.session.ReadingSegment

/**
 * 阅读记录聚合器（纯 JVM，可单测）。
 * 聚合口径：非法段最先拦截；空列表归空记录；净时长全零归零时长；否则折算分钟、去重章节、按分钟算速度。
 * 为什么固定短路顺序：负值无可比性必须最先挡；零时长没有速度分母，不能与正常快照共用除法。
 */
class SnapshotHost {

    /**
     * 对一串阅读段生成统计快照。
     * 适用条件：段列表任意取值；nowMs 仅入参透传，不取系统时钟；结果恒非空、不抛异常。
     */
    fun snapshot(segments: List<ReadingSegment>, nowMs: Long): SnapshotResult {
        val invalid = segments.firstOrNull { it.netMs < 0 || it.charsRead < 0 }
        if (invalid != null) {
            // 负时长/负字数：聚合基准被破坏，按非法记录兜底，不产生快照数值。
            return SnapshotResult.InvalidSnapshot(
                "存在非法段（净时长 ${invalid.netMs}ms / 字数 ${invalid.charsRead}），快照无法聚合"
            )
        }
        if (segments.isEmpty()) {
            // 空记录：没有可聚合内容，给出可继续的空态出口。
            return SnapshotResult.EmptySnapshot(segmentCount = 0, reason = "暂无阅读记录，开始阅读后生成统计快照")
        }

        val totalNetMs = segments.sumOf { it.netMs }
        val totalChars = segments.sumOf { it.charsRead }
        val chapterCount = segments.map { it.chapterIndex }.distinct().size

        if (totalNetMs == 0L) {
            // 零时长：速度缺分母，只报字数与章节，避免除零与速度失真。
            return SnapshotResult.ZeroDurationSnapshot(
                segmentCount = segments.size,
                totalChars = totalChars,
                reason = "记录净时长为 0，暂无法计算阅读速度"
            )
        }

        val totalMinutes = totalNetMs / MS_PER_MINUTE
        val charsPerMin = totalChars / totalMinutes
        return SnapshotResult.ReadySnapshot(
            totalMinutes = totalMinutes,
            chapterCount = chapterCount,
            totalChars = totalChars,
            charsPerMin = charsPerMin,
            segmentCount = segments.size,
            reason = "聚合 ${segments.size} 段阅读记录，覆盖 $chapterCount 章"
        )
    }

    /** 提取快照分钟数：非正常快照返回 0.0；批次汇总统一出口。 */
    fun minutesOf(result: SnapshotResult): Double =
        (result as? SnapshotResult.ReadySnapshot)?.totalMinutes ?: 0.0

    /** 提取快照速度：非正常快照返回 0.0。 */
    fun speedOf(result: SnapshotResult): Double =
        (result as? SnapshotResult.ReadySnapshot)?.charsPerMin ?: 0.0

    /** 是否为需回看的边界态：除 ReadySnapshot 外均算边界。 */
    fun isBoundary(result: SnapshotResult): Boolean = result !is SnapshotResult.ReadySnapshot
}
