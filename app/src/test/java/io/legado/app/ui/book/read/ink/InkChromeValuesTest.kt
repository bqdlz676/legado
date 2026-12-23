package io.legado.app.ui.book.read.ink

import io.legado.app.help.config.ReaderInfoTemplate
import io.legado.app.help.config.ReaderInfoValues
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 装配层电量真值单测（离线 JVM，不触 ReadBook / ReadTipConfig / Android）。
 *
 * 借 [InkChromeSix.renderTemplate] 渲染 `{电量}`：不可用（-1）落空串，不上屏假 0% / 假 100%；
 * 正常百分比渲染为 `nn%`。其余占位符分支不在本件覆盖。
 */
class InkChromeValuesTest {

    private fun values(battery: Int) = ReaderInfoValues(
        bookName = "红楼梦",
        chapterTitle = "第一章 风起",
        time = "08:30",
        battery = battery,
        page = "3",
        totalPages = "12",
        readProgress = "25%",
        chapter = "1",
        totalChapters = "120",
    )

    @Test
    fun `电量不可用 -1 时 {电量} 落空串 不显示 -1 或 0`() {
        assertEquals("", InkChromeSix.renderTemplate(ReaderInfoTemplate.BATTERY, values(battery = -1)))
    }

    @Test
    fun `电量 87 渲染为 87pct`() {
        assertEquals("87%", InkChromeSix.renderTemplate(ReaderInfoTemplate.BATTERY, values(battery = 87)))
    }
}
