package io.legado.app.ui.map.host

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-234 [SkyStore] 单测：三态兜底 + 动作收口 + 副作用登记。
 * 纯 JVM：不引 Android 类型，不跑时钟。
 */
class SkyHostTest {

    @Test
    fun `初始为无数据态 星数为 0 提示非空`() {
        val store = SkyStore()
        val state = store.currentState()
        assertEquals(SkyPhase.EMPTY, state.phase)
        assertEquals(0, state.visibleStars)
        assertNotNull(state.message)
        assertTrue(state.message!!.isNotBlank())
    }

    @Test
    fun `无数据态保留等距网格兜底`() {
        val store = SkyStore()
        assertTrue(store.currentState().showGrid)
    }

    @Test
    fun `Focus 回写赤经赤纬与视场角`() {
        val store = SkyStore()
        store.dispatch(SkyHostAction.Focus(120.5f, -20.25f, 45f))
        val state = store.currentState()
        assertEquals(120.5f, state.ra, 0.0001f)
        assertEquals(-20.25f, state.dec, 0.0001f)
        assertEquals(45f, state.fov, 0.0001f)
    }

    @Test
    fun `发起装载进入加载态 文案标注稀疏取 1/8 星`() {
        val store = SkyStore()
        store.dispatch(SkyHostAction.LoadCatalog)
        val state = store.currentState()
        assertEquals(SkyPhase.LOADING, state.phase)
        assertTrue(state.message!!.contains("1/8"))
    }

    @Test
    fun `装载成功回写可见星数`() {
        val store = SkyStore()
        store.dispatch(SkyHostAction.LoadCatalog)
        store.dispatch(SkyHostAction.CatalogReady(128))
        val state = store.currentState()
        assertEquals(SkyPhase.READY, state.phase)
        assertEquals(128, state.visibleStars)
    }

    @Test
    fun `装载成功清空提示文案`() {
        val store = SkyStore()
        store.dispatch(SkyHostAction.LoadCatalog)
        store.dispatch(SkyHostAction.CatalogReady(128))
        assertEquals(null, store.currentState().message)
    }

    @Test
    fun `装载失败落失败态 原因原样登记`() {
        val store = SkyStore()
        store.dispatch(SkyHostAction.CatalogFailed("星表读取超时"))
        val state = store.currentState()
        assertEquals(SkyPhase.FAILED, state.phase)
        assertEquals("星表读取超时", state.message)
    }

    @Test
    fun `失败态仍保留网格兜底 禁空白`() {
        val store = SkyStore()
        store.dispatch(SkyHostAction.CatalogFailed("星表读取超时"))
        assertTrue(store.currentState().showGrid)
    }

    @Test
    fun `Release 登记 GPU 释放副作用并回到空态`() {
        val store = SkyStore()
        store.dispatch(SkyHostAction.CatalogReady(64))
        store.dispatch(SkyHostAction.Release)
        assertEquals(SkyPhase.EMPTY, store.currentState().phase)
        assertEquals(listOf("release-sky-gpu"), store.recordedSideEffects())
    }

    @Test
    fun `观察者随状态变更被回调`() {
        val store = SkyStore()
        var notified = 0
        store.registerObserver { notified++ }
        store.dispatch(SkyHostAction.LoadCatalog)
        store.dispatch(SkyHostAction.CatalogReady(32))
        assertEquals(2, notified)
    }

    @Test
    fun `空态默认视场角为 60 度`() {
        assertEquals(SkyState.DEFAULT_FOV, SkyState.empty().fov, 0.0001f)
    }

    @Test
    fun `失败后 Focus 仍可更新坐标`() {
        val store = SkyStore()
        store.dispatch(SkyHostAction.CatalogFailed("星表读取超时"))
        store.dispatch(SkyHostAction.Focus(30f, 10f, 50f))
        val state = store.currentState()
        assertEquals(30f, state.ra, 0.0001f)
        assertEquals(10f, state.dec, 0.0001f)
        assertEquals(50f, state.fov, 0.0001f)
    }

    @Test
    fun `加载态保留上一帧星数不提前回写`() {
        val store = SkyStore()
        store.dispatch(SkyHostAction.CatalogReady(64))
        store.dispatch(SkyHostAction.LoadCatalog)
        assertEquals(64, store.currentState().visibleStars)
    }

    @Test
    fun `三态判定方法与阶段一致`() {
        val emptyStore = SkyStore()
        assertTrue(emptyStore.isEmpty())
        assertFalse(emptyStore.isLoading())
        assertFalse(emptyStore.isFailed())

        val failStore = SkyStore()
        failStore.dispatch(SkyHostAction.CatalogFailed("x"))
        assertTrue(failStore.isFailed())
    }

    @Test
    fun `失败原因非空才登记`() {
        val store = SkyStore()
        store.dispatch(SkyHostAction.CatalogFailed("星表目录损坏"))
        assertNotNull(store.currentState().message)
        assertTrue(store.currentState().message!!.isNotBlank())
    }
}
