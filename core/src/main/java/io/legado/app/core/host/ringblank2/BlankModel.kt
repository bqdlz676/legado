package io.legado.app.core.host.ringblank2

/**
 * 同心环压印 · 空态文案模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；
 * 本包独立声明空态结果与状态枚举，不引用其他 host 包）。
 */

/** 一次空态排查的输入：环数、外径、线宽（整数口径）。 */
data class BlankInput(
    val rings: Int,
    val outerDiameter: Int,
    val lineWidth: Int,
)

/** 空态快照（不可变，外部只读）；文案键与建议均为字符串哨兵，不做 null 兜底。 */
data class BlankSnapshot(
    val rings: Int,
    val outerDiameter: Int,
    val lineWidth: Int,
    val textKey: String,
    val suggestion: String,
    val cause: BlankCause,
)

/** 空态成因收口。[NONE] 参数齐备；[RINGS_ZERO] 环数为 0；[DIAMETER_ILLEGAL] 外径非法；[LINE_ZERO] 线宽为 0；[INVALID] 越界非法。 */
enum class BlankCause { NONE, RINGS_ZERO, DIAMETER_ILLEGAL, LINE_ZERO, INVALID }

/** 事件封闭集合：视觉侧发动作，空态规则收口在 [BlankHost]。 */
sealed interface BlankEvent {
    /** 排查环数 / 外径 / 线宽三空态；nowMs 由外部传入，不读系统时钟。 */
    data class Survey(val rings: Int, val outerDiameter: Int, val lineWidth: Int, val nowMs: Long) : BlankEvent

    /** 参数缺失 / 无法排查，落 Failed。 */
    data class Invalid(val reason: String, val nowMs: Long) : BlankEvent

    /** 复位：清空空态结果。 */
    data object Reset : BlankEvent
}

/** 本包内收口标记。[PLAIN] 参数齐备；[RINGS_ZERO] 环数空态；[DIAMETER_ILLEGAL] 外径空态；[LINE_ZERO] 线宽空态；[INVALID] 请求非法。 */
enum class BlankMark { PLAIN, RINGS_ZERO, DIAMETER_ILLEGAL, LINE_ZERO, INVALID }

/** 宿主四态：[Ready] 参数齐备可落版；[Degraded] 预留降级位；[Empty] 命中三空态之一；[Failed] 参数非法。 */
enum class BlankStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
