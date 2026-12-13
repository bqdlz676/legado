package io.legado.app.ui.main.bookshelf

import io.legado.app.core.host.bookseal.BooksealRole
import io.legado.app.core.host.bookseal.BooksealStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 藏书印桥接行为单测：经 [BooksealBridge] 对 core 藏书印状态机做断言。
 * 断言对象为印面 / 锚点 / 阶段枚举 / 处置标记 / 计数，数值按 core 实现真实输出手算得出，
 * 改坏行为即变红，不做子串放宽。纯 JVM：仅 org.junit，无 Android / Compose / Room。
 */
class BooksealBridgeTest {

    private fun bridge() = BooksealBridge()

    @Test
    fun `initial snapshot empty with no impression`() {
        val bridge = bridge()
        assertEquals(BooksealStage.Empty, bridge.stage())
        assertNull(bridge.snapshot().impression)
        assertEquals(0, bridge.stats().eventTotal)
    }

    @Test
    fun `setSize clamps and repeats deterministically`() {
        val bridge = bridge()
        bridge.setSize(4f)
        val first = bridge.snapshot()
        assertEquals(8f, first.impression!!.sizeMm, 0f)
        assertEquals(1, bridge.stats().clampedCount)
        assertEquals(BooksealRole.CLAMPED, bridge.lastMark())

        // 同一输入两次产出一致结果：再推同值，印面 / 锚点快照不变。
        bridge.setSize(4f)
        val second = bridge.snapshot()
        assertEquals(first.impression, second.impression)
        assertEquals(first.anchor, second.anchor)
    }

    @Test
    fun `invalid ink falls back to cinnabar through bridge`() {
        val bridge = bridge()
        // 印面由尺寸事件建立；只报泥色不会凭空建印面（旧写法会 NPE），故先给合法尺寸再报非法泥色。
        bridge.setSize(16f)
        bridge.setInk("石黄")
        assertEquals("朱砂", bridge.snapshot().impression!!.inkKind)
        assertEquals(1, bridge.stats().invalidCount)
        assertEquals(BooksealRole.INVALID, bridge.lastMark())
    }

    @Test
    fun `valid ink lands on impression`() {
        val bridge = bridge()
        bridge.setInk("花青")
        bridge.setSize(16f)
        bridge.stamp()
        assertEquals("花青", bridge.snapshot().impression!!.inkKind)
        assertEquals(BooksealStage.Ready, bridge.stage())
    }

    @Test
    fun `stamp without size rejected and keeps empty`() {
        val bridge = bridge()
        bridge.stamp()
        assertEquals(1, bridge.stats().rejectedCount)
        assertEquals(BooksealRole.REJECTED, bridge.lastMark())
        assertNull(bridge.snapshot().impression)
        assertEquals(BooksealStage.Empty, bridge.stage())
    }

    @Test
    fun `ink before size out of order still lands`() {
        // 乱序不崩：先报泥色、后设尺寸、再落印，泥色仍落到印面。
        val bridge = bridge()
        bridge.setInk("墨")
        bridge.setSize(16f)
        bridge.stamp()
        assertNotNull(bridge.snapshot().impression)
        assertEquals("墨", bridge.snapshot().impression!!.inkKind)
        assertEquals(1, bridge.stats().stampedCount)
    }

    @Test
    fun `non finite size fails with rejected mark and no nan snapshot`() {
        val bridge = bridge()
        bridge.setSize(Float.NaN)
        assertEquals(BooksealStage.Failed, bridge.stage())
        assertNull(bridge.snapshot().impression)
        assertTrue(bridge.stats().rejectedCount >= 1)
    }

    @Test
    fun `reset clears impression but keeps event total`() {
        val bridge = bridge()
        bridge.setSize(16f)
        bridge.setInk("墨")
        bridge.stamp()
        bridge.reset()
        assertNull(bridge.snapshot().impression)
        assertEquals(BooksealStage.Empty, bridge.stage())
        // setSize/setInk/stamp/reset 各计一次 dispatch = 4。
        assertEquals(4, bridge.stats().eventTotal)
    }
}
