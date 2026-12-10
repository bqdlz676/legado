package io.legado.app.ui.map.host

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-236 [EraSliderStore] 单测：防抖 ≥80ms、拖动不重建 marker 集合、三态兜底。
 * 时钟由注入 lambda 提供，纯 JVM 不读系统时钟。
 */
class EraSliderHostTest {

    private fun storeWithClock(now: () -> Long) = EraSliderStore(
        clock = now,
        markerIds = listOf("m1", "m2", "m3", "m4", "m5"),
    )

    @Test
    fun `初始为无数据态 朝代与标注均空`() {
        val store = storeWithClock { 0L }
        val state = store.currentState()
        assertEquals(EraPhase.EMPTY, state.phase)
        assertEquals(0, state.year)
        assertEquals("", state.dynasty)
        assertEquals(0, state.visibleMarks)
        assertTrue(state.message!!.isNotBlank())
    }

    @Test
    fun `发起装载进入加载态`() {
        val store = storeWithClock { 0L }
        store.dispatch(EraSliderAction.Load)
        assertEquals(EraPhase.LOADING, store.currentState().phase)
    }

    @Test
    fun `装载成功回写朝代名与可见标注数`() {
        val store = storeWithClock { 0L }
        store.dispatch(EraSliderAction.Load)
        store.dispatch(EraSliderAction.LoadReady("唐", 12))
        val state = store.currentState()
        assertEquals(EraPhase.READY, state.phase)
        assertEquals("唐", state.dynasty)
        assertEquals(12, state.visibleMarks)
        assertEquals(null, state.message)
    }

    @Test
    fun `装载失败落失败态 原因原样登记`() {
        val store = storeWithClock { 0L }
        store.dispatch(EraSliderAction.LoadFailed("朝代表读取失败"))
        assertEquals(EraPhase.FAILED, store.currentState().phase)
        assertEquals("朝代表读取失败", store.currentState().message)
    }

    @Test
    fun `防抖窗口内拖动只置拖动标记 不提交年份`() {
        var now = 0L
        val store = storeWithClock { now }
        store.dispatch(EraSliderAction.DragTo(618))
        now = 30L
        store.dispatch(EraSliderAction.DragTo(907))
        val state = store.currentState()
        assertTrue(state.dragging)
        assertEquals(618, state.year)
    }

    @Test
    fun `出防抖窗口后拖动提交年份`() {
        var now = 0L
        val store = storeWithClock { now }
        store.dispatch(EraSliderAction.DragTo(618))
        now = 80L
        store.dispatch(EraSliderAction.DragTo(907))
        assertEquals(907, store.currentState().year)
    }

    @Test
    fun `Commit 落地年份并清除拖动标记`() {
        val store = storeWithClock { 0L }
        store.dispatch(EraSliderAction.DragTo(1127))
        store.dispatch(EraSliderAction.Commit(1127))
        val state = store.currentState()
        assertFalse(state.dragging)
        assertEquals(1127, state.year)
    }

    @Test
    fun `装载成功不清空当前定位年`() {
        val store = storeWithClock { 0L }
        store.dispatch(EraSliderAction.DragTo(1644))
        store.dispatch(EraSliderAction.LoadReady("清", 9))
        assertEquals(1644, store.currentState().year)
    }

    @Test
    fun `marker 集合条目数构造后恒定`() {
        val store = storeWithClock { 0L }
        assertEquals(5, store.markerCount())
        store.dispatch(EraSliderAction.DragTo(220))
        store.dispatch(EraSliderAction.DragTo(280))
        assertEquals(5, store.markerCount())
    }

    @Test
    fun `防抖边界 79ms 不放行 80ms 放行 81ms 放行`() {
        assertFalse(EraSliderDebounce.shouldDispatch(0L, 79L))
        assertTrue(EraSliderDebounce.shouldDispatch(0L, 80L))
        assertTrue(EraSliderDebounce.shouldDispatch(0L, 81L))
    }

    @Test
    fun `无数据态提示文案非空`() {
        val store = storeWithClock { 0L }
        assertTrue(store.currentState().message!!.isNotBlank())
    }

    @Test
    fun `失败态保留上一帧定位年`() {
        val store = storeWithClock { 0L }
        store.dispatch(EraSliderAction.DragTo(1368))
        store.dispatch(EraSliderAction.LoadFailed("坐标包缺失"))
        assertEquals(1368, store.currentState().year)
    }

    @Test
    fun `观察者随动作变更被回调`() {
        val store = storeWithClock { 0L }
        var notified = 0
        store.registerObserver { notified++ }
        store.dispatch(EraSliderAction.Load)
        store.dispatch(EraSliderAction.LoadReady("汉", 7))
        assertEquals(2, notified)
    }

    @Test
    fun `Release 登记释放副作用并回到空态`() {
        val store = storeWithClock { 0L }
        store.dispatch(EraSliderAction.LoadReady("汉", 7))
        store.dispatch(EraSliderAction.Release)
        assertEquals(EraPhase.EMPTY, store.currentState().phase)
        assertEquals(listOf("release-era-slider"), store.recordedSideEffects())
    }

    @Test
    fun `拖动全程不重建 marker 集合 集合大小前后一致`() {
        val store = storeWithClock { 0L }
        val before = store.markerCount()
        repeat(3) { store.dispatch(EraSliderAction.DragTo(1000 + it)) }
        store.dispatch(EraSliderAction.Commit(1002))
        assertEquals(before, store.markerCount())
    }
}
