package io.legado.app.core.host.ruleweight

/**
 * 竖栏压印·线压分量输入模型：线宽、压深、栏距。
 *
 * lineWidth：压印分割线宽；pressDepth：压深档位 0..100；gutter：栏距，用于判断线是否压断栏距。
 * nowMs 由外层注入，本包不读取时钟；立体感只做整数近似，不使用浮点。
 */
data class RuleWeightModel(
    val lineWidth: Long,
    val pressDepth: Int,
    val gutter: Long,
    val nowMs: Long
)

/** 线压分量四态：就绪 / 降级 / 空态 / 失败，禁 null 兜底。 */
sealed class RuleWeightState {

    /** 输入合法，立体感与压断判定成立。 */
    data class Ready(val stats: RuleWeightStats) : RuleWeightState()

    /** 压深档位越界，按满档 100 截断后给出立体感。 */
    data class Degraded(val stats: RuleWeightStats, val reason: String) : RuleWeightState()

    /** 线宽为零，无线可压，分量基准无法成立。 */
    data class Empty(val reason: String) : RuleWeightState()

    /** 几何参数为负：线宽、压深或栏距越界。 */
    data class Failed(val reason: String) : RuleWeightState()
}
