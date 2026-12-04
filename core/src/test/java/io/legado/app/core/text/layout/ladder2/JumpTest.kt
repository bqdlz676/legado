package io.legado.app.core.text.layout.ladder2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 检级跳单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖⑨depth 差 >1 标 skipped 并带前后序号与 depth；层级回退多级不报；空序列标 empty。
 */
class JumpTest {

    @Test
    fun `后进层级深超一级标 skipped 并带前后序号与 depth`() {
        // 改坏：跳级未记录，或前后序号 / depth 错位，即红。
        val report = JumpReport.jump(listOf(1, 3, 2))
        assertFalse(report.empty)
        assertEquals(1, report.skips.size)

        val skip = report.skips.first()
        assertEquals(0, skip.prevIndex)
        assertEquals(1, skip.prevDepth)
        assertEquals(1, skip.currIndex)
        assertEquals(3, skip.currDepth)
    }

    @Test
    fun `层级回退多级不报跳级`() {
        // 改坏：换章回退被误判跳级，即红。
        val report = JumpReport.jump(listOf(3, 2, 1, 2))
        assertTrue(report.skips.isEmpty())
        assertFalse(report.empty)
    }

    @Test
    fun `空序列标 empty`() {
        // 改坏：空序列未标 empty，即红。
        val report = JumpReport.jump(emptyList())
        assertTrue(report.empty)
        assertTrue(report.skips.isEmpty())
    }
}
