package io.legado.app.core.host.readingstair

/**
 * 阅读阶梯纯数据模型（为什么这样做：把踏步高与踏面深折算成攀登舒适度与是否陡危的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 阶梯规格（不可变，外部只读）。
 *
 * @property riserMm 踏步高（毫米），钳到 [120, 220]（判据①）。
 * @property treadMm 踏面深（毫米），钳到 [200, 400]（判据②）。
 */
data class StairSpec(
    val riserMm: Float,
    val treadMm: Float,
)

/**
 * 阶梯状态快照（不可变，外部只读）。
 *
 * @property spec 当前阶梯规格；未设踏步时踏步高恒 170、踏面深恒 300（判据⑥ Empty 口径）。
 * @property comfort 攀登舒适度，按判据③折算并钳到 [0, 1]。
 * @property steep 踏步高 > 200mm 判为陡危（判据④）。
 */
data class StairState(
    val spec: StairSpec,
    val comfort: Float,
    val steep: Boolean,
)

/** 事件封闭集合：阅读阶梯发动作，踏步高 / 踏面深规则收口在 [ReadingstairHost]。 */
sealed interface ReadingstairEvent {

    /** 设踏步高（毫米）；越界钳到 [120, 220]，连续同踏步高同踏面深幂等（判据①⑤）。 */
    data class SetRiser(val r: Float) : ReadingstairEvent

    /** 设踏面深（毫米）；越界钳到 [200, 400]，连续同踏面深同踏步高幂等（判据②⑤）。 */
    data class SetTread(val t: Float) : ReadingstairEvent

    /** 复位到未设踏步态；累计统计不清零。 */
    data object Reset : ReadingstairEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 陡危 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingstairMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 踏步高或踏面深越界被钳回区间。 */
    CLAMPED,

    /** 踏步高 > 200mm，判为陡危。 */
    STEEP,

    /** 连续同踏步高同踏面深，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / steep）/ Empty（未设踏步）/ Failed。 */
enum class ReadingstairStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
