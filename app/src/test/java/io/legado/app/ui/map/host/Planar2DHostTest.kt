package io.legado.app.ui.map.host

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-231 [PlanarStore] 单测：绢帛空图 / 骨架瓦片 / 保留上一帧三态兜底。
 */
class Planar2DHostTest {

    private val changan = LatLng2(34.2, 108.9)
    private val markerA = Marker("m1", "长安", changan)

    @Test
    fun `初始为空数据阶段 markers 为空`() {
        val store = PlanarStore()
        assertEquals(PlanarPhase.EMPTY, store.currentPhase)
        assertTrue(store.state.markers.isEmpty())
        assertTrue(store.isEmpty())
    }

    @Test
    fun `空态提示文案为绢帛空图`() {
        assertTrue(PLANAR_EMPTY_HINT.contains("空图"))
        assertTrue(PLANAR_EMPTY_HINT.isNotBlank())
    }

    @Test
    fun `Load 进入加载阶段`() {
        val store = PlanarStore()
        store.dispatch(PlanarAction.Load(changan, 5f))
        assertEquals(PlanarPhase.LOADING, store.currentPhase)
        assertTrue(store.isLoading())
        assertNull(store.failureReason)
    }

    @Test
    fun `LoadSucceeded 回写标记集合并进入就绪阶段`() {
        val store = PlanarStore()
        store.dispatch(PlanarAction.Load(changan, 5f))
        store.dispatch(PlanarAction.LoadSucceeded(listOf(markerA)))
        assertEquals(PlanarPhase.READY, store.currentPhase)
        assertEquals(listOf(markerA), store.state.markers)
    }

    @Test
    fun `成功帧被记入 lastGoodFrame`() {
        val store = PlanarStore()
        store.dispatch(PlanarAction.Load(changan, 5f))
        store.dispatch(PlanarAction.LoadSucceeded(listOf(markerA)))
        assertEquals(store.state, store.lastGoodFrame)
    }

    @Test
    fun `LoadFailed 进入失败阶段并登记原因`() {
        val store = PlanarStore()
        store.dispatch(PlanarAction.Load(changan, 5f))
        store.dispatch(PlanarAction.LoadFailed("瓦片源超时"))
        assertEquals(PlanarPhase.FAILED, store.currentPhase)
        assertEquals("瓦片源超时", store.failureReason)
        assertTrue(store.isFailed())
    }

    @Test
    fun `失败时保留上一帧 markers 不回写`() {
        val store = PlanarStore()
        store.dispatch(PlanarAction.Load(changan, 5f))
        store.dispatch(PlanarAction.LoadSucceeded(listOf(markerA)))
        store.dispatch(PlanarAction.Load(LatLng2(39.9, 116.4), 7f))
        store.dispatch(PlanarAction.LoadFailed("瓦片源超时"))
        assertEquals(listOf(markerA), store.state.markers)
    }

    @Test
    fun `失败后 lastGoodFrame 仍为上一就绪帧`() {
        val store = PlanarStore()
        store.dispatch(PlanarAction.Load(changan, 5f))
        store.dispatch(PlanarAction.LoadSucceeded(listOf(markerA)))
        val good = store.lastGoodFrame
        store.dispatch(PlanarAction.LoadFailed("瓦片源超时"))
        assertEquals(good, store.lastGoodFrame)
    }

    @Test
    fun `Retry 回到加载阶段并清空失败原因`() {
        val store = PlanarStore()
        store.dispatch(PlanarAction.LoadFailed("瓦片源超时"))
        store.dispatch(PlanarAction.Retry)
        assertEquals(PlanarPhase.LOADING, store.currentPhase)
        assertNull(store.failureReason)
    }

    @Test
    fun `ClearPlace 回到空数据阶段并清空上一帧`() {
        val store = PlanarStore()
        store.dispatch(PlanarAction.Load(changan, 5f))
        store.dispatch(PlanarAction.LoadSucceeded(listOf(markerA)))
        store.dispatch(PlanarAction.ClearPlace)
        assertEquals(PlanarPhase.EMPTY, store.currentPhase)
        assertNull(store.lastGoodFrame)
        assertTrue(store.state.markers.isEmpty())
    }

    @Test
    fun `成功帧保留中心坐标与缩放`() {
        val store = PlanarStore()
        store.dispatch(PlanarAction.Load(changan, 5f))
        store.dispatch(PlanarAction.LoadSucceeded(emptyList()))
        assertEquals(changan, store.state.center)
        assertEquals(5f, store.state.zoom, 0.0001f)
    }

    @Test
    fun `失败角标文案非空`() {
        assertTrue(PLANAR_FAILED_BADGE.isNotBlank())
        assertTrue(PLANAR_FAILED_BADGE.contains("失败"))
    }

    @Test
    fun `三态谓词互斥 空态非加载非失败`() {
        val store = PlanarStore()
        assertTrue(store.isEmpty())
        assertFalse(store.isLoading())
        assertFalse(store.isFailed())
    }

    @Test
    fun `连续两次失败仍保留最早就绪帧`() {
        val store = PlanarStore()
        store.dispatch(PlanarAction.Load(changan, 5f))
        store.dispatch(PlanarAction.LoadSucceeded(listOf(markerA)))
        val good = store.lastGoodFrame
        store.dispatch(PlanarAction.LoadFailed("第一次失败"))
        store.dispatch(PlanarAction.LoadFailed("第二次失败"))
        assertEquals(good, store.lastGoodFrame)
        assertEquals(listOf(markerA), store.state.markers)
    }

    @Test
    fun `加载阶段标记集合为空 骨架瓦片态无旧标记混入`() {
        val store = PlanarStore()
        store.dispatch(PlanarAction.Load(changan, 5f))
        assertTrue(store.state.markers.isEmpty())
    }
}
