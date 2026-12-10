package io.legado.app.ui.main.bookshelf

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 竖排书名行数适配用例：每条「输入 → 期望」，供独立复核打勾（N-070）。
 */
class ShelfTitleFitTest {

    @Test
    fun `默认字号 72dp 预算可放三行`() {
        // 行高 24sp × 1.0 = 24dp；72 / 24 = 3
        assertEquals(3, ShelfTitleFit.maxVerticalLines(72f, 24f, 1f))
    }

    @Test
    fun `字体放大两倍只剩一行`() {
        // 行高 24sp × 2.0 = 48dp；72 / 48 = 1
        assertEquals(1, ShelfTitleFit.maxVerticalLines(72f, 24f, 2f))
    }

    @Test
    fun `退化入参不返回零行`() {
        assertEquals(1, ShelfTitleFit.maxVerticalLines(0f, 24f, 1f))
        assertEquals(1, ShelfTitleFit.maxVerticalLines(72f, 0f, 1f))
        assertEquals(1, ShelfTitleFit.maxVerticalLines(72f, 24f, 0f))
    }

    @Test
    fun `放得下就原文照排不加省略号`() {
        assertEquals(listOf("史", "传"), ShelfTitleFit.fitVertical(listOf("史", "传"), 3))
    }

    @Test
    fun `放不下时末位换省略号`() {
        assertEquals(listOf("史", "传", "春", "…"), ShelfTitleFit.fitVertical(listOf("史", "传", "春", "秋", "左"), 4))
    }

    @Test
    fun `原字列已带省略号时不出现两个省略号`() {
        // verticalTitle 的 5 字截断已给「…」，字体再放大到只剩 3 行时不应变成「春…」+「…」
        val sixty = listOf("春", "秋", "左", "传", "注", "…")
        assertEquals(listOf("春", "秋", "…"), ShelfTitleFit.fitVertical(sixty, 3))
    }

    @Test
    fun `单行上限时保留首字加省略号`() {
        assertEquals(listOf("春", "…"), ShelfTitleFit.fitVertical(listOf("春", "秋", "左"), 1))
        // 只有一个字时不需要省略号
        assertEquals(listOf("春"), ShelfTitleFit.fitVertical(listOf("春"), 1))
    }

    @Test
    fun `空字列原样返回`() {
        assertEquals(emptyList<String>(), ShelfTitleFit.fitVertical(emptyList(), 3))
    }
}
