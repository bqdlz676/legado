package io.legado.app.core.host.readstats.snapshot

/**
 * 阅读统计快照契约（snapshot）：对一段阅读记录聚合分钟数、章节数与阅读速度，并收口空记录、零时长、非法记录三类边界。
 * 为什么单包定契约：聚合口径（分钟换算、章节去重、速度分母）在一处约束，壳层只按快照结果取卡片数据。
 * 纯度约束：时刻与进度全部来自段入参，本包不读系统钟、不碰 IO、不引协程/日志/随机；同一串段反复聚合结论恒定。
 */

/** 毫秒折算分钟的常量：速度与分钟数统一按此换算，Host 不复制字面量。 */
const val MS_PER_MINUTE = 60_000.0

/**
 * 快照结果封闭集合：正常 [ReadySnapshot]；边界 [EmptySnapshot] / [ZeroDurationSnapshot] / [InvalidSnapshot]，各带 reason。
 * 为什么用 sealed：结论只有这几种合法取值，收口在编译期，上层不可能拼出第四个结论类型。
 */
sealed interface SnapshotResult {
    /** 结果说明：边界态必须写明成因，供提示与留痕。 */
    val reason: String

    /** 正常快照：记录非空、有净时长，可给出分钟、章节与速度。 */
    data class ReadySnapshot(
        /** 累计阅读分钟数（净时长折算，可能为小数）。 */
        val totalMinutes: Double,
        /** 覆盖的不同章节数，按章号去重。 */
        val chapterCount: Int,
        /** 累计前进字数。 */
        val totalChars: Int,
        /** 阅读速度：每分钟字数；无时长记 0。 */
        val charsPerMin: Double,
        /** 参与聚合的段数。 */
        val segmentCount: Int,
        override val reason: String,
    ) : SnapshotResult

    /** 空记录：段列表为空，没有任何阅读内容可聚合。 */
    data class EmptySnapshot(
        /** 段数，恒为 0。 */
        val segmentCount: Int,
        override val reason: String,
    ) : SnapshotResult

    /** 零时长：有记录但净时长全为 0，速度无分母，只报字数与章节。 */
    data class ZeroDurationSnapshot(
        /** 参与聚合的段数。 */
        val segmentCount: Int,
        /** 累计前进字数。 */
        val totalChars: Int,
        override val reason: String,
    ) : SnapshotResult

    /** 非法记录：存在负时长或负字数等无法聚合的段。 */
    data class InvalidSnapshot(
        override val reason: String,
    ) : SnapshotResult
}
