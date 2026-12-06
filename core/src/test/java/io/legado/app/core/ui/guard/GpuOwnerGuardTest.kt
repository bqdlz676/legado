package io.legado.app.core.ui.guard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [GpuOwnerGuard] 前台占用纯状态机单测（纯 JVM，不含真实 GL 调用）。
 *
 * 断言回源切片-21 §1.3/§1.4：地图前台期间占用成立、他者不得抢占；成对释放后恢复空闲；
 * 同主重复申请幂等不重复订阅；摘订后 listener 计数归零、无残留回调。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class GpuOwnerGuardTest {

    /** 记录占用翻转通知序列的测试双监听。 */
    private class CountingListener : GpuOwnerGuard.Listener {
        val calls = mutableListOf<Boolean>()
        override fun onOccupancyChanged(occupied: Boolean) {
            calls += occupied
        }
    }

    @Test
    fun `地图前台占用成立且阅读侧应抑制绘制`() {
        // 红点：占用标记未置位，阅读页在地图前台仍发起绘制，抢 GPU 线程。
        val guard = GpuOwnerGuard()
        assertTrue(guard.acquire("map"))
        assertTrue(guard.isOccupied())
        assertTrue(guard.shouldSuppressDraw())
        assertEquals("map", guard.currentOwner())
    }

    @Test
    fun `占用期间他者申请不得抢占`() {
        // 红点：后到者顶替属主，双引擎同时占前台抢 GPU。
        val guard = GpuOwnerGuard()
        guard.acquire("map")

        assertFalse(guard.acquire("reader"))
        assertTrue(guard.isOccupied())
        assertEquals("map", guard.currentOwner())
    }

    @Test
    fun `成对释放后回到空闲且重复释放不成立`() {
        // 红点：释放未清属主，切回阅读后绘制仍被抑制；或重复释放误报成功。
        val guard = GpuOwnerGuard()
        guard.acquire("map")

        assertTrue(guard.release("map"))
        assertFalse(guard.isOccupied())
        assertNull(guard.currentOwner())
        assertFalse(guard.shouldSuppressDraw())
        assertFalse(guard.release("map"))
    }

    @Test
    fun `释放他人占用不改变状态`() {
        // 红点：release 不核对属主，误把他人占用清掉。
        val guard = GpuOwnerGuard()
        guard.acquire("map")

        assertFalse(guard.release("reader"))
        assertTrue(guard.isOccupied())
        assertEquals("map", guard.currentOwner())
    }

    @Test
    fun `同主重复申请幂等且不重复通知`() {
        // 红点：重复 acquire 重复订阅 / 重复通知，残留回调计数虚高。
        val guard = GpuOwnerGuard()
        val listener = CountingListener()
        guard.addListener(listener)

        assertTrue(guard.acquire("map"))
        assertTrue(guard.acquire("map"))
        assertEquals(listOf(true), listener.calls)
        assertEquals(1, guard.listenerCount())
    }

    @Test
    fun `占用翻转通知成对触发摘订后无残留 listener`() {
        // 红点：release 不通知恢复；或摘订后 listener 残留，违反「残留回调 listener 数=0」。
        val guard = GpuOwnerGuard()
        val listener = CountingListener()
        guard.addListener(listener)

        guard.acquire("map")
        guard.release("map")
        assertEquals(listOf(true, false), listener.calls)

        guard.removeListener(listener)
        assertEquals(0, guard.listenerCount())
        // 摘订后再翻转，不再回调到已摘订监听。
        guard.acquire("map")
        guard.release("map")
        assertEquals(listOf(true, false), listener.calls)
    }

    @Test
    fun `空白属主标识视为非法申请`() {
        // 红点：空串属主落表，占用态无法配对释放。
        val guard = GpuOwnerGuard()
        assertFalse(guard.acquire(""))
        assertFalse(guard.isOccupied())
    }
}
