package io.legado.app.ui.map.inspect

import io.legado.app.core.host.battleloss.BattlelossStage
import io.legado.app.core.host.battleloss.Verdict

/**
 * 战损推演面板 · 纯 JVM 视图模型。
 *
 * 职责边界：文案归一（兵力文案 → Int、战力文案 → Double）在模型层；平方律不变量、胜负判定、
 * 胜方开方余量 / 败方归零规则单一源在 core [io.legado.app.core.host.battleloss.BattlelossHost]，
 * 本类不复制第二份。非法入参由 core 判 Failed，reason 原样上屏；文案本身无法解析时模型层
 * 收口为 Failed 视图，不穿透到组合层。
 *
 * 口径提示（面板文案同步标注）：本面板走 core 兰彻斯特平方律；与壳层既有
 * `CombatResolver` 损耗池按占比分摊、双方都损的口径不同，互不替换。
 */

/** 面板输入的双方原始文案。 */
data class LossInput(
    val aForceText: String,
    val bForceText: String,
    val aPowerText: String,
    val bPowerText: String,
)

/** 战损推演面板视图态（不可变，外部只读）。 */
data class LossInspectView(
    /** 宿主收口态；模型尚未发起任何估算时为 null。 */
    val stage: BattlelossStage?,
    /** Empty / Failed / Degraded 携带的可读原因；常规态为 null。 */
    val reason: String?,
    /** 胜负判定；无结果时为 null。 */
    val verdict: Verdict?,
    val aRemaining: Double,
    val bRemaining: Double,
    val probes: Int,
    val resolved: Int,
    val misses: Int,
)

class LossInspectModel(
    private val bridge: LossInspectBridge,
) {

    /** 按文案输入发起一次估算；解析失败直接回 Failed 视图，不进 Host。 */
    fun estimate(input: LossInput): LossInspectView {
        val aForce = input.aForceText.trim().toIntOrNull()
        val bForce = input.bForceText.trim().toIntOrNull()
        val aPower = input.aPowerText.trim().toDoubleOrNull()
        val bPower = input.bPowerText.trim().toDoubleOrNull()
        if (aForce == null || bForce == null || aPower == null || bPower == null) {
            return LossInspectView(
                stage = null,
                reason = "兵力 / 战力无法解析：请输入整数兵力与正数战力",
                verdict = null,
                aRemaining = 0.0,
                bRemaining = 0.0,
                probes = bridge.stats().snapshot().probes,
                resolved = bridge.stats().snapshot().resolved,
                misses = bridge.stats().snapshot().misses,
            )
        }
        bridge.estimate(aForce, bForce, aPower, bPower)
        return snapshot()
    }

    private fun snapshot(): LossInspectView {
        val state = bridge.state()
        val stats = bridge.stats().snapshot()
        return when (state) {
            is io.legado.app.core.host.battleloss.BattlelossState.Ready -> LossInspectView(
                stage = bridge.stage(),
                reason = null,
                verdict = state.outcome.verdict,
                aRemaining = state.outcome.aRemaining,
                bRemaining = state.outcome.bRemaining,
                probes = stats.probes,
                resolved = stats.resolved,
                misses = stats.misses,
            )
            is io.legado.app.core.host.battleloss.BattlelossState.Degraded -> LossInspectView(
                stage = bridge.stage(),
                reason = state.reason,
                verdict = state.outcome.verdict,
                aRemaining = state.outcome.aRemaining,
                bRemaining = state.outcome.bRemaining,
                probes = stats.probes,
                resolved = stats.resolved,
                misses = stats.misses,
            )
            io.legado.app.core.host.battleloss.BattlelossState.Empty -> LossInspectView(
                stage = bridge.stage(),
                reason = "双方兵力皆空",
                verdict = null,
                aRemaining = 0.0,
                bRemaining = 0.0,
                probes = stats.probes,
                resolved = stats.resolved,
                misses = stats.misses,
            )
            is io.legado.app.core.host.battleloss.BattlelossState.Failed -> LossInspectView(
                stage = bridge.stage(),
                reason = state.reason,
                verdict = null,
                aRemaining = 0.0,
                bRemaining = 0.0,
                probes = stats.probes,
                resolved = stats.resolved,
                misses = stats.misses,
            )
        }
    }

    companion object {
        /** 面板首屏示例输入（仅展示用种子；规则口径仍以 core 为准）。 */
        fun sample(): LossInput = LossInput(
            aForceText = "100",
            bForceText = "50",
            aPowerText = "1.0",
            bPowerText = "1.0",
        )
    }
}
