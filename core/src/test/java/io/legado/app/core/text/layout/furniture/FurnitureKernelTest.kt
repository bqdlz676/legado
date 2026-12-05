package io.legado.app.core.text.layout.furniture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书眉 / 书眉线 / 页码 / 对开镜像 / 统计内核单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单①–⑪：书眉线与版心等宽、偏移不足标 tightFit 并给最小偏移、外侧落位在
 * 版心外缘、超宽缩字号标 shrunk、中文数字（一 / 十一 / 一百零一）、阿拉伯格式、
 * 奇偶页外侧左右互换、竖排上下换左右、无书眉不占位、镜像两次还原、统计与输入一致；
 * 附居中落位、内侧落位、中文十 / 二十一 / 一千零一三条边界用例。
 * 夹具页面 720×1000，版心 x=60 y=160 宽 600 高 680；字宽按等宽模型 字数×字号。
 */
class FurnitureKernelTest {

    private companion object {
        const val EPS = 1e-3f
        const val PAGE_W = 720f
        const val PAGE_H = 1000f
        const val CORE_X = 60f
        const val CORE_Y = 160f
        const val CORE_W = 600f
        const val CORE_H = 680f

        val pageRect = FurnitureRect(0f, 0f, PAGE_W, PAGE_H)
        val core = FurnitureRect(CORE_X, CORE_Y, CORE_W, CORE_H)
        val footerBand = FurnitureRect(CORE_X, 880f, CORE_W, 60f)

        /** 等宽字宽模型：字数 × 字号；本件不绑真字体。 */
        val measure: (String, Float) -> Float = { text, size -> text.length * size }
    }

    @Test
    fun `①书眉线与版心等宽且左沿对齐`() {
        val line = HeaderLine.solve(
            core = core,
            requestedOffset = 24f,
            thickness = 2f,
            headerBandHeight = 120f,
            headerTextHeight = 40f,
            gap = 10f,
        )

        assertEquals(CORE_W, line.rect.width, EPS)
        assertEquals(CORE_X, line.rect.x, EPS)
        assertFalse(line.tightFit)
    }

    @Test
    fun `②偏移不足标 tightFit 并给可用最小偏移`() {
        // 天头 120 − 文字 40 − 间隙 10 − 线粗 2 = 最小偏移 68；请求 80 装不下。
        val line = HeaderLine.solve(
            core = core,
            requestedOffset = 80f,
            thickness = 2f,
            headerBandHeight = 120f,
            headerTextHeight = 40f,
            gap = 10f,
        )

        assertTrue(line.tightFit)
        assertEquals(68f, line.minOffset, EPS)
        assertTrue(line.minOffset >= 0f)
        assertEquals(CORE_Y - 68f - 2f, line.rect.y, EPS)
    }

    @Test
    fun `③页码外侧落位在版心外缘`() {
        val pn = PageNumberFactory.place(
            page = 5,
            style = NumberStyle.ARABIC,
            wrap = null,
            footer = footerBand,
            align = FurnitureAlign.OUTER,
            side = PageSide.ODD,
            fontSize = 18f,
            minFontSize = 10f,
            measure = measure,
        )

        assertEquals(footerBand.right, pn.rect.right, EPS)
    }

    @Test
    fun `④页码超宽缩字号并标 shrunk`() {
        val narrow = FurnitureRect(CORE_X, 880f, 60f, 60f)
        val pn = PageNumberFactory.place(
            page = 12345,
            style = NumberStyle.ARABIC,
            wrap = NumberWrap.chapterPage,
            footer = narrow,
            align = FurnitureAlign.CENTER,
            side = PageSide.ODD,
            fontSize = 18f,
            minFontSize = 10f,
            measure = measure,
        )

        assertTrue(pn.shrunk)
        assertEquals(10f, pn.fontSize, EPS)
        assertTrue(pn.rect.width <= narrow.width + EPS)
    }

    @Test
    fun `⑤中文数字格式正确`() {
        assertEquals("一", PageNumberFactory.format(1, NumberStyle.CHINESE))
        assertEquals("十一", PageNumberFactory.format(11, NumberStyle.CHINESE))
        assertEquals("一百零一", PageNumberFactory.format(101, NumberStyle.CHINESE))
    }

    @Test
    fun `⑥阿拉伯数字格式正确`() {
        assertEquals("11", PageNumberFactory.format(11, NumberStyle.ARABIC))
        assertEquals(
            "第 11 页",
            PageNumberFactory.format(11, NumberStyle.ARABIC, NumberWrap.chapterPage),
        )
    }

    @Test
    fun `⑦奇数页外侧在右偶数页外侧在左`() {
        val odd = PageNumberFactory.place(
            page = 5,
            style = NumberStyle.ARABIC,
            wrap = null,
            footer = footerBand,
            align = FurnitureAlign.OUTER,
            side = PageSide.ODD,
            fontSize = 18f,
            minFontSize = 10f,
            measure = measure,
        )
        val even = PageNumberFactory.place(
            page = 5,
            style = NumberStyle.ARABIC,
            wrap = null,
            footer = footerBand,
            align = FurnitureAlign.OUTER,
            side = PageSide.EVEN,
            fontSize = 18f,
            minFontSize = 10f,
            measure = measure,
        )

        assertEquals(footerBand.right, odd.rect.right, EPS)
        assertEquals(footerBand.x, even.rect.x, EPS)
    }

    @Test
    fun `⑧竖排把上下换左右并对调槽位`() {
        val header = FurnitureBox.header(
            rect = FurnitureRect(CORE_X, 20f, CORE_W, 40f),
            align = FurnitureAlign.OUTER,
            content = FurnitureContent.ChapterName,
            resolvedText = "第一章",
        )
        val footerBox = FurnitureBox.footer(
            rect = FurnitureRect(CORE_X, 940f, CORE_W, 40f),
            align = FurnitureAlign.OUTER,
            content = FurnitureContent.PageNumber,
            resolvedText = "5",
        )
        val set = FurnitureSet(pageRect, header, footerBox, null)

        val mirrored = OddEvenMirror.mirror(set, PageSide.ODD, WritingMode.VERTICAL)

        assertTrue(mirrored.footer?.content is FurnitureContent.ChapterName)
        assertTrue(mirrored.header?.content is FurnitureContent.PageNumber)
        // 原天头矩形沿水平中线翻到底部带：上沿 / 下沿与原天头关于中线对称。
        assertEquals(PAGE_H - 20f - 40f, mirrored.footer!!.rect.y, EPS)
        assertEquals(PAGE_H - 20f, mirrored.footer!!.rect.bottom, EPS)
        // 竖排左右位互换：OUTER → INNER。
        assertEquals(FurnitureAlign.INNER, mirrored.footer!!.align)
    }

    @Test
    fun `⑨无书眉时不占位`() {
        val setWithoutHeader = FurnitureSet(pageRect, null, footerBox(), null)
        assertEquals(0f, setWithoutHeader.headerHeight, EPS)

        val blankHeader = FurnitureBox.header(
            rect = FurnitureRect(CORE_X, 20f, CORE_W, 40f),
            align = FurnitureAlign.LEFT,
            content = FurnitureContent.Custom("   "),
        )
        val setWithBlank = FurnitureSet(pageRect, blankHeader, null, null)
        assertEquals(0f, setWithBlank.headerHeight, EPS)
        assertEquals(0f, setWithBlank.footerHeight, EPS)
    }

    @Test
    fun `⑩镜像后再镜像回原状`() {
        val header = FurnitureBox.header(
            rect = FurnitureRect(CORE_X, 20f, CORE_W, 40f),
            align = FurnitureAlign.OUTER,
            content = FurnitureContent.ChapterName,
            resolvedText = "第一章",
        )
        val footerBox = FurnitureBox.footer(
            rect = FurnitureRect(CORE_X, 940f, CORE_W, 40f),
            align = FurnitureAlign.OUTER,
            content = FurnitureContent.PageNumber,
            resolvedText = "5",
        )
        val line = HeaderLine.solve(core, 24f, 2f, 120f, 40f, 10f)
        val set = FurnitureSet(pageRect, header, footerBox, line)

        val twiceHorizontal = OddEvenMirror.mirror(
            OddEvenMirror.mirror(set, PageSide.EVEN, WritingMode.HORIZONTAL),
            PageSide.ODD,
            WritingMode.HORIZONTAL,
        )
        assertEquals(set, twiceHorizontal)

        val twiceVertical = OddEvenMirror.mirror(
            OddEvenMirror.mirror(set, PageSide.EVEN, WritingMode.VERTICAL),
            PageSide.ODD,
            WritingMode.VERTICAL,
        )
        assertEquals(set, twiceVertical)
    }

    @Test
    fun `⑪统计与输入一致`() {
        val line = HeaderLine.solve(
            core = core,
            requestedOffset = 80f,
            thickness = 2f,
            headerBandHeight = 120f,
            headerTextHeight = 40f,
            gap = 10f,
        )
        val header = FurnitureBox.header(
            rect = FurnitureRect(CORE_X, 20f, CORE_W, 40f),
            align = FurnitureAlign.OUTER,
            content = FurnitureContent.BookTitle,
            resolvedText = "落文",
        )
        val set = FurnitureSet(pageRect, header, footerBox(), line)

        var stats = FurnitureStats.empty()
        stats = FurnitureStats.recordSet(set, stats)

        val narrow = FurnitureRect(CORE_X, 880f, 60f, 60f)
        val pn = PageNumberFactory.place(
            page = 12345,
            style = NumberStyle.ARABIC,
            wrap = NumberWrap.chapterPage,
            footer = narrow,
            align = FurnitureAlign.CENTER,
            side = PageSide.ODD,
            fontSize = 18f,
            minFontSize = 10f,
            measure = measure,
        )
        stats = FurnitureStats.recordNumber(pn, stats)
        stats = FurnitureStats.recordMirror(stats)

        assertEquals(1, stats.headerCount)
        assertEquals(1, stats.footerCount)
        assertEquals(1, stats.pageNumberCount)
        assertEquals(1, stats.tightFitCount)
        assertEquals(1, stats.shrunkCount)
        assertEquals(1, stats.mirrorCount)
    }

    @Test
    fun `附居中落位水平居中`() {
        val pn = PageNumberFactory.place(
            page = 8,
            style = NumberStyle.ARABIC,
            wrap = null,
            footer = footerBand,
            align = FurnitureAlign.CENTER,
            side = PageSide.ODD,
            fontSize = 18f,
            minFontSize = 10f,
            measure = measure,
        )

        assertEquals(footerBand.centerX, pn.rect.centerX, EPS)
    }

    @Test
    fun `附奇数页内侧在左`() {
        val pn = PageNumberFactory.place(
            page = 8,
            style = NumberStyle.ARABIC,
            wrap = null,
            footer = footerBand,
            align = FurnitureAlign.INNER,
            side = PageSide.ODD,
            fontSize = 18f,
            minFontSize = 10f,
            measure = measure,
        )

        assertEquals(footerBand.x, pn.rect.x, EPS)
    }

    @Test
    fun `附中文十二十一一千零一`() {
        assertEquals("十", PageNumberFactory.format(10, NumberStyle.CHINESE))
        assertEquals("二十一", PageNumberFactory.format(21, NumberStyle.CHINESE))
        assertEquals("一千零一", PageNumberFactory.format(1001, NumberStyle.CHINESE))
    }

    private fun footerBox(): FurnitureBox = FurnitureBox.footer(
        rect = FurnitureRect(CORE_X, 940f, CORE_W, 40f),
        align = FurnitureAlign.OUTER,
        content = FurnitureContent.PageNumber,
        resolvedText = "5",
    )
}
