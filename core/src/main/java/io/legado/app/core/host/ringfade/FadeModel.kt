package io.legado.app.core.host.ringfade

/**
 * 同心环压印 · 压深递减模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；
 * 本包独立声明压深结果与状态枚举，不引用其他 host 包）。
 */

/** 一次压深排布的输入：首环压深与环数（整数口径，除法前先判零）。 */
data class FadeInput(
    val startDepth: Int,
    val ringCount: Int,
)

/** 压深快照（不可变，外部只读）；Empty / Failed 态下深度表为空表、数值为 0 哨兵，不做 null 兜底。 */
data class FadeSnapshot(
    val startDepth: Int,
    val ringCount: Int,
    val depths: List<Int>,
    val lastDepth: Int,
    val lastInsufficient: Boolean,
    val validRingCount: Int,
)

/** 事件封闭集合：视觉侧发动作，压深规则收口在 [FadeHost]。 */
sealed interface FadeEvent {
    /** 按首环压深与环数线性递减排布；nowMs 由外部传入，不读系统时钟。 */
    data class Cast(val startDepth: Int, val ringCount: Int, val nowMs: Long) : FadeEvent

    /** 参数缺失 / 无法排布，落 Failed。 */
    data class Invalid(val reason: String, val nowMs: Long) : FadeEvent

    /** 复位：清空压深结果。 */
    data object Reset : FadeEvent
}

/** 本包内收口标记。[PLAIN] 末环压深达标；[THIN] 末环压深不足 2；[EMPTY] 零环 / 零压深；[INVALID] 请求非法；[DEGRADED] 有效环数不足降级。 */
enum class FadeMark { PLAIN, THIN, EMPTY, INVALID, DEGRADED }

/** 宿主四态：[Ready] 各环压深达标；[Degraded] 末环偏薄或有效环不足；[Empty] 零环 / 零压深；[Failed] 参数非法。 */
enum class FadeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
