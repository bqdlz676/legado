package io.legado.app.ui.main.bookshelf

import io.legado.app.core.host.bookseal.BooksealRole
import io.legado.app.core.host.bookseal.BooksealStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 藏书印半屏读数桥接单测：驱动 [BooksealBridge]，断言 [BooksealSheet] 只读回显的那几项
 * （阶段 / 印面 mm / 泥色 / 最近处置标记 / 计数）。规则仍归 core Host，本件只走桥的公开方法，
 * 不在测试里重算钳制 / 残缺 / 回落判据。纯 JVM：仅 org.junit，无 Android / Compose / Room。
 */
class BooksealSheetBridgeTest {

    private fun bridge() = BooksealBridge()

    @Test
    fun `stamp without size rejected and sheet reads empty impression`() {
        val bridge = bridge()

        // 未设尺寸直接落印：core 拒入；半屏回读仍为空印面、Empty 阶段、REJECTED 标记。
        bridge.stamp()

        assertNull(bridge.snapshot().impression)
        assertEquals(BooksealStage.Empty, bridge.stage())
        assertEquals(BooksealRole.REJECTED, bridge.lastMark())
        assertEquals(1, bridge.stats().rejectedCount)
    }

    @Test
    fun `reset returns sheet to empty state while cumulative totals stay`() {
        val bridge = bridge()
        bridge.setSize(16f)
        bridge.setInk("花青")
        bridge.stamp()
        assertNotNull(bridge.snapshot().impression)

        bridge.reset()

        // 复位后印面清空、回 Empty；累计事件总数不清零（reset 自身也计一次 dispatch）。
        assertNull(bridge.snapshot().impression)
        assertEquals(BooksealStage.Empty, bridge.stage())
        assertEquals(BooksealRole.PLAIN, bridge.lastMark())
        assertEquals(4, bridge.stats().eventTotal)
    }

    @Test
    fun `invalid ink falls back to cinnabar on sheet readout`() {
        val bridge = bridge()
        bridge.setSize(16f)

        // 白名单外泥色：回落朱砂并计 invalid；半屏泥色读数显示朱砂。
        bridge.setInk("石黄")

        assertEquals("朱砂", bridge.snapshot().impression!!.inkKind)
        assertEquals(1, bridge.stats().invalidCount)
        assertEquals(BooksealRole.INVALID, bridge.lastMark())
    }
}
