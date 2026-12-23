package io.legado.app.core.host.shelfanthemia

/**
 * 花叶饰纯数据模型（为什么这样做：把花瓣数与卷须节距折算成纹样繁密度与是否缠结的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 花叶饰规格（不可变，外部只读）。
 *
 * @property petals 花瓣数，钳到 [3, 32]（判据①）。
 * @property tendrilPitchMm 卷须节距（毫米），钳到 [2, 60]（判据②）。
 */
data class AnthemiaSpec(
    val petals: Int,
    val tendrilPitchMm: Float,
)

/**
 * 花叶饰状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设花瓣时花瓣数恒 3、节距恒 2（判据⑥ Empty 口径）。
 * @property density 纹样繁密度归一值，按判据③折算并钳到 [0, 1]。
 * @property tangled 节距严格小于 8mm 时判为缠结（判据④）。
 */
data class AnthemiaState(
    val spec: AnthemiaSpec,
    val density: Float,
    val tangled: Boolean,
)

/** 事件封闭集合：花叶饰发动作，花瓣数 / 节距规则收口在 [ShelfanthemiaHost]。 */
sealed interface AnthemiaEvent {

    /** 设花瓣数；越界钳到 [3, 32]，连续同花瓣同节距幂等（判据①⑤）。 */
    data class SetPetals(val n: Int) : AnthemiaEvent

    /** 设卷须节距（毫米）；越界钳到 [2, 60]，连续同节距同花瓣幂等（判据②⑤）。 */
    data class SetPitch(val v: Float) : AnthemiaEvent

    /** 复位到未设花瓣态；累计统计不清零。 */
    data object Reset : AnthemiaEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 缠结 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class AnthemiaMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 花瓣数或节距越界被钳回区间。 */
    CLAMPED,

    /** 节距 < 8mm，判为缠结。 */
    TANGLED,

    /** 连续同花瓣同节距，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / tangled）/ Empty（未设花瓣）/ Failed。 */
enum class AnthemiaStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
