package io.legado.app.core.host.shelfbillet

/**
 * 线脚条纯数据模型（为什么这样做：把条数与条间距折算成线脚节奏度与是否断续的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 线脚条规格（不可变，外部只读）。
 *
 * @property billetCount 条数，钳到 [4, 40]（判据①）。
 * @property spacingMm 条间距（毫米），钳到 [5, 60]（判据②）。
 */
data class BilletSpec(
    val billetCount: Int,
    val spacingMm: Float,
)

/**
 * 线脚条状态快照（不可变，外部只读）。
 *
 * @property spec 当前线脚条规格；未设条数时条数恒 4、间距恒 5（判据⑥ Empty 口径）。
 * @property rhythm 线脚节奏归一值，钳到 [0, 1]（判据③）。
 * @property broken 条间距严格小于 8 毫米时判断续（判据④）。
 */
data class BilletState(
    val spec: BilletSpec,
    val rhythm: Float,
    val broken: Boolean,
)

/** 事件封闭集合：线脚条发动作，节奏规则收口在 [ShelfbilletHost]。 */
sealed interface ShelfbilletEvent {

    /** 设条数；越界钳到 [4, 40]，连续同条同距幂等（判据①⑤）。 */
    data class SetCount(val n: Int) : ShelfbilletEvent

    /** 设条间距；越界钳到 [5, 60]，连续同距同条幂等（判据②⑤）。 */
    data class SetSpacing(val v: Float) : ShelfbilletEvent

    /** 复位到未设条数态；累计统计不清零。 */
    data object Reset : ShelfbilletEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 断续 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfbilletMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 条数或间距越界被钳回。 */
    CLAMPED,

    /** 间距落断续闸门以下，线脚条判断续。 */
    BROKEN,

    /** 连续同条同距，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / broken）/ Empty（未设条数）/ Failed。 */
enum class ShelfbilletStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
