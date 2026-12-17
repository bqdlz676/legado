package io.legado.app.help.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.After
import org.junit.Test

/**
 * [ReadDrawGate] 阅读绘制抑制闸契约测试（切片-21 · 21-5）。
 *
 * 断言口径：
 * - 置位 → 抑制；成对解除 → 恢复；
 * - 重复置位 / 解除幂等，不叠加监听、不抛异常；
 * - 多宿主持牌互不摘错：一个宿主退后台不摘掉另一宿主的牌；
 * - 残留回调 listener 数 = 持牌集合清空即 0；无 Activity 引用残留（本闸只记字符串标识）。
 */
class ReadDrawGateTest {

    @After
    fun tearDown() {
        // 用例之间清牌，避免上一个用例的持牌污染下一个；生产口径仍是生命周期成对调用。
        ReadDrawGate.reset()
    }

    @Test
    fun `fresh gate does not suppress drawing`() {
        assertFalse(ReadDrawGate.isSuppressed)
        assertEquals(0, ReadDrawGate.holderCount())
    }

    @Test
    fun `suppress sets gate and paired release restores`() {
        ReadDrawGate.suppress("map-shell")
        assertTrue(ReadDrawGate.isSuppressed)
        assertEquals(1, ReadDrawGate.holderCount())

        ReadDrawGate.release("map-shell")
        assertFalse(ReadDrawGate.isSuppressed)
        assertEquals(0, ReadDrawGate.holderCount())
    }

    @Test
    fun `repeated suppress and release are idempotent`() {
        ReadDrawGate.suppress("globe")
        ReadDrawGate.suppress("globe")
        assertTrue(ReadDrawGate.isSuppressed)
        assertEquals(1, ReadDrawGate.holderCount())

        ReadDrawGate.release("globe")
        ReadDrawGate.release("globe")
        assertFalse(ReadDrawGate.isSuppressed)
        assertEquals(0, ReadDrawGate.holderCount())
    }

    @Test
    fun `multiple holders do not tear each other's card`() {
        ReadDrawGate.suppress("map-shell")
        ReadDrawGate.suppress("place-map")
        assertTrue(ReadDrawGate.isSuppressed)
        assertEquals(2, ReadDrawGate.holderCount())

        // 第一个宿主退后台：另一宿主仍在前台，抑制必须保持。
        ReadDrawGate.release("map-shell")
        assertTrue(ReadDrawGate.isSuppressed)
        assertEquals(1, ReadDrawGate.holderCount())

        // 最后一张牌摘掉才解除，阅读页切回首帧即恢复。
        ReadDrawGate.release("place-map")
        assertFalse(ReadDrawGate.isSuppressed)
        assertEquals(0, ReadDrawGate.holderCount())
    }

    @Test
    fun `release on empty holder set leaves gate restored without throwing`() {
        ReadDrawGate.release("place-map")
        assertFalse(ReadDrawGate.isSuppressed)
        assertEquals(0, ReadDrawGate.holderCount())
    }

    @Test
    fun `reset clears residual holders between test scenarios`() {
        ReadDrawGate.suppress("globe")
        ReadDrawGate.suppress("map-shell")
        assertEquals(2, ReadDrawGate.holderCount())

        ReadDrawGate.reset()
        assertFalse(ReadDrawGate.isSuppressed)
        assertEquals(0, ReadDrawGate.holderCount())
    }
}
