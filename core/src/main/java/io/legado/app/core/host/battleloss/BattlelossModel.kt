package io.legado.app.core.host.battleloss

/**
 * 伤亡估算模型（纯 JVM 纯数据，不持有 UI / 平台类型；本包独立声明，不引用其他 host 包）。
 *
 * 口径：按兰彻斯特平方律，以双方初始兵力与战力系数估算剩余兵力并判定胜负；
 * 非法入参由宿主判 Failed，不做静默兜底。
 */

/** 胜负判定：甲胜 / 乙胜 / 势均力敌。 */
enum class Verdict {
    AWon,
    BWon,
    Draw,
}

/**
 * 一场交战的伤亡估算结果。
 *
 * @property aRemaining 甲方剩余兵力（估算值）。
 * @property bRemaining 乙方剩余兵力（估算值）。
 * @property verdict 胜负判定。
 */
data class LossOutcome(
    val aRemaining: Double,
    val bRemaining: Double,
    val verdict: Verdict,
)

/**
 * 伤亡估算事件回执集合。
 */
sealed interface LossEvent {

    /** 输入一次估算：甲方兵力 [aForce]、乙方兵力 [bForce]、甲方战力 [aPower]、乙方战力 [bPower]，时刻 [nowMs]。 */
    data class Probe(
        val aForce: Int,
        val bForce: Int,
        val aPower: Double,
        val bPower: Double,
        val nowMs: Long,
    ) : LossEvent

    /** 估算结果回执：伤亡结果只读表 [outcome]。 */
    data class Result(
        val outcome: LossOutcome,
    ) : LossEvent
}
