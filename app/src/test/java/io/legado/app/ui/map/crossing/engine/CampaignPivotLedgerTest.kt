package io.legado.app.ui.map.crossing.engine

import io.legado.app.ui.map.crossing.model.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * M4 决策转折点台账 · 单测（纯 JVM，同包经 [CampaignController.recordPivot] /
 * [CampaignController.pivotLedger] 直调入账与回读）。
 *
 * 把守口径：
 * 1. 去重入账：同回合同 corps 重复覆盖只留最终项，时间轴不重复打点。
 * 2. 规则裁决不入账：无覆盖的回合台账无新增；仅被玩家覆盖的军队入账。
 * 3. 分支归位：[CampaignController.restoreBranch] 后台账回到存档时刻，被丢弃时间线的转折不残留。
 * 4. 回合号区间：入账回合号不越界、不回退，且不晚于快照回合。
 * 5. 掩码不泄露：未观测敌军的覆盖条目意图 / 目标点随既有情报掩码置 null，名称作存在性线索保留。
 *
 * 断言口径：先取条目再取值，禁止非空断言穿透；台账缺条目时失败表现为断言失败而非 NPE。
 */
class CampaignPivotLedgerTest {

    @Test
    fun `M4-1 同回合同 corps 重复覆盖只留最终项 不重复入账`() {
        val controller = CampaignController.load(PIVOT_JSON, null)
        val a1 = controller.corps.first { it.id == "a1" }

        controller.step(mapOf("a1" to Intent.FLANK))
        // 模拟壳层在步进前累积多次下令：同回合再直调两道覆盖，最终项生效、台账不重复打点。
        controller.recordPivot(a1, Intent.ADVANCE)
        controller.recordPivot(a1, Intent.SUPPORT)

        val ledger = controller.pivotLedger()
        assertEquals("同回合同 corps 只入账一条", 1, ledger.size)
        val entry = ledger.first()
        assertEquals("回合号为当前回合", 1, entry.turn)
        assertEquals("条目归属 a1", "a1", entry.corpsId)
        assertEquals("最终项新意图应为 SUPPORT", Intent.SUPPORT, entry.toIntent)
        assertEquals("原意图记录覆盖前在阵意图 FLANK", Intent.FLANK, entry.fromIntent)
    }

    @Test
    fun `M4-2 规则裁决回合台账无新增 仅玩家覆盖入账`() {
        val controller = CampaignController.load(PIVOT_JSON, null)

        controller.step()
        assertTrue("规则裁决（无覆盖）回合台账无新增", controller.pivotLedger().isEmpty())

        controller.step(mapOf("a1" to Intent.FLANK))
        val ids = controller.pivotLedger().map { it.corpsId }.toSet()
        assertEquals("仅被玩家覆盖的 a1 入账；规则裁决的 b1 / b2 不入账", setOf("a1"), ids)
    }

    @Test
    fun `M4-3 restoreBranch 后台账回到存档时刻 不带入被丢弃时间线转折`() {
        val controller = CampaignController.load(PIVOT_JSON, null)
        controller.step(mapOf("a1" to Intent.FLANK))
        val branchA = controller.saveBranch()
        assertEquals("存档 A 携带回合 1 的 1 条转折", 1, branchA.pivots.size)

        controller.step(mapOf("a1" to Intent.ADVANCE))
        assertEquals("推进到回合 2 后台账应有 2 条", 2, controller.pivotLedger().size)

        controller.restoreBranch(branchA)
        val restored = controller.pivotLedger()
        assertEquals("恢复后台账与存档 A 逐条目一致", branchA.pivots, restored)
        assertTrue("被丢弃时间线的回合 2 转折不残留", restored.none { it.turn == 2 })

        val again = controller.saveBranch()
        assertEquals("恢复后再存档台账与 A 一致", branchA.pivots, again.pivots)
    }

    @Test
    fun `M4-4 回合号落在快照区间内 不越界不回退`() {
        val controller = CampaignController.load(PIVOT_JSON, null)
        controller.step(mapOf("a1" to Intent.FLANK))
        controller.step(mapOf("a1" to Intent.ADVANCE))

        val ledger = controller.pivotLedger()
        assertEquals("两回合各入账一条", 2, ledger.size)
        ledger.forEach { entry ->
            assertTrue("回合号不越下界（≥1）", entry.turn >= 1)
            assertTrue("回合号不越上界（≤当前回合）", entry.turn <= controller.turn)
        }
        val turns = ledger.map { it.turn }
        assertEquals("回合号不回退（单调不减）", turns, turns.sorted())

        val snap = controller.snapshot()
        assertTrue("快照回合覆盖台账最大回合号", snap.turn >= ledger.maxOf { it.turn })
    }

    @Test
    fun `M4-5 未观测敌军的覆盖条目掩码意图与目标点 不泄露情报外信息`() {
        val controller = CampaignController.load(PIVOT_JSON, null)
        controller.step(mapOf("b1" to Intent.FLANK, "b2" to Intent.ADVANCE))

        val snap = controller.snapshot()
        val b1 = snap.pivots.first { it.corpsId == "b1" }
        assertEquals("已观测敌军转折保留新意图", Intent.FLANK, b1.toIntent)

        val b2 = snap.pivots.first { it.corpsId == "b2" }
        assertEquals("未观测敌军保留名称存在性线索", "丙", b2.corpsName)
        assertNull("未观测敌军原意图掩码", b2.fromIntent)
        assertNull("未观测敌军新意图掩码", b2.toIntent)
        assertNull("未观测敌军目标点纬度掩码", b2.targetLat)
        assertNull("未观测敌军目标点经度掩码", b2.targetLng)

        // 与既有 CorpsView 掩码口径交叉核对：b2 视图同样未观测、意图与目标点掩码。
        val b2View = snap.corps.first { it.id == "b2" }
        assertFalse("b2 未被观测", b2View.observed)
        assertNull("b2 视图意图掩码口径一致", b2View.intent)
        assertNull("b2 视图目标点纬度掩码口径一致", b2View.targetLat)
        assertNull("b2 视图目标点经度掩码口径一致", b2View.targetLng)
    }

    private companion object {

        /**
         * 台账用例：a1 本方驻原点；b1 近邻（首回合被目睹）；b2 远距（未观测）。
         * 双方等力据守，避免首回合接触交战损耗干扰台账断言。
         */
        const val PIVOT_JSON: String = """
{
  "id": "m4-pivot",
  "terrainFocus": { "center": [0.0, 0.0], "radius": 50 },
  "duration": 10,
  "victory": { "type": "defend", "side": "a" },
  "armies": [
    { "id": "a1", "name": "甲", "side": "a", "initialPos": [0.0, 0.0],
      "strength": 10, "type": "regular", "morale": "steady", "intent": "hold" },
    { "id": "b1", "name": "乙", "side": "b", "initialPos": [0.001, 0.001],
      "strength": 10, "type": "regular", "morale": "steady", "intent": "hold" },
    { "id": "b2", "name": "丙", "side": "b", "initialPos": [0.40, 0.40],
      "strength": 10, "type": "regular", "morale": "steady", "intent": "hold" }
  ]
}
"""
    }
}
