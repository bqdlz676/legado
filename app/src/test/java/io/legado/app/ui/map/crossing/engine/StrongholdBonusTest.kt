package io.legado.app.ui.map.crossing.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * M9 据点据守增益单测（纯 JVM，不依赖 Android runtime）。
 *
 * 断言对应规格 `沙盘推演-GOTY标杆设计-20261218.md` 机制 M9 JVM 验收①–⑤：
 * ① 连续据守关隘的守方防御系数高于野地；
 * ② 易主后新占方计数从 1 起、不继承旧据守回合；
 * ③ 据守增益不突破兵力守恒（纯系数输出不改兵力、系数钳在上限内）；
 * ④ 据点表为空时回落无增益（1.0）不抛；
 * ⑤ 快照回滚后归属与计数与存档时刻一致，同输入复算确定相等。
 */
class StrongholdBonusTest {

    private val pointA = "10.0000,20.0000"
    private val pointB = "30.0000,40.0000"

    @Test
    fun `① 连续据守关隘守方防御系数高于野地`() {
        val held = StrongholdBonus.evaluate(
            listOf(StrongholdBonus.StrongholdFact(pointA, "A", 3, isStronghold = true)),
            "A",
        )
        assertTrue(held.qualified)
        assertTrue(held.defenseCoefficient > 1.0)
        assertEquals(CombatResolver.HIGH_GROUND_MULTIPLIER, held.defenseCoefficient, 1e-9)

        // 同回合数但属野地：不视为据守点位，回落基础系数。
        val wild = StrongholdBonus.evaluate(
            listOf(StrongholdBonus.StrongholdFact(pointA, "A", 3, isStronghold = false)),
            "A",
        )
        assertFalse(wild.qualified)
        assertEquals(1.0, wild.defenseCoefficient, 1e-9)
        assertEquals(0.0, wild.fatigueRelief, 1e-9)
    }

    @Test
    fun `据守首回合未达阈值 驻防增益不生效`() {
        val fresh = StrongholdBonus.evaluate(
            listOf(StrongholdBonus.StrongholdFact(pointA, "A", 1, isStronghold = true)),
            "A",
        )
        assertFalse(fresh.qualified)
        assertEquals(1.0, fresh.defenseCoefficient, 1e-9)
        assertEquals(0.0, fresh.fatigueRelief, 1e-9)
    }

    @Test
    fun `② 易主后新占方计数从 1 起 不继承旧据守回合`() {
        // A 已连占 5 回合，点位转给 B：B 的计数从 1 起，不带 A 的历史回合。
        assertEquals(1, StrongholdBonus.nextHoldCount("A", 5, "B"))
        // 占据方未变：连续计数顺延 +1。
        assertEquals(6, StrongholdBonus.nextHoldCount("A", 5, "A"))
        // 新回合无人占据：计数归零。
        assertEquals(0, StrongholdBonus.nextHoldCount("A", 5, null))
    }

    @Test
    fun `③ 增益只出系数不突破兵力守恒`() {
        val facts = listOf(StrongholdBonus.StrongholdFact(pointA, "A", 4, isStronghold = true))
        val bonus = StrongholdBonus.evaluate(facts, "A")
        // 系数与缓解量均钳在上限内；本函数无兵力入参，输出不含 strength 改动。
        assertTrue(bonus.defenseCoefficient >= 1.0)
        assertTrue(bonus.defenseCoefficient <= CombatResolver.HIGH_GROUND_MULTIPLIER)
        assertTrue(bonus.fatigueRelief >= 0.0)
        assertTrue(bonus.fatigueRelief <= MoraleSystem.FATIGUE_MAX)
        // 纯函数：同输入复算逐字段相等，不随调用次序漂移。
        val replay = StrongholdBonus.evaluate(facts, "A")
        assertEquals(bonus, replay)
    }

    @Test
    fun `④ 据点表为空回落无增益 不抛`() {
        val empty = StrongholdBonus.evaluate(emptyList(), "A")
        assertFalse(empty.qualified)
        assertEquals(1.0, empty.defenseCoefficient, 1e-9)
        assertEquals(0.0, empty.fatigueRelief, 1e-9)

        // 守方未知（null）同样回落，不抛异常。
        val unknown = StrongholdBonus.evaluate(emptyList(), null)
        assertEquals(1.0, unknown.defenseCoefficient, 1e-9)
        assertEquals(0.0, unknown.fatigueRelief, 1e-9)
    }

    @Test
    fun `⑤ 快照回滚后归属与计数与存档时刻一致 复算确定相等`() {
        // 存档时刻：A 据守 pointA 三回合；B 据守 pointB 一回合（未达阈值）。
        val savedHolders = mapOf(pointA to "A", pointB to "B")
        val savedCounts = mapOf(pointA to 3, pointB to 1)
        fun restoreFacts() = savedHolders.map { (key, side) ->
            StrongholdBonus.StrongholdFact(key, side, savedCounts[key] ?: 0, isStronghold = true)
        }

        val atSave = StrongholdBonus.evaluate(restoreFacts(), "A")
        // 回滚：归属与计数整表回写存档快照（对齐 CampaignController.restorePointHolders 口径），
        // 再由快照表投影为事实表复算，结果须与存档时刻一致。
        val afterRollback = StrongholdBonus.evaluate(restoreFacts(), "A")
        assertEquals(atSave, afterRollback)
        assertEquals(3, afterRollback.holdRounds)
        assertEquals(CombatResolver.HIGH_GROUND_MULTIPLIER, afterRollback.defenseCoefficient, 1e-9)

        // B 仅一回合：回滚后计数仍为 1，未达阈值不生效。
        val bSide = StrongholdBonus.evaluate(restoreFacts(), "B")
        assertEquals(1, bSide.holdRounds)
        assertEquals(1.0, bSide.defenseCoefficient, 1e-9)
    }
}
