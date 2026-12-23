package io.legado.app.core.host.readseal

/**
 * 读印状态契约（东方美学：读完一章盖一枚小印，连印成带，按章数与批注数排印位，
 * 纯 JVM 内核，不持有 UI / 平台类型）。
 *
 * 本包与其他 host 子目录互不 import：印位、状态快照、事件封闭集合、处置标记、
 * 阶段枚举与四态枚举各自在此声明。
 */

/**
 * 单枚印位（不可变，外部只读）。
 *
 * @property index 印位序号，从 0 递增（判据②）。
 * @property annotated 对应章节是否带批注（判据③）。
 */
data class SealDot(
    val index: Int,
    val annotated: Boolean,
)

/**
 * 读印状态快照（不可变，外部只读）。
 *
 * @property dots 印位序列；超过 40 枚只保留最后 40 枚（判据⑤）。
 * @property sealGap 印位间距 dp，钳到 [4, 24]（判据④）。
 */
data class ReadsealState(
    val dots: List<SealDot>,
    val sealGap: Float,
)

/** 事件封闭集合：章节数据就绪、调印距、复位；迁移规则收口在 [ReadsealHost]。 */
sealed interface ReadsealEvent {
    /** 章节数据就绪；chapters 为章数，annotatedCount 为带批注章数（判据①②③）。 */
    data class DataReady(val chapters: Int, val annotatedCount: Int) : ReadsealEvent

    /** 调整印位间距 dp（判据④）。 */
    data class SetGap(val v: Float) : ReadsealEvent

    /** 复位到无章态。 */
    data object Reset : ReadsealEvent
}

/** 处置标记：常规接受 / 印距越界钳制 / 批注印标 / 超量裁剪 / 拒入。 */
enum class ReadsealMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 印距越界被钳回（判据④）。 */
    CLAMPED,

    /** 落下带批注的印标（判据③）。 */
    MARKED,

    /** 印位超 40 枚，只保留最后 40 枚（判据⑤）。 */
    TRIMMED,

    /** 章数 ≤0 不落印，或 Failed 态挡回（判据①）。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded(有 marked/clamped/trimmed) / Empty(无章) / Failed(携带 reason)。 */
enum class ReadsealStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
