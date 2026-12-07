package io.legado.app.core.host.readingporticus

/**
 * 柱廊（porticus）纯数据模型。
 * 为什么这样做：把跨度与柱距收口成不可变快照，廊读遮蔽度与漏雨判定由
 * Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import。
 */

/**
 * 柱廊规格（不可变，外部只读）。
 *
 * @property spanMm 跨度（mm），钳到 [1500, 9000]，越界计 clamped（判据①）。
 * @property bayMm 柱距（mm），钳到 [600, 4000]，越界计 clamped（判据②）。
 */
data class PorticusSpec(
    val spanMm: Int,
    val bayMm: Int,
)

/**
 * 柱廊状态快照（不可变，外部只读）。
 *
 * @property spec 当前跨度与柱距；未设跨度时为 Empty（判据⑥）。
 * @property shelter 遮蔽度 = min(1, 间数×0.18)，钳到 [0,1]（判据③）。
 * @property leaking 是否漏雨；间数 < 3 时为 true（判据④）。
 */
data class PorticusState(
    val spec: PorticusSpec,
    val shelter: Float,
    val leaking: Boolean,
)

/** 事件封闭集合：设跨度 / 设柱距 / 复位；钳制、漏雨与幂等规则收口在 [ReadingporticusHost]。 */
sealed interface ReadingporticusEvent {

    /** 设跨度（mm）；越界钳到 [1500, 9000]，计 clamped（判据①）。 */
    data class SetSpan(val mm: Int) : ReadingporticusEvent

    /** 设柱距（mm）；越界钳到 [600, 4000]，计 clamped（判据②）。 */
    data class SetBay(val mm: Int) : ReadingporticusEvent

    /** 复位到未设跨度态；累计统计不清零。 */
    data object Reset : ReadingporticusEvent
}

/** 本包内收口标记：常规接受 / 跨度或柱距钳制 / 漏雨触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class ReadingporticusMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 跨度或柱距越界被钳回。 */
    CLAMPED,

    /** 触发漏雨判定（间数 < 3）。 */
    LEAKING,

    /** 连续相同 (spanMm, bayMm)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入非法，状态机进 Failed。 */
    FAILED_INPUT,
}

/** 宿主四态：Ready / Degraded（有 clamped / leaking）/ Empty（未设跨度）/ Failed。 */
enum class ReadingporticusStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
