package io.legado.app.core.host.battleloss

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sqrt

/**
 * 伤亡估算宿主（纯 JVM，无 IO / 协程 / 日志 / 随机 / 系统时钟）。
 *
 * 规则口径：
 * - 平方律不变量：aPower·a² − bPower·b²；大于零甲胜，小于零乙胜，恰好为零判 Draw。
 * - 胜者剩余兵力 = 根号下（本方初始平方 − 对方战力比 × 对方初始平方）；负方归零。
 * - 双方兵力皆空落 [BattlelossState.Empty]；兵力为负、战力非正或非有限值判非法，落 Failed。
 * - 差值落在噪声级epsilon以内视为势均力敌，落 [BattlelossState.Degraded]，双方余员夹零。
 */
sealed interface BattlelossState {

    /** 正常给出估算结果。 */
    data class Ready(
        val outcome: LossOutcome,
    ) : BattlelossState

    /** 估算收口，但势均力敌到判别噪声级；[reason] 记录降级原因。 */
    data class Degraded(
        val outcome: LossOutcome,
        val reason: String,
    ) : BattlelossState

    /** 双方兵力皆空，链路正常。 */
    data object Empty : BattlelossState

    /** 入参非法：携带可读原因，等待下一次估算恢复。 */
    data class Failed(
        val reason: String,
    ) : BattlelossState
}

/** 宿主显式状态枚举，供视觉层按态分流；与 [BattlelossState] 一一对应。 */
enum class BattlelossStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/**
 * 估算宿主：一次 [estimate] 调用迁移一次状态；统计只读累计，不参与胜负判定。
 */
class BattlelossHost {

    private var stats: BattlelossStats = BattlelossStats.Empty

    private var state: BattlelossState = BattlelossState.Empty

    /**
     * 估算双方交战后的剩余兵力；调用时刻 [nowMs] 由外部传入。非法入参不抛异常，落 Failed。
     */
    fun estimate(
        aForce: Int,
        bForce: Int,
        aPower: Double,
        bPower: Double,
        nowMs: Long,
    ): BattlelossState {
        stats = stats.bumpProbe(nowMs)
        if (aForce < 0 || bForce < 0) {
            state = BattlelossState.Failed("force must not be negative: a=$aForce b=$bForce")
            stats = stats.bumpMiss()
            return state
        }
        if (aPower <= 0.0 || bPower <= 0.0) {
            state = BattlelossState.Failed("power must be positive: a=$aPower b=$bPower")
            stats = stats.bumpMiss()
            return state
        }
        if (!aPower.isFinite() || !bPower.isFinite()) {
            state = BattlelossState.Failed("power not finite: a=$aPower b=$bPower")
            stats = stats.bumpMiss()
            return state
        }
        if (aForce == 0 && bForce == 0) {
            state = BattlelossState.Empty
            stats = stats.bumpMiss()
            return state
        }
        if (aForce == 0) {
            state = BattlelossState.Ready(LossOutcome(0.0, bForce.toDouble(), Verdict.BWon))
            stats = stats.bumpHit()
            return state
        }
        if (bForce == 0) {
            state = BattlelossState.Ready(LossOutcome(aForce.toDouble(), 0.0, Verdict.AWon))
            stats = stats.bumpHit()
            return state
        }
        val a0 = aForce.toDouble()
        val b0 = bForce.toDouble()
        val aSq = aPower * a0 * a0
        val bSq = bPower * b0 * b0
        val diff = aSq - bSq
        val scale = max(max(aSq, bSq), 1.0)
        if (diff != 0.0 && abs(diff) <= NEAR_TIE_EPS * scale) {
            state = BattlelossState.Degraded(
                LossOutcome(0.0, 0.0, Verdict.Draw),
                "near tie within epsilon",
            )
            stats = stats.bumpHit()
            return state
        }
        val outcome = when {
            diff > 0.0 -> {
                val radicand = a0 * a0 - (bPower / aPower) * b0 * b0
                LossOutcome(sqrt(max(radicand, 0.0)), 0.0, Verdict.AWon)
            }
            diff < 0.0 -> {
                val radicand = b0 * b0 - (aPower / bPower) * a0 * a0
                LossOutcome(0.0, sqrt(max(radicand, 0.0)), Verdict.BWon)
            }
            else -> LossOutcome(0.0, 0.0, Verdict.Draw)
        }
        state = BattlelossState.Ready(outcome)
        stats = stats.bumpHit()
        return state
    }

    /** 当前状态只读副本：外部拿不到可变引用，状态迁移只经 estimate 收口一处。 */
    fun state(): BattlelossState = state

    /** 当前宿主显式状态：由内部状态映射出枚举供壳层分流，外部不直接改写状态机。 */
    fun stage(): BattlelossStage = when (state) {
        is BattlelossState.Ready -> BattlelossStage.Ready
        is BattlelossState.Degraded -> BattlelossStage.Degraded
        is BattlelossState.Empty -> BattlelossStage.Empty
        is BattlelossState.Failed -> BattlelossStage.Failed
        else -> BattlelossStage.Failed
    }

    /** 当前累计统计只读快照：计数字段不可变，调用方拿到副本不会反向改动宿主累计。 */
    fun stats(): BattlelossStats = stats

    companion object {
        private const val NEAR_TIE_EPS = 1e-9
    }
}
