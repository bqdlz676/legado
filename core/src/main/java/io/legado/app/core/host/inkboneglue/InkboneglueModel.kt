package io.legado.app.core.host.inkboneglue

/**
 * 骨胶（bone glue）纯数据模型（为什么这样做：把胶份、水比与折算出的黏结力 /
 * 是否凝滞收口成不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 骨胶规格（不可变，外部只读）。
 *
 * @property glueParts 胶份，钳到 [0, 20]，越界计 clamped（判据①）。
 * @property waterRatio 水比，钳到 [0, 1]，越界计 clamped（判据②）。
 */
data class BoneglueSpec(
    val glueParts: Int,
    val waterRatio: Float,
)

/**
 * 骨胶状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property tack 黏结力 = 胶份/20×0.7 + (1 − 水比)×0.3，取 min(1) 后钳到 [0,1]（判据③）。
 * @property gelled 是否凝滞；水比 > 0.8 时 gelled=true，计 gelled（判据④）。
 */
data class BoneglueState(
    val spec: BoneglueSpec,
    val tack: Float,
    val gelled: Boolean,
)

/** 事件封闭集合：骨胶侧发动作，钳制、凝滞与幂等校验规则收口在 [InkboneglueHost]。 */
sealed interface InkboneglueEvent {

    /** 设胶份；钳到 [0, 20]，越界计 clamped（判据①）。 */
    data class SetGlue(val n: Int) : InkboneglueEvent

    /** 设水比；钳到 [0, 1]，越界计 clamped（判据②）；非有限浮点落 Failed。 */
    data class SetWater(val v: Float) : InkboneglueEvent

    /** 复位到未设胶份态；累计统计不清零。 */
    data object Reset : InkboneglueEvent
}

/** 本包内收口标记：常规接受 / 双向钳制 / 凝滞 / 同值幂等 / 被拒 / 非法输入。 */
enum class InkboneglueMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 胶份或水比越界被钳回区间。 */
    CLAMPED,

    /** 水比 > 0.8，骨胶凝滞。 */
    GELLED,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设胶份 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / gelled）/ Empty（未设胶份）/ Failed。 */
enum class InkboneglueStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
