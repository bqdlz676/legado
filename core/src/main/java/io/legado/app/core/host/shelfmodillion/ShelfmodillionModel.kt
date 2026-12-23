package io.legado.app.core.host.shelfmodillion

/**
 * 书架托檐石纯数据模型（为什么这样做：把托石数与挑出量折算成檐下阴影层次与是否断裂的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 托檐石规格（不可变，外部只读）。
 *
 * @property bracketCount 托石数，钳到 [1, 12]（判据①）。
 * @property corbelOutMm 挑出量（mm），钳到 [20, 160]（判据②）。
 */
data class ModillionSpec(
    val bracketCount: Int,
    val corbelOutMm: Float,
)

/**
 * 托檐石状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设托石时数恒 0、挑出 0（判据⑥ Empty 口径）。
 * @property shadeDepth 檐下阴影层次归一值，钳到 [0, 1]（判据③）。
 * @property cracked 挑出量严格大于 130mm 时判为断裂（判据④）。
 */
data class ModillionState(
    val spec: ModillionSpec,
    val shadeDepth: Float,
    val cracked: Boolean,
)

/** 事件封闭集合：书架托檐石发动作，挑檐规则收口在 [ShelfmodillionHost]。 */
sealed interface ShelfmodillionEvent {

    /** 设托石数；越界钳到 [1, 12]，连续同托石同挑出幂等（判据①⑤）。 */
    data class SetBrackets(val n: Int) : ShelfmodillionEvent

    /** 设挑出量；越界钳到 [20, 160]，连续同挑出同托石幂等（判据②⑤）。 */
    data class SetOut(val o: Float) : ShelfmodillionEvent

    /** 复位到未设托石态；累计统计不清零。 */
    data object Reset : ShelfmodillionEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 断裂 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfmodillionMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 托石数或挑出量越界被钳回。 */
    CLAMPED,

    /** 挑出超限，托檐石判断裂。 */
    CRACKED,

    /** 连续同托石同挑出，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / cracked）/ Empty（未设托石）/ Failed。 */
enum class ShelfmodillionStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
