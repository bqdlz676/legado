package io.legado.app.ui.map.host

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-239 [YueLingCardStore] 单测：消费甲-3 [MonthLingCompute2.resolve] 真实结论；
 * 误差说明必须卡面可见；非法日期落失败态且原因卡面可见。
 */
class YueLingCardViewTest {

    @Test
    fun `初始为无数据态 各名目为空 误差说明隐藏`() {
        val store = YueLingCardStore()
        val state = store.currentState()
        assertEquals(YueLingCardPhase.EMPTY, state.phase)
        assertEquals("", state.lingLabel)
        assertEquals("", state.termName)
        assertFalse(state.errorNoteVisible)
        assertEquals("", state.errorNote)
    }

    @Test
    fun `解得 2026-03-21 落就绪态 月令仲春`() {
        val store = YueLingCardStore()
        store.dispatch(YueLingCardAction.Resolve(2026, 3, 21))
        val state = store.currentState()
        assertEquals(YueLingCardPhase.READY, state.phase)
        assertEquals("仲春", state.lingLabel)
    }

    @Test
    fun `误差说明卡面可见 文案非空`() {
        val store = YueLingCardStore()
        store.dispatch(YueLingCardAction.Resolve(2026, 3, 21))
        val state = store.currentState()
        assertTrue(state.errorNoteVisible)
        assertTrue(state.errorNote.isNotBlank())
    }

    @Test
    fun `误差带为 1 天`() {
        val store = YueLingCardStore()
        store.dispatch(YueLingCardAction.Resolve(2026, 3, 21))
        assertEquals(1.0, store.currentState().errorToleranceDays, 0.0001)
    }

    @Test
    fun `所属季为春`() {
        val store = YueLingCardStore()
        store.dispatch(YueLingCardAction.Resolve(2026, 3, 21))
        assertEquals("春", store.currentState().season)
    }

    @Test
    fun `节气段为春分 下一节气清明`() {
        val store = YueLingCardStore()
        store.dispatch(YueLingCardAction.Resolve(2026, 3, 21))
        val state = store.currentState()
        assertEquals("春分", state.termName)
        assertEquals("清明", state.nextTermName)
    }

    @Test
    fun `当月中气为春分`() {
        val store = YueLingCardStore()
        store.dispatch(YueLingCardAction.Resolve(2026, 3, 21))
        assertEquals("春分", store.currentState().zhongQi)
    }

    @Test
    fun `非法日期 2 月 30 日落失败态 原因卡面可见`() {
        val store = YueLingCardStore()
        store.dispatch(YueLingCardAction.Resolve(2026, 2, 30))
        val state = store.currentState()
        assertEquals(YueLingCardPhase.FAILED, state.phase)
        assertNotNull(state.message)
        assertTrue(state.message!!.isNotBlank())
    }

    @Test
    fun `失败态误差说明隐藏 不进日志兜底`() {
        val store = YueLingCardStore()
        store.dispatch(YueLingCardAction.Resolve(2026, 2, 30))
        val state = store.currentState()
        assertFalse(state.errorNoteVisible)
        assertEquals("", state.errorNote)
    }

    @Test
    fun `公元年越界落拒绝态`() {
        val store = YueLingCardStore()
        store.dispatch(YueLingCardAction.Resolve(10000, 5, 1))
        assertEquals(YueLingCardPhase.FAILED, store.currentState().phase)
    }

    @Test
    fun `公历月越界落拒绝态`() {
        val store = YueLingCardStore()
        store.dispatch(YueLingCardAction.Resolve(2026, 13, 1))
        assertEquals(YueLingCardPhase.FAILED, store.currentState().phase)
    }

    @Test
    fun `观察者随解得变更被回调`() {
        val store = YueLingCardStore()
        var notified = 0
        store.registerObserver { notified++ }
        store.dispatch(YueLingCardAction.Resolve(2026, 3, 21))
        assertEquals(1, notified)
    }

    @Test
    fun `失败后重试回到加载态`() {
        val store = YueLingCardStore()
        store.dispatch(YueLingCardAction.Resolve(2026, 2, 30))
        store.dispatch(YueLingCardAction.Retry)
        assertEquals(YueLingCardPhase.LOADING, store.currentState().phase)
    }

    @Test
    fun `解得 2026-02-10 月令孟春 中气雨水`() {
        val store = YueLingCardStore()
        store.dispatch(YueLingCardAction.Resolve(2026, 2, 10))
        val state = store.currentState()
        assertEquals("孟春", state.lingLabel)
        assertEquals("雨水", state.zhongQi)
        assertEquals("立春", state.termName)
    }

    @Test
    fun `就绪态清空提示文案`() {
        val store = YueLingCardStore()
        store.dispatch(YueLingCardAction.Resolve(2026, 3, 21))
        assertEquals(null, store.currentState().message)
    }
}
