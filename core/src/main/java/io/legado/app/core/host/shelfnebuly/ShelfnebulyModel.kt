package io.legado.app.core.host.shelfnebuly

/**
 * 波浪饰纯数据模型（为什么这样做：把波峰数与非对称系数折算成连绵起伏度与是否断续的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 波浪饰规格（不可变，外部只读）。
 *
 * @property crestCount 波峰数，钳到 [2, 40]（判据①）。
 * @property asymmetry 非对称系数，钳到 [0, 1]（判据②）。
 */
data class NebulySpec(
    val crestCount: Int,
    val asymmetry: Float,
)

/**
 * 波浪饰状态快照（不可变，外部只读）。
 *
 * @property spec 当前波浪饰规格；未设波峰时波峰恒 2、非对称恒 0（判据⑥ Empty 口径）。
 * @property undulation 连绵起伏归一值，钳到 [0, 1]（判据③）。
 * @property broken 非对称系数严格大于 0.8 时判断续（判据④）。
 */
data class NebulyState(
    val spec: NebulySpec,
    val undulation: Float,
    val broken: Boolean,
)

/** 事件封闭集合：波浪饰发动作，起伏规则收口在 [ShelfnebulyHost]。 */
sealed interface ShelfnebulyEvent {

    /** 设波峰数；越界钳到 [2, 40]，连续同峰同系数幂等（判据①⑤）。 */
    data class SetCrests(val n: Int) : ShelfnebulyEvent

    /** 设非对称系数；越界钳到 [0, 1]，连续同系数同峰幂等（判据②⑤）。 */
    data class SetAsymmetry(val v: Float) : ShelfnebulyEvent

    /** 复位到未设波峰态；累计统计不清零。 */
    data object Reset : ShelfnebulyEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 断续 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfnebulyMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 波峰数或非对称系数越界被钳回。 */
    CLAMPED,

    /** 非对称系数落断续闸门以内，饰纹判断续。 */
    BROKEN,

    /** 连续同波峰同系数，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / broken）/ Empty（未设波峰）/ Failed。 */
enum class ShelfnebulyStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
