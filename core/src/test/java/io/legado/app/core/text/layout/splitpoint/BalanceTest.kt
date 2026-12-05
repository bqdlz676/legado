package io.legado.app.core.text.layout.splitpoint

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 均分质量校对单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑩balance 给各份字数与极差、超上限标 uneven、任一份为 0 标 emptyPiece、
 * 单份标 single。每条用例标注「改坏哪条生产规则会让它红」。
 */
class BalanceTest {

    @Test
    fun `校对给出各份字数极差与极差比例`() {
        // 改坏：极差 / 最大最小份 / 比例算错，即红。
        val report = Balance.balance(listOf(30, 50, 40))
        assertEquals(listOf(30, 50, 40), report.pieceChars)
        assertEquals(50, report.maxChars)
        assertEquals(30, report.minChars)
        assertEquals(20, report.spread)
        assertEquals(0.4, report.spreadRatio, 1e-9)
        assertFalse(report.uneven)
        assertFalse(report.emptyPiece)
        assertFalse(report.single)
    }

    @Test
    fun `极差比例超上限标 uneven`() {
        // 改坏：超上限漏标 uneven，或上限不可注入，即红。
        val report = Balance.balance(listOf(10, 100), unevenLimit = 0.5)
        assertTrue(report.uneven)
        assertEquals(0.9, report.spreadRatio, 1e-9)
        assertFalse(report.emptyPiece)
        assertFalse(report.single)
    }

    @Test
    fun `任一份字数为 0 标 emptyPiece`() {
        // 改坏：空份漏标 emptyPiece，即红。
        val report = Balance.balance(listOf(0, 40))
        assertTrue(report.emptyPiece)
        assertEquals(0, report.minChars)
        // 极差 40 / 最大 40 = 1.0 > 0.5，按 KDoc 口径同时标 uneven。
        assertTrue(report.uneven)
    }

    @Test
    fun `单份标 single`() {
        // 改坏：单份漏标 single，即红。
        val report = Balance.balance(listOf(100))
        assertTrue(report.single)
        assertEquals(0, report.spread)
        assertEquals(0.0, report.spreadRatio, 1e-9)
    }

    @Test
    fun `空输入兜底全零无标记`() {
        // 改坏：空输入抛错或误标标记，即红。
        val report = Balance.balance(emptyList())
        assertEquals(Balance.BalanceReport.EMPTY, report)
        assertFalse(report.uneven)
        assertFalse(report.emptyPiece)
        assertFalse(report.single)
    }
}
