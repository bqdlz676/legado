package io.legado.app.ui.book.read.ink

import io.legado.app.help.config.ReaderInfoTemplate
import io.legado.app.help.config.ReaderInfoValues
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 装配层电量真值单测（离线 JVM，不触 ReadBook / ReadTipConfig / Android）。
 *
 * 借 [InkChromeSix.renderTemplate] 渲染 `{电量}`：不可用（负数哨兵）落空串，不上屏假 0% / 假 100%；
 * 正值先夹取到 0..100 再渲染为 `nn%`。其余占位符分支不在本件覆盖。
 *
 * 边界口径（实读 `ReaderInfoTemplate.parse` 的 `BATTERY` 分支）：
 *  - `percent < 0`：不可达哨兵（-1 / -5 等任意负数）→ 空串；
 *  - `percent = 0`：下界原样上屏 `0%`，不被负数判定吞掉；
 *  - `percent = 100`：上界原样上屏 `100%`；
 *  - `percent > 100`：夹取到 100，上屏 `100%`；
 *  - 数据类 `ReaderInfoValues.battery` 为非空 `Int`，不存在可空入参；空串即不可用态的 null 等价落点。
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
    fun `电量 87 渲染为 87%`() {
        assertEquals("87%", InkChromeSix.renderTemplate(ReaderInfoTemplate.BATTERY, values(battery = 87)))
    }

    @Test
    fun `电量 0 与 100 上下界原样上屏 不落空不出假值`() {
        assertEquals("0%", InkChromeSix.renderTemplate(ReaderInfoTemplate.BATTERY, values(battery = 0)))
        assertEquals("100%", InkChromeSix.renderTemplate(ReaderInfoTemplate.BATTERY, values(battery = 100)))
    }

    @Test
    fun `电量超 100 夹取到 100 不放出 101 或 150`() {
        assertEquals("100%", InkChromeSix.renderTemplate(ReaderInfoTemplate.BATTERY, values(battery = 101)))
        assertEquals("100%", InkChromeSix.renderTemplate(ReaderInfoTemplate.BATTERY, values(battery = 150)))
    }

    @Test
    fun `电量其它负数 -5 落空串 与 -1 哨兵同一不可用分支`() {
        assertEquals("", InkChromeSix.renderTemplate(ReaderInfoTemplate.BATTERY, values(battery = -5)))
    }
}
