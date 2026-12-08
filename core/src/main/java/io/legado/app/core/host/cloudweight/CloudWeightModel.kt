package io.legado.app.core.host.cloudweight

/**
 * 云纹压印·压深测算输入模型：压深、纸厚。
 *
 * nowMs 由外层注入，本包不触碰时钟；压深与纸厚均为整数量级。
 */
data class CloudWeightModel(
    val depth: Int,
    val paperThickness: Int,
    val nowMs: Long
)

/** 压深测算四态：就绪 / 降级 / 空态 / 失败，禁 null 兜底。 */
sealed class CloudWeightState {

    /** 压深未逾纸厚三分之二，纸面不被压透，给出凸起高与建议压深。 */
    data class Ready(val stats: CloudWeightStats) : CloudWeightState()

    /** 压深逾纸厚三分之二，纸面有压透之虞，仍按现参数给数并提示减浅压深。 */
    data class Degraded(val stats: CloudWeightStats, val reason: String) : CloudWeightState()

    /** 纸厚为零，压深参照系无法成立。 */
    data class Empty(val reason: String) : CloudWeightState()

    /** 压深为负、纸厚为负等非法输入。 */
    data class Failed(val reason: String) : CloudWeightState()
}
