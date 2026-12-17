package io.legado.app.ui.book.read.ink.scroll

import io.legado.app.core.host.readingscrinium.ReadingscriniumStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 卷轴模式会话纯逻辑单测：翻转 / 持久化回调 / 内核匣位事件翻译，不起 Application 进程。
 */
class ScrollModeSessionTest {

    @Test
    fun `缺省关闭进卷轴后开启并回调持久化`() {
        val persisted = mutableListOf<Boolean>()
        val session = ScrollModeSession(initialEnabled = false) { persisted.add(it) }

        assertFalse(session.isEnabled)

        session.enterScroll(columnCount = 10)
        assertTrue(session.isEnabled)
        assertEquals(listOf(true), persisted)
        assertTrue(session.stage != ReadingscriniumStage.Empty)
        assertTrue(session.extraction in 0f..1f)
    }

    @Test
    fun `翻转进卷轴再翻回竖排复位内核匣位`() {
        val persisted = mutableListOf<Boolean>()
        val session = ScrollModeSession(initialEnabled = false, onPersist = { persisted.add(it) })

        assertTrue(session.toggle(columnCount = 12))
        assertTrue(session.isEnabled)

        assertFalse(session.toggle(columnCount = 12))
        assertFalse(session.isEnabled)
        assertEquals(listOf(true, false), persisted)
        // Reset 后内核回落空态。
        assertEquals(ReadingscriniumStage.Empty, session.stage)
        assertFalse(session.squeezed)
    }

    @Test
    fun `卷内列数超阈值上报内核挤压标记`() {
        val session = ScrollModeSession(initialEnabled = false) {}

        session.enterScroll(columnCount = 5)
        assertFalse(session.squeezed)

        session.exitScroll()
        session.enterScroll(columnCount = 100)
        assertTrue(session.squeezed)
    }

    @Test
    fun `进程重建恢复开启态直接落卷轴`() {
        val session = ScrollModeSession(initialEnabled = true) {}
        assertTrue(session.isEnabled)
    }
}
