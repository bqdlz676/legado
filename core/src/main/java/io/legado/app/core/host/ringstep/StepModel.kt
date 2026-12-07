package io.legado.app.core.host.ringstep

/**
 * 同心环压印 · 环阶间隙模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；
 * 本包独立声明间隙结果与状态枚举，不引用其他 host 包）。
 */

/** 一次环阶测算的输入：环距与线宽（整数口径，除法前先判零）。 */
data class StepInput(
    val spacing: Int,
    val lineWidth: Int,
)

/** 间隙快照（不可变，外部只读）；Empty / Failed 态下数值均为 0 哨兵，不做 null 兜底。 */
data class StepSnapshot(
    val spacing: Int,
    val lineWidth: Int,
    val gap: Int,
    val stuck: Boolean,
    val suggestedLineWidth: Int,
)

/** 事件封闭集合：视觉侧发动作，间隙规则收口在 [StepHost]。 */
sealed interface StepEvent {
    /** 按环距与线宽测算相邻环间隙；nowMs 由外部传入，不读系统时钟。 */
    data class Trace(val spacing: Int, val lineWidth: Int, val nowMs: Long) : StepEvent

    /** 参数缺失 / 无法测算，落 Failed。 */
    data class Invalid(val reason: String, val nowMs: Long) : StepEvent

    /** 复位：清空间隙结果。 */
    data object Reset : StepEvent
}

/** 本包内收口标记。[PLAIN] 间隙宽裕；[STUCK] 间隙不大于线宽已粘连；[EMPTY] 零环距 / 零线宽；[INVALID] 请求非法；[DEGRADED] 线宽越界降级。 */
enum class StepMark { PLAIN, STUCK, EMPTY, INVALID, DEGRADED }

/** 宿主四态：[Ready] 间隙可落版；[Degraded] 线宽超出环距；[Empty] 零环距 / 零线宽；[Failed] 参数非法。 */
enum class StepStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
