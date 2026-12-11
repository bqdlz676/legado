package io.legado.app.ui.book.read.ink

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 章内页码 / 进度 / 剩余时长纯计算单测（H03、H02 时长段）。
 */
class InkPageProgressCoreTest {

    @Test
    fun `剩余字数按当前页之后求和空清单与越界回落零`() {
        assertEquals(0, InkPageProgressCore.remainingChars(emptyList(), 0))
        assertEquals(0, InkPageProgressCore.remainingChars(listOf(100), 0))
        assertEquals(300, InkPageProgressCore.remainingChars(listOf(100, 120, 180), 0))
        assertEquals(180, InkPageProgressCore.remainingChars(listOf(100, 120, 180), 1))
        assertEquals(0, InkPageProgressCore.remainingChars(listOf(100, 120, 180), 5))
    }

    @Test
    fun `剩余分钟向上取整无剩余落零`() {
        assertEquals(0, InkPageProgressCore.remainMinutes(0))
        assertEquals(0, InkPageProgressCore.remainMinutes(-10))
        assertEquals(1, InkPageProgressCore.remainMinutes(1))
        assertEquals(1, InkPageProgressCore.remainMinutes(399))
        // 向上取整口径同 core ProgressAnnouncer.kt:77 `(n + speed - 1) / speed`：
        // 整分钟边界不再多加一分钟，400 字 / 400 字每分 = 1 分钟；401 字才进 2 分钟。
        assertEquals(1, InkPageProgressCore.remainMinutes(400))
        assertEquals(2, InkPageProgressCore.remainMinutes(401))
    }

    @Test
    fun `章内进度百分比无章单页多页首末`() {
        assertEquals(0, InkPageProgressCore.percent(0, 0))
        assertEquals(100, InkPageProgressCore.percent(0, 1))
        assertEquals(0, InkPageProgressCore.percent(0, 4))
        assertEquals(100, InkPageProgressCore.percent(3, 4))
        assertEquals(33, InkPageProgressCore.percent(1, 4))
        assertEquals(100, InkPageProgressCore.percent(9, 4))
    }

    @Test
    fun `1 基页码夹取`() {
        assertEquals(0, InkPageProgressCore.pageNumber1(0, 0))
        assertEquals(1, InkPageProgressCore.pageNumber1(0, 5))
        assertEquals(5, InkPageProgressCore.pageNumber1(4, 5))
        assertEquals(5, InkPageProgressCore.pageNumber1(9, 5))
    }
}
