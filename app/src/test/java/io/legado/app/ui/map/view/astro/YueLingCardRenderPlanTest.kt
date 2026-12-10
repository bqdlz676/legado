package io.legado.app.ui.map.view.astro

import io.legado.app.ui.map.host.YueLingCardAction
import io.legado.app.ui.map.host.YueLingCardPhase
import io.legado.app.ui.map.host.YueLingCardStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-239 [YueLingCardRenderPlan] 单测：月令卡面字段落点、误差说明硬门槛卡面可见、
 * 失败态原因上屏。结论经 host store 接甲-3 [MonthLingCompute2] 只读解得。
 */
class YueLingCardRenderPlanTest {

    private fun resolvedStore() = YueLingCardStore().apply {
        dispatch(YueLingCardAction.Resolve(2026, 3, 21))
    }

    @Test
    fun `空态各名目为空 误差说明隐藏`() {
        val frame = YueLingCardRenderPlan.build(io.legado.app.ui.map.host.YueLingCardState.empty())
        assertEquals("", frame.lingLabel)
        assertEquals("", frame.termName)
        assertFalse(frame.errorNoteVisible)
        assertEquals("", frame.errorNote)
    }

    @Test
    fun `就绪态误差说明卡面可见且文案非空`() {
        val frame = YueLingCardRenderPlan.build(resolvedStore().currentState())
        assertTrue(frame.errorNoteVisible)
        assertTrue(frame.errorNote.isNotBlank())
    }

    @Test
    fun `误差带为 1 天透传到帧`() {
        val frame = YueLingCardRenderPlan.build(resolvedStore().currentState())
        assertEquals(1.0, frame.errorToleranceDays, 0.0001)
    }

    @Test
    fun `误差文案含误差带与日级口径`() {
        val note = YueLingCardRenderPlan.buildErrorNote(1.0)
        assertTrue(note.contains("±1.0 天"))
        assertTrue(note.contains("日级"))
        assertTrue(note.contains("平气近似锚点"))
    }

    @Test
    fun `失败态误差说明隐藏 不进日志兜底`() {
        val store = YueLingCardStore()
        store.dispatch(YueLingCardAction.Resolve(2026, 2, 30))
        val frame = YueLingCardRenderPlan.build(store.currentState())
        assertFalse(frame.errorNoteVisible)
        assertEquals("", frame.errorNote)
    }

    @Test
    fun `失败态原因卡面可见`() {
        val store = YueLingCardStore()
        store.dispatch(YueLingCardAction.Resolve(2026, 2, 30))
        val frame = YueLingCardRenderPlan.build(store.currentState())
        assertTrue(frame.showMessage)
        assertNotNull(frame.message)
        assertTrue(frame.message!!.isNotBlank())
    }

    @Test
    fun `解得 2026-03-21 月令仲春`() {
        val frame = YueLingCardRenderPlan.build(resolvedStore().currentState())
        assertEquals("仲春", frame.lingLabel)
    }

    @Test
    fun `节气段标签为春分指向清明`() {
        val frame = YueLingCardRenderPlan.build(resolvedStore().currentState())
        assertEquals("春分 → 清明", YueLingCardRenderPlan.termSegmentLabel(frame.termName, frame.nextTermName))
    }

    @Test
    fun `卦名空回落占位 不臆配`() {
        assertEquals("卦位未命中", YueLingCardRenderPlan.guaLabel(""))
    }

    @Test
    fun `卡面标题为月令名加所属季`() {
        val frame = YueLingCardRenderPlan.build(resolvedStore().currentState())
        assertEquals("仲春 · 春", YueLingCardRenderPlan.titleLabel(frame.lingLabel, frame.season))
    }

    @Test
    fun `就绪态提示文案隐藏`() {
        val frame = YueLingCardRenderPlan.build(resolvedStore().currentState())
        assertFalse(frame.showMessage)
    }

    @Test
    fun `当月中气透传`() {
        val frame = YueLingCardRenderPlan.build(resolvedStore().currentState())
        assertEquals("春分", frame.zhongQi)
    }

    @Test
    fun `非法日期落失败帧 原因非空`() {
        val store = YueLingCardStore()
        store.dispatch(YueLingCardAction.Resolve(2026, 13, 40))
        val frame = YueLingCardRenderPlan.build(store.currentState())
        assertEquals(YueLingCardPhase.FAILED, frame.phase)
        assertTrue(frame.message!!.isNotBlank())
    }

    @Test
    fun `误差文案构建函数与 host 口径一致`() {
        val note = YueLingCardRenderPlan.buildErrorNote(1.0)
        assertTrue(note.startsWith("平气近似锚点：交节日误差"))
    }

    @Test
    fun `所属季名透传为春`() {
        val frame = YueLingCardRenderPlan.build(resolvedStore().currentState())
        assertEquals("春", frame.season)
    }
}
