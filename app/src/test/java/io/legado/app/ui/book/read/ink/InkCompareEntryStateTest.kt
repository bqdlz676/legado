package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 对照阅读入口就绪态纯逻辑单测（patch218）：overlay 未建期间恒置灰，不预造第二书状态。
 */
class InkCompareEntryStateTest {

    @Test
    fun `overlay 未建入口不可进入`() {
        assertFalse(InkCompareEntryState.available)
        assertEquals("对照阅读", InkCompareEntryState.entryLabel)
    }

    @Test
    fun `说明文案与待补依赖清单非空`() {
        assertTrue(InkCompareEntryState.disabledCopy.isNotBlank())
        val pending = InkCompareEntryState.describePending()
        assertEquals(4, pending.size)
        pending.forEach { assertTrue(it.isNotBlank()) }
    }

    @Test
    fun `待补依赖清单覆盖通道宿主装配三类缺口`() {
        val pending = InkCompareEntryState.describePending()
        assertTrue(pending.any { it.contains("第二书") })
        assertTrue(pending.any { it.contains("overlay") })
        assertTrue(pending.any { it.contains("同步通道") })
        assertTrue(pending.any { it.contains("半屏") })
    }
}
