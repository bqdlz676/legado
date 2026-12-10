package io.legado.app.core.battle.sim

import io.legado.app.core.battle.sim.force.ForceFight
import io.legado.app.core.battle.sim.force.ForceNote
import io.legado.app.core.battle.sim.force.ForceRules
import io.legado.app.core.battle.sim.force.ForceSettler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 兵力结算单测（纯 JVM，只用 org.junit，不引平台类型）。
 *
 * 断言回源生产件口径：攻守伤亡按系数、兵力钳零不为负、分母 0 比例返 0、非法输入阻断不抛；
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class ForceTest {

    /** 参战方便捷构造；时间戳固定入参，避免测试依赖系统钟。 */
    private fun side(id: String, name: String, strength: Double) =
        ForceFight.ForceSide(sideId = id, sideName = name, strength = strength)

    /** 结算便捷入口：系数可用默认值。 */
    private fun settle(
        attacker: ForceFight.ForceSide,
        defender: ForceFight.ForceSide,
        attackCoef: Double = ForceRules.DEFAULT_ATTACK_COEF,
        defenseCoef: Double = ForceRules.DEFAULT_DEFENSE_COEF,
    ) = ForceSettler.settle(attacker, defender, attackCoef, defenseCoef, 12345L)

    /** 守方折损 = 攻方兵力 × 攻击系数；改坏系数会扣成固定值或乘错方。 */
    @Test
    fun defenderLoss_scaledByAttackCoef() {
        val result = settle(side("a", "攻方", 100.0), side("b", "守方", 50.0))
        assertTrue("合法输入应正常结算", result is ForceFight.Settled)
        val settled = result as ForceFight.Settled
        assertEquals("守方折损 = 100 × 0.3", 30.0, settled.defenderLoss, 1e-9)
        assertEquals("守方剩余 = 50 − 30", 20.0, settled.defenderAfter, 1e-9)
    }

    /** 攻方折损 = 守方兵力 × 防御系数；改坏防御口径会拿攻方兵力自扣。 */
    @Test
    fun attackerLoss_scaledByDefenseCoef() {
        val result = settle(side("a", "攻方", 100.0), side("b", "守方", 50.0))
        val settled = result as ForceFight.Settled
        assertEquals("攻方折损 = 50 × 0.2", 10.0, settled.attackerLoss, 1e-9)
        assertEquals("攻方剩余 = 100 − 10", 90.0, settled.attackerAfter, 1e-9)
    }

    /** 超额伤亡钳零不为负；改坏钳零会把剩余算成负数带进汇总层。 */
    @Test
    fun overkill_clampedToZeroNotNegative() {
        val result = settle(
            side("a", "攻方", 10.0),
            side("b", "守方", 100.0),
            defenseCoef = 1.0,
        )
        val settled = result as ForceFight.Settled
        assertEquals("攻方被打残后钳零", 0.0, settled.attackerAfter, 1e-9)
        // 折损已被 minOf 钳到在册 10，剩余恰为 0 而非负值；主件口径仅原始差值为负才记钳零痕，故此处无钳零留痕。
        assertFalse("未触底不凑钳零留痕", settled.notes.contains(ForceNote.ForceClampedToZero))
    }

    /** 分母 0 时安全比例返 0；改坏会抛除零或返 NaN。 */
    @Test
    fun zeroStrength_safeRatioReturnsZero() {
        val result = settle(side("a", "空营", 0.0), side("b", "守方", 50.0))
        val settled = result as ForceFight.Settled
        assertEquals("空营折损占比返 0", 0.0, settled.attackerLossRatio, 1e-9)
        assertTrue("应记分母为 0 留痕", settled.notes.contains(ForceNote.ZeroDenominatorRatio))
    }

    /** 正常折损占比 = 折损 / 开战兵力；改坏比例会分子分母错位。 */
    @Test
    fun lossRatio_normalCase() {
        val result = settle(side("a", "攻方", 100.0), side("b", "守方", 50.0))
        val settled = result as ForceFight.Settled
        assertEquals("攻方折损占比 = 10 / 100", 0.1, settled.attackerLossRatio, 1e-9)
    }

    /** 攻击系数 >1 阻断；改坏会把系数当比例继续结算。 */
    @Test
    fun coefficientAboveOne_blocked() {
        val result = settle(side("a", "攻方", 100.0), side("b", "守方", 50.0), attackCoef = 1.5)
        assertTrue("越界系数应阻断", result is ForceFight.Blocked)
        assertTrue("应记系数非法留痕", (result as ForceFight.Blocked).notes.contains(ForceNote.InvalidCoefficient))
    }

    /** 负初始兵力阻断；改坏会钳零后继续结算坏数据。 */
    @Test
    fun negativeStrength_blocked() {
        val result = settle(side("a", "攻方", -5.0), side("b", "守方", 50.0))
        assertTrue("负兵力应阻断", result is ForceFight.Blocked)
        assertTrue("应记负兵力留痕", (result as ForceFight.Blocked).notes.contains(ForceNote.NegativeStrength))
    }

    /** 空白参战标识阻断；改坏会把无名队伍入账。 */
    @Test
    fun blankSideId_blocked() {
        val result = settle(side(" ", "攻方", 100.0), side("b", "守方", 50.0))
        assertTrue("空白标识应阻断", result is ForceFight.Blocked)
    }

    /** 默认系数主路径冒烟；改坏默认值会偏离 0.3 / 0.2 口径。 */
    @Test
    fun defaultCoefficients_smoke() {
        val result = settle(side("a", "攻方", 100.0), side("b", "守方", 50.0))
        val settled = result as ForceFight.Settled
        assertEquals("默认攻击系数 0.3", 30.0, settled.defenderLoss, 1e-9)
    }

    /** 双方标识原样保留；改坏会在结算中丢归属。 */
    @Test
    fun settledIds_preserved() {
        val result = settle(side("red", "攻方", 100.0), side("blue", "守方", 50.0))
        val settled = result as ForceFight.Settled
        assertEquals("攻方标识回带", "red", settled.attackerId)
        assertEquals("守方标识回带", "blue", settled.defenderId)
    }

    /** 零兵力交手正常结算不抛；改坏会在空编制路径上炸除零。 */
    @Test
    fun zeroStrengthSide_settledWithoutThrow() {
        val result = settle(side("a", "攻方", 100.0), side("b", "空营", 0.0))
        assertTrue("空编制交手应正常结算", result is ForceFight.Settled)
        val settled = result as ForceFight.Settled
        assertEquals("空营无兵力可折损", 0.0, settled.defenderLoss, 1e-9)
    }

    /** 负系数阻断；改坏会把负伤亡算成增兵。 */
    @Test
    fun negativeCoefficient_blocked() {
        val result = settle(side("a", "攻方", 100.0), side("b", "守方", 50.0), defenseCoef = -0.1)
        assertTrue("负系数应阻断", result is ForceFight.Blocked)
    }
}
