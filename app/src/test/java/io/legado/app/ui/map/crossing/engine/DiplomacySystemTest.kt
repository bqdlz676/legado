package io.legado.app.ui.map.crossing.engine

import io.legado.app.ui.map.crossing.model.DiplomacyDef
import io.legado.app.ui.map.crossing.model.Relation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 外交命令裁决纯函数单测（纯 JVM，GOTY-11 单 5）。
 *
 * 把守审计口径「单 5：外交命令模型与裁决纯函数」四条断言：
 * ① 结盟双方多回合并肩兵力不互耗（盟友查询对称、伤害口径不结算）；
 * ② 背盟后下回合进入敌对伤害结算；
 * ③ 关系变更写结构化事件 + 可读日志（含双方与关系转移）；
 * ④ 非法关系值 / 未知阵营回落不崩，状态不被改写。
 *
 * 本层不接 UI、不接 CampaignController；伤害口径对齐控制器 `filterEnemiesOf`：
 * 盟友不进敌军集，非同方且非盟友才进入结算。
 */
class DiplomacySystemTest {

    // ── ① 结盟双方多回合不互耗 ─────────────────────────────────

    @Test
    fun `结盟双方多回合内不互耗，盟友查询对称`() {
        val state = DiplomacySystem.fromDefs(listOf(DiplomacyDef("a", "b", Relation.ALLIED)))

        // 多回合复核：连续三个回合查询，盟友双向均不进入伤害结算、不判敌对。
        repeat(3) {
            assertFalse("盟友之间不得结算伤害", state.shouldSettleDamage("a", "b"))
            assertFalse("盟友之间不得结算伤害", state.shouldSettleDamage("b", "a"))
            assertFalse("盟友不得判为敌对", state.isHostile("a", "b"))
            assertFalse("盟友不得判为敌对", state.isHostile("b", "a"))
        }

        assertTrue(state.isAllied("a", "b"))
        assertTrue(state.isAllied("b", "a"))
        assertEquals(setOf("b"), state.alliesOf("a"))
        assertEquals(setOf("a"), state.alliesOf("b"))
        // 第三方未登记侧不被误判为盟友。
        assertFalse(state.isAllied("a", "c"))
        assertTrue(state.shouldSettleDamage("a", "c"))
    }

    // ── ② 背盟后下回合进入敌对伤害结算 ─────────────────────────

    @Test
    fun `背盟后关系转敌对，进入敌对伤害结算`() {
        val state = DiplomacySystem.fromDefs(listOf(DiplomacyDef("a", "b", Relation.ALLIED)))
        assertFalse(state.shouldSettleDamage("a", "b"))

        val outcome = DiplomacySystem.applyCommand(
            state,
            DiplomacySystem.DiplomacyCommand.BreakAlliance("a", "b"),
        )

        assertTrue("背盟应发生关系转移", outcome.changed)
        assertTrue(outcome.state.isHostile("a", "b"))
        assertTrue(outcome.state.isHostile("b", "a"))
        assertFalse(outcome.state.isAllied("a", "b"))
        assertTrue("背盟后下回合应进入敌对伤害结算", outcome.state.shouldSettleDamage("a", "b"))
        assertTrue("背盟后下回合应进入敌对伤害结算", outcome.state.shouldSettleDamage("b", "a"))
    }

    // ── ③ 关系变更写事件 / 日志（含双方与关系） ─────────────────

    @Test
    fun `缔盟与背盟事件条目含双方与关系转移`() {
        // 初始为未结盟的中立对（两侧已登记），缔盟由 NEUTRAL 转 ALLIED。
        val state = DiplomacySystem.fromDefs(listOf(DiplomacyDef("a", "b", Relation.NEUTRAL)))

        val form = DiplomacySystem.applyCommand(
            state,
            DiplomacySystem.DiplomacyCommand.FormAlliance("a", "b"),
        )
        assertTrue(form.changed)
        val formEvent = form.events.single()
        assertEquals("a", formEvent.a)
        assertEquals("b", formEvent.b)
        assertEquals(Relation.NEUTRAL, formEvent.from)
        assertEquals(Relation.ALLIED, formEvent.to)
        assertEquals(DiplomacySystem.DiplomacyEvent.FORM_ALLIANCE, formEvent.kind)
        val formText = form.entries.single().text
        assertTrue("日志须含双方", formText.contains("a") && formText.contains("b"))
        assertTrue("日志须含新关系", formText.contains("ALLIED"))

        val broken = DiplomacySystem.applyCommand(
            form.state,
            DiplomacySystem.DiplomacyCommand.BreakAlliance("a", "b"),
        )
        assertTrue(broken.changed)
        val brokenEvent = broken.events.single()
        assertEquals(Relation.ALLIED, brokenEvent.from)
        assertEquals(Relation.HOSTILE, brokenEvent.to)
        assertEquals(DiplomacySystem.DiplomacyEvent.BREAK_ALLIANCE, brokenEvent.kind)
        val brokenText = broken.entries.single().text
        assertTrue("日志须含双方", brokenText.contains("a") && brokenText.contains("b"))
        assertTrue("日志须含敌对关系", brokenText.contains("HOSTILE"))
    }

    // ── ④ 非法关系值 / 未知 side 回落不崩 ──────────────────────

    @Test
    fun `非法关系标签与未知阵营回落不崩，状态不变`() {
        // 非法标签由 Relation.fromLabel 兜底 NEUTRAL，不抛异常。
        val state = DiplomacySystem.fromDefs(
            listOf(DiplomacyDef("a", "b", Relation.fromLabel("warparty"))),
        )
        assertEquals(Relation.NEUTRAL, state.relationBetween("a", "b"))

        // 未知侧：盟友 / 敌对查询回落 false、盟友集为空；按 NEUTRAL 口径进入伤害结算；
        // 命令不抛、不臆造盟约。口径与控制器 enemiesOf 一致：未登记侧不在盟友集即交战方。
        assertTrue(state.alliesOf("ghost").isEmpty())
        assertFalse(state.isAllied("ghost", "a"))
        assertFalse(state.isHostile("ghost", "a"))
        assertTrue("未登记侧按 NEUTRAL 口径进入结算", state.shouldSettleDamage("ghost", "a"))

        val reject = DiplomacySystem.applyCommand(
            state,
            DiplomacySystem.DiplomacyCommand.FormAlliance("ghost", "phantom"),
        )
        assertFalse("未知阵营命令不得改写状态", reject.changed)
        assertSame("被拒绝时原样返回旧状态实例", state, reject.state)
        assertEquals(DiplomacySystem.DiplomacyEvent.REJECTED, reject.events.single().kind)

        // 空侧 / 同方对同方同样回落，不崩。
        val self = DiplomacySystem.applyCommand(
            state,
            DiplomacySystem.DiplomacyCommand.FormAlliance("a", "a"),
        )
        assertFalse(self.changed)
        assertSame(state, self.state)

        val blank = DiplomacySystem.applyCommand(
            state,
            DiplomacySystem.DiplomacyCommand.FormAlliance("", "b"),
        )
        assertFalse(blank.changed)
        assertSame(state, blank.state)

        // 对非盟约关系背盟无效，状态不变。
        val bogusBreak = DiplomacySystem.applyCommand(
            state,
            DiplomacySystem.DiplomacyCommand.BreakAlliance("a", "b"),
        )
        assertFalse(bogusBreak.changed)
        assertEquals(Relation.NEUTRAL, bogusBreak.state.relationBetween("a", "b"))
    }
}
