package io.legado.app.ui.book.read.ink

import io.legado.app.help.config.ReaderInfoValues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * ink 壳六槽 `{剩余时长}` 上屏单测（离线 JVM，不触 Android / ReadTipConfig / ReadBook）。
 *
 * 借 [InkChromeSix.assemble] + [InkChromeSix.bindingsOf] 装配：六槽任意位置写
 * `{剩余时长}` 都由 [ReaderInfoValues.remain] 真值替换；空 remain 落空槽、不残留占位符。
 */
class InkChromeRemainTest {

    private fun values(remain: String = "") = ReaderInfoValues(
        bookName = "红楼梦",
        chapterTitle = "第一章 风起",
        time = "08:30",
        battery = 100,
        page = "3",
        totalPages = "12",
        readProgress = "25%",
        chapter = "1",
        totalChapters = "120",
        remain = remain,
    )

    @Test
    fun `页脚右槽剩余时长真上屏`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 0, headerLeftTemplate = null,
            headerMiddle = 0, headerMiddleTemplate = null,
            headerRight = 0, headerRightTemplate = null,
            footerLeft = 0, footerLeftTemplate = null,
            footerMiddle = 0, footerMiddleTemplate = null,
            footerRight = 0, footerRightTemplate = "{剩余时长}",
        )
        val slots = InkChromeSix.assemble(bindings, values(remain = "剩 3 分钟"))
        assertEquals("剩 3 分钟", slots.footerRight)
        assertTrue(slots.footerVisible)
        assertFalse(slots.headerVisible)
    }

    @Test
    fun `剩余时长与章节混排 空值时纯 remain 槽落空`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 0, headerLeftTemplate = "{剩余时长}",
            headerMiddle = 0, headerMiddleTemplate = null,
            headerRight = 0, headerRightTemplate = null,
            footerLeft = 0, footerLeftTemplate = null,
            footerMiddle = 0, footerMiddleTemplate = "{章节} {剩余时长}",
            footerRight = 0, footerRightTemplate = null,
        )
        val filled = InkChromeSix.assemble(bindings, values(remain = "剩 12 分钟"))
        assertEquals("第一章 风起 剩 12 分钟", filled.footerMiddle)
        assertEquals("剩 12 分钟", filled.headerLeft)
        assertTrue(filled.headerVisible)
        assertTrue(filled.footerVisible)

        val empty = InkChromeSix.assemble(bindings, values())
        // 纯 remain 槽：空值落空串，不残留 `{剩余时长}`。
        assertEquals("", empty.headerLeft)
        assertFalse(empty.headerVisible)
        // 混排槽：章节真值仍上屏，remain 空段不占字。
        assertEquals("第一章 风起", empty.footerMiddle)
        assertTrue(empty.footerVisible)
    }

    @Test
    fun `页眉槽同样可挂剩余时长`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 0, headerLeftTemplate = null,
            headerMiddle = 0, headerMiddleTemplate = "{剩余时长}",
            headerRight = 0, headerRightTemplate = null,
            footerLeft = 0, footerLeftTemplate = null,
            footerMiddle = 0, footerMiddleTemplate = null,
            footerRight = 0, footerRightTemplate = null,
        )
        val slots = InkChromeSix.assemble(bindings, values(remain = "剩 45 分钟"))
        assertEquals("剩 45 分钟", slots.headerMiddle)
        assertTrue(slots.headerVisible)
        assertFalse(slots.footerVisible)
    }

    @Test
    fun `多槽同时挂剩余时长 各自独立替换`() {
        val bindings = InkChromeSix.bindingsOf(
            headerLeft = 0, headerLeftTemplate = null,
            headerMiddle = 0, headerMiddleTemplate = null,
            headerRight = 0, headerRightTemplate = "{剩余时长}",
            footerLeft = 0, footerLeftTemplate = null,
            footerMiddle = 0, footerMiddleTemplate = null,
            footerRight = 0, footerRightTemplate = "{剩余时长}",
        )
        val slots = InkChromeSix.assemble(bindings, values(remain = "剩 7 分钟"))
        assertEquals("剩 7 分钟", slots.headerRight)
        assertEquals("剩 7 分钟", slots.footerRight)
        assertTrue(slots.headerVisible)
        assertTrue(slots.footerVisible)
    }
}
