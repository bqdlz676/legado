package io.legado.app.core.host.ringspiral

/**
 * 同心环压印 · 环距展开模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；
 * 本包独立声明展开结果与状态枚举，不引用其他 host 包）。
 */

/** 一次环距展开的输入：环数与外径（整数口径，除法前先判零）。 */
data class SpiralInput(
    val rings: Int,
    val outerDiameter: Int,
)

/** 展开快照（不可变，外部只读）；Empty / Failed 态下数值均为 0 哨兵，不做 null 兜底。 */
data class SpiralSnapshot(
    val rings: Int,
    val outerDiameter: Int,
    val spacing: Int,
    val innerDiameter: Int,
    val needReduce: Boolean,
)

/** 事件封闭集合：视觉侧发动作，环距规则收口在 [SpiralHost]。 */
sealed interface SpiralEvent {
    /** 按环数与外径展开环距；nowMs 由外部传入，不读系统时钟。 */
    data class Measure(val rings: Int, val outerDiameter: Int, val nowMs: Long) : SpiralEvent

    /** 参数缺失 / 无法展开，落 Failed。 */
    data class Invalid(val reason: String, val nowMs: Long) : SpiralEvent

    /** 复位：清空展开结果。 */
    data object Reset : SpiralEvent
}

/** 本包内收口标记。[PLAIN] 展开齐备；[REDUCE] 环距偏窄需减环；[EMPTY] 零环 / 零外径；[INVALID] 请求非法；[DEGRADED] 数据经降级处置。 */
enum class SpiralMark { PLAIN, REDUCE, EMPTY, INVALID, DEGRADED }

/** 宿主四态：[Ready] 环距达标；[Degraded] 环距偏窄或内径钳制；[Empty] 零环 / 零外径；[Failed] 参数非法。 */
enum class SpiralStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
