package io.legado.app.core.text.layout.zone

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 分区统计单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑪统计与输入一致：部分数、区域总数、七类留痕次数、平均 / 最窄宽、被承接页数；
 * 附空入账全零。
 */
class ZoneStatsTest {

    @Test
    fun `counters match recorded inputs`() {
        val s1 = Section.of("正文", "BODY", columns = 1, marginScale = 1.0)
        val s2 = Section.of("序", "前言", columns = 2, marginScale = 1.0)
        val s3 = Section.of("注", "NOTE", columns = 0, marginScale = -0.5)

        val f1 = Frame.frame(300, 400, Margins(20, 20, 20, 20))
        val f2 = Frame.frame(100, 400, Margins(60, 20, 60, 20))
        val f3 = Frame.frame(300, 400, Margins(-5, 20, 20, 20))
        val f4 = Frame.frame(70, 400, Margins(20, 20, 20, 20))

        val r1 = RegionFactory.regions(f1, s1)
        val r2 = RegionFactory.regions(f1, s2)
        val r3 = RegionFactory.regions(f4, s1)

        val short = Frame.frame(300, 120, Margins(20, 10, 20, 10))
        val shortRegions = RegionFactory.regions(short, s1).regions
        val sp1 = Span.span(shortRegions, prevRemainderPx = 0)
        val sp2 = Span.span(shortRegions, prevRemainderPx = 100)
        val sp3 = Span.span(shortRegions, prevRemainderPx = 90)
        val sp4 = Span.span(shortRegions, prevRemainderPx = 20)

        val stats = ZoneStats()
        stats.recordSection(s1)
        stats.recordSection(s2)
        stats.recordSection(s3)
        stats.recordFrame(f1)
        stats.recordFrame(f2)
        stats.recordFrame(f3)
        stats.recordFrame(f4)
        stats.recordRegions(r1)
        stats.recordRegions(r2)
        stats.recordRegions(r3)
        stats.recordSpan(sp1)
        stats.recordSpan(sp2)
        stats.recordSpan(sp3)
        stats.recordSpan(sp4)
        val snap = stats.snapshot()

        assertEquals(3, snap.sections)
        assertEquals(4, snap.regionCount)
        // invalid：s2 类别未知、s3 栏数与倍率非法、f2 超页宽，共 3。
        assertEquals(3, snap.invalid)
        assertEquals(2, snap.assumed)
        assertEquals(1, snap.clamped)
        assertEquals(1, snap.tooNarrow)
        assertEquals(1, snap.squeezed)
        assertEquals(1, snap.fresh)
        assertEquals(1, snap.carried)
        // 宽值：260 + 124 + 124 + 30 = 538，4 区均值 134.5，最窄 30。
        assertEquals(134.5, snap.avgRegionWidth, 1e-9)
        assertEquals(30, snap.narrowestRegionWidth)
        // sp2 / sp3 / sp4 承接上页残余，被承接页数 3。
        assertEquals(3, snap.carriedPages)
    }

    @Test
    fun `empty snapshot is all zero`() {
        val snap = ZoneStats().snapshot()
        assertEquals(0, snap.sections)
        assertEquals(0, snap.regionCount)
        assertEquals(0, snap.invalid)
        assertEquals(0, snap.assumed)
        assertEquals(0, snap.clamped)
        assertEquals(0, snap.tooNarrow)
        assertEquals(0, snap.squeezed)
        assertEquals(0, snap.fresh)
        assertEquals(0, snap.carried)
        assertEquals(0.0, snap.avgRegionWidth, 1e-9)
        assertEquals(0, snap.narrowestRegionWidth)
        assertEquals(0, snap.carriedPages)
        assertEquals(ZoneStats.Empty, snap)
    }
}
