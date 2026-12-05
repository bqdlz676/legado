package io.legado.app.core.text.layout.zone

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 卷帙分区版面单测（纯 JVM，只用 org.junit + JDK，不引 Android / Compose 类型）。
 *
 * 覆盖口径：①未知 kind 判 invalid 归 BODY 标 assumed；②columns ≤0 判 invalid 回落 1 标 assumed；
 * ③marginScale ≤0 判 invalid 回落 1.0；④四边距超出页尺寸判 invalid 返空版心；⑤负边距钳 0
 * 标 clamped；⑥版心低于下限标 tooNarrow 且保留；⑦左+宽+右=页宽 等式成立；⑧columns≥2 等分
 * 扣列缝、宽低于下限标 squeezed；⑨区域数为 0 判 invalid 返整块版心；⑩span fresh / clamped /
 * carried 三态。断言全部针对真实结论数值，不写恒真断言；不跑编译（禁本地编译，留云端 CI）。
 */
class ZoneLayoutTest {

    private val pageW = 300
    private val pageH = 400
    private val margins = Margins(left = 20, top = 20, right = 20, bottom = 20)

    private fun frame() = Frame.frame(pageW, pageH, margins)

    // —— ① 未知 kind 判 invalid 归 BODY 标 assumed ——

    @Test
    fun `unknown kind is invalid falls back to BODY and assumed`() {
        val section = Section.of("卷首", "INTERLUDE", columns = 1, marginScale = 1.0)
        assertTrue(section.invalid)
        assertTrue(section.assumed)
        assertEquals(SectionKind.BODY, section.kind)
        assertEquals(1, section.columns)
        assertEquals(1.0, section.marginScale, 1e-9)

        val known = Section.of("序", "PREFACE", columns = 1, marginScale = 1.0)
        assertFalse(known.invalid)
        assertFalse(known.assumed)
        assertEquals(SectionKind.PREFACE, known.kind)
    }

    // —— ② columns ≤0 判 invalid 回落 1 标 assumed ——

    @Test
    fun `non positive columns are invalid fall back to one and assumed`() {
        for (raw in listOf(0, -3)) {
            val section = Section.of("正文", "BODY", columns = raw, marginScale = 1.0)
            assertTrue(section.invalid)
            assertTrue(section.assumed)
            assertEquals(1, section.columns)
        }
        val positive = Section.of("正文", "BODY", columns = 2, marginScale = 1.0)
        assertFalse(positive.invalid)
        assertFalse(positive.assumed)
        assertEquals(2, positive.columns)
    }

    // —— ③ marginScale ≤0 判 invalid 回落 1.0 ——

    @Test
    fun `non positive margin scale is invalid falls back to one`() {
        for (raw in listOf(0.0, -1.5)) {
            val section = Section.of("正文", "BODY", columns = 1, marginScale = raw)
            assertTrue(section.invalid)
            assertEquals(1.0, section.marginScale, 1e-9)
        }
        val positive = Section.of("正文", "BODY", columns = 1, marginScale = 1.4)
        assertFalse(positive.invalid)
        assertEquals(1.4, positive.marginScale, 1e-9)
    }

    // —— ④ 四边距超出页尺寸判 invalid 返空版心 ——

    @Test
    fun `margins exceeding page size returns empty invalid frame`() {
        val wide = Frame.frame(100, 400, Margins(left = 60, top = 20, right = 60, bottom = 20))
        assertTrue(wide.invalid)
        assertEquals(0, wide.width)
        assertEquals(0, wide.height)
        assertTrue(wide.empty)

        val tall = Frame.frame(300, 100, Margins(left = 20, top = 60, right = 20, bottom = 60))
        assertTrue(tall.invalid)
        assertEquals(0, tall.width)
        assertEquals(0, tall.height)
    }

    // —— ⑤ 负边距钳 0 标 clamped ——

    @Test
    fun `negative margins are clamped to zero and marked`() {
        val framed = Frame.frame(300, 400, Margins(left = -5, top = 20, right = -8, bottom = 20))
        assertTrue(framed.clamped)
        assertEquals(0, framed.left)
        assertEquals(0, framed.right)
        assertFalse(framed.invalid)
    }

    // —— ⑥ 版心低于下限标 tooNarrow 且保留 ——

    @Test
    fun `frame below lower bound is too narrow but retained`() {
        val narrow = Frame.frame(70, 400, Margins(left = 20, top = 20, right = 20, bottom = 20))
        assertTrue(narrow.tooNarrow)
        assertFalse(narrow.invalid)
        assertEquals(30, narrow.width)
        assertEquals(360, narrow.height)
        assertFalse(narrow.empty)
    }

    // —— ⑦ 左+宽+右=页宽、上+高+下=页高 等式成立 ——

    @Test
    fun `frame margins conserve page width and height`() {
        val framed = frame()
        assertEquals(pageW, framed.left + framed.width + framed.right)
        assertEquals(pageH, framed.top + framed.height + framed.bottom)
        assertEquals(260, framed.width)
        assertEquals(360, framed.height)
    }

    // —— ⑧ columns≥2 等分并扣列缝、宽低于下限标 squeezed ——

    @Test
    fun `multi columns split equally with gutters and mark squeezed`() {
        val two = Section.of("序", "PREFACE", columns = 2, marginScale = 1.0)
        val set = RegionFactory.regions(frame(), two, gutterPx = 12)
        assertFalse(set.invalid)
        assertEquals(2, set.regions.size)
        // 工作宽 260，扣一条列缝 12，两栏各 floor(248/2)=124；末栏吸收零头。
        assertEquals(124, set.regions[0].widthPx)
        assertEquals(124, set.regions[1].widthPx)
        assertEquals(20, set.regions[0].leftX)
        assertEquals(144, set.regions[0].rightX)
        assertEquals(156, set.regions[1].leftX)
        assertEquals(280, set.regions[1].rightX)
        assertFalse(set.squeezed)

        val slim = Frame.frame(120, 400, Margins(left = 10, top = 20, right = 10, bottom = 20))
        val three = Section.of("附录", "APPENDIX", columns = 3, marginScale = 1.0)
        val slimSet = RegionFactory.regions(slim, three, gutterPx = 8)
        assertTrue(slimSet.squeezed)
        assertEquals(3, slimSet.regions.size)
        // 工作宽 100，扣两条列缝 16，每栏 floor(84/3)=28 < 40，三栏全 squeezed。
        assertTrue(slimSet.regions.all { it.squeezed })
    }

    // —— ⑨ 区域数为 0 判 invalid 返整块版心 ——

    @Test
    fun `zero usable columns fall back to whole frame invalid`() {
        // 工作宽 50，三栏两条大列缝 30：栏宽被吃光，退回整块版心。
        val constricted = Frame.frame(90, 400, Margins(left = 20, top = 20, right = 20, bottom = 20))
        val section = Section.of("正文", "BODY", columns = 3, marginScale = 1.0)
        val set = RegionFactory.regions(constricted, section, gutterPx = 30)
        assertTrue(set.invalid)
        assertEquals(1, set.regions.size)
        assertEquals(50, set.regions.first().widthPx)

        val emptyFrame = Frame.frame(100, 100, Margins(left = 60, top = 20, right = 60, bottom = 20))
        val emptySet = RegionFactory.regions(emptyFrame, section)
        assertTrue(emptySet.invalid)
        assertEquals(1, emptySet.regions.size)
    }


    // —— ⑩ span：fresh / clamped / carried 三态 ——

    @Test
    fun `span marks fresh clamped and carried by remainder`() {
        val short = Frame.frame(300, 120, Margins(left = 20, top = 10, right = 20, bottom = 10))
        val section = Section.of("正文", "BODY", columns = 1, marginScale = 1.0)
        val regions = RegionFactory.regions(short, section).regions
        assertEquals(100, regions.first().heightPx)

        val fresh = Span.span(regions, prevRemainderPx = 0)
        assertTrue(fresh.fresh)
        assertFalse(fresh.continued)

        val clamped = Span.span(regions, prevRemainderPx = 100)
        assertTrue(clamped.clamped)
        assertFalse(clamped.fresh)
        assertTrue(clamped.continued)

        val carried = Span.span(regions, prevRemainderPx = 90)
        assertTrue(carried.carried)
        assertFalse(carried.fresh)
        assertTrue(carried.continued)

        val continued = Span.span(regions, prevRemainderPx = 20)
        assertFalse(continued.fresh)
        assertFalse(continued.clamped)
        assertFalse(continued.carried)
        assertEquals(30, continued.regions.first().topY)
        assertEquals(110, continued.regions.first().bottomY)
    }
}
