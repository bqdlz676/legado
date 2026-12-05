package io.legado.app.core.text.layout.goldbar

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 金线滚动条轨道 / 滑块 / 磁吸 / 回弹单测（纯 JVM，只用 org.junit + Kotlin 标准库）。
 *
 * 覆盖口径：①几何任一项 ≤0 判 invalid ②滑块长度按比例 ③小于最小滑高钳制标 clamped
 * ④内容不超一屏标 hidden ⑤滑动偏移按 scroll 比例 ⑥滑块超轨道末端钳制标 overrun
 * ⑦吸附窗内吸到最近章偏移 ⑧窗内无章偏移标 free ⑨吸附后超内容回钳标 clamped
 * ⑩回弹按阻力递减且不超上限 ⑪统计与输入一致。断言全部针对真实数值，不写恒真断言；
 * 不跑编译（禁本地编译，留云端 CI）。
 */
class GoldbarTest {

    private val ok = BarGeometry(
        trackStart = 20.0,
        trackLenPx = 800.0,
        contentLenPx = 2000.0,
        viewportLenPx = 500.0,
    )

    // —— ① 几何任一项 ≤0 判 invalid ——

    @Test
    fun `any non positive geometry member flags invalid`() {
        assertFalse(ok.invalid)
        assertFalse(ok.hidden)

        val badStart = BarGeometry(0.0, 800.0, 2000.0, 500.0)
        val badTrack = BarGeometry(20.0, -1.0, 2000.0, 500.0)
        val badContent = BarGeometry(20.0, 800.0, 0.0, 500.0)
        val badViewport = BarGeometry(20.0, 800.0, 2000.0, -5.0)

        assertTrue(badStart.invalid)
        assertTrue(badTrack.invalid)
        assertTrue(badContent.invalid)
        assertTrue(badViewport.invalid)
        assertEquals(0.0, badStart.thumbLenPx, 1e-9)
    }

    // —— ② 滑块长度按比例 ——

    @Test
    fun `thumb length follows viewport to content ratio`() {
        // 800 × 500 / 2000 = 200
        assertFalse(ok.clamped)
        assertEquals(200.0, ok.rawThumbLenPx, 1e-9)
        assertEquals(200.0, ok.thumbLenPx, 1e-9)
    }

    // —— ③ 小于最小滑高钳制标 clamped ——

    @Test
    fun `thumb shorter than minimum clamps to floor and flagged`() {
        // 100 × 100 / 10000 = 1.0，低于默认 32
        val skinny = BarGeometry(
            trackStart = 20.0,
            trackLenPx = 100.0,
            contentLenPx = 10000.0,
            viewportLenPx = 100.0,
        )
        assertEquals(1.0, skinny.rawThumbLenPx, 1e-9)
        assertEquals(32.0, skinny.thumbLenPx, 1e-9)
        assertTrue(skinny.clamped)
    }

    // —— ④ 内容不超一屏标 hidden ——

    @Test
    fun `content within one viewport flags hidden`() {
        val short = BarGeometry(
            trackStart = 20.0,
            trackLenPx = 800.0,
            contentLenPx = 400.0,
            viewportLenPx = 500.0,
        )
        assertTrue(short.hidden)
        assertFalse(short.invalid)
        assertEquals(0.0, short.thumbLenPx, 1e-9)
    }

    // —— ⑤ 滑动偏移按 scroll 比例 ——

    @Test
    fun `thumb offset scales with scroll ratio`() {
        // maxScroll = 1500；scroll=750 → t=0.5；行程 600；起点 20 + 300 = 320
        val pos = ThumbOffset.offset(750.0, ok)
        assertEquals(320.0, pos.startPx, 1e-9)
        assertFalse(pos.clamped)
        assertFalse(pos.overrun)

        val atEnd = ThumbOffset.offset(1500.0, ok)
        assertEquals(620.0, atEnd.startPx, 1e-9)
    }

    // —— ⑥ 滑块超轨道末端钳制标 overrun ——

    @Test
    fun `thumb past track end clamps to end and flagged overrun`() {
        // 最小滑高顶到 100，比轨道 40 还长；行程归 0，末端越界后起点钳到末端齐边
        val floor = 100.0
        val tallThumb = BarGeometry(
            trackStart = 20.0,
            trackLenPx = 40.0,
            contentLenPx = 2000.0,
            viewportLenPx = 500.0,
            minThumbPx = floor,
        )
        assertEquals(floor, tallThumb.thumbLenPx, 1e-9)
        val pos = ThumbOffset.offset(750.0, tallThumb)
        assertTrue(pos.overrun)
        // 轨道末端 60；起点 = 60 − 100 = −40，滑块末端齐 60
        assertEquals(-40.0, pos.startPx, 1e-9)
    }

    // —— ⑦ 吸附窗内吸到最近章偏移 ——

    @Test
    fun `snap pulls to nearest chapter offset inside window`() {
        val chapters = listOf(100.0, 500.0, 900.0)
        val hit = SnapToChapter.snap(scrollPx = 520.0, chapterOffsets = chapters, snapWindowPx = 60.0)
        assertFalse(hit.free)
        assertFalse(hit.clamped)
        assertEquals(500.0, hit.scrollPx, 1e-9)
    }

    // —— ⑧ 窗内无章偏移标 free ——

    @Test
    fun `no chapter inside window returns free as-is`() {
        val chapters = listOf(100.0, 500.0, 900.0)
        val free = SnapToChapter.snap(scrollPx = 530.0, chapterOffsets = chapters, snapWindowPx = 20.0)
        assertTrue(free.free)
        assertEquals(530.0, free.scrollPx, 1e-9)
    }

    // —— ⑨ 吸附后超内容回钳标 clamped ——

    @Test
    fun `snap beyond content limit clamps back and flagged`() {
        val chapters = listOf(100.0, 1500.0)
        val result = SnapToChapter.snap(
            scrollPx = 1480.0,
            chapterOffsets = chapters,
            snapWindowPx = 200.0,
            maxScrollPx = 1000.0,
        )
        assertFalse(result.free)
        assertTrue(result.clamped)
        assertEquals(1000.0, result.scrollPx, 1e-9)
    }

    // —— ⑩ 回弹按阻力递减且不超上限 ——

    @Test
    fun `rubber overshoot scales with resistance and respects cap`() {
        val mild = Overscroll.rubber(rawDeltaPx = 100.0, maxStretchPx = 48.0, resistance = 0.35)
        assertEquals(35.0, mild.overshootPx, 1e-9)
        assertEquals(65.0, mild.residualPx, 1e-9)
        assertFalse(mild.clamped)

        val softer = Overscroll.rubber(rawDeltaPx = 100.0, maxStretchPx = 48.0, resistance = 0.20)
        assertEquals(20.0, softer.overshootPx, 1e-9)
        assertTrue(softer.overshootPx < mild.overshootPx)

        val capped = Overscroll.rubber(rawDeltaPx = 300.0, maxStretchPx = 48.0, resistance = 0.35)
        assertEquals(48.0, capped.overshootPx, 1e-9)
        assertTrue(abs(capped.overshootPx) <= 48.0)
        assertEquals(252.0, capped.residualPx, 1e-9)

        val negative = Overscroll.rubber(rawDeltaPx = -100.0, maxStretchPx = 48.0)
        assertEquals(-35.0, negative.overshootPx, 1e-9)

        val badResistance = Overscroll.rubber(rawDeltaPx = 100.0, maxStretchPx = 48.0, resistance = 1.0)
        assertTrue(badResistance.clamped)
        assertEquals(35.0, badResistance.overshootPx, 1e-9)
    }

    // —— ⑪ 统计与输入一致 ——

    @Test
    fun `stats aggregate every sample flag and value`() {
        val geometries = listOf(
            ok,
            BarGeometry(0.0, 800.0, 2000.0, 500.0),
            BarGeometry(20.0, 800.0, 400.0, 500.0),
        )
        val positions = listOf(
            ThumbOffset.offset(-10.0, ok),
            ThumbOffset.offset(
                750.0,
                BarGeometry(20.0, 40.0, 2000.0, 500.0, minThumbPx = 100.0),
            ),
        )
        val snaps = listOf(
            SnapToChapter.snap(520.0, listOf(100.0, 500.0, 900.0), 60.0),
            SnapToChapter.snap(530.0, listOf(100.0, 500.0, 900.0), 20.0),
        )
        val overshoots = listOf(
            Overscroll.rubber(100.0, 48.0),
            Overscroll.rubber(-300.0, 48.0),
        )

        val stats = BarStatsFactory.summarize(geometries, positions, snaps, overshoots)
        assertEquals(1, stats.invalidCount)
        assertEquals(1, stats.hiddenCount)
        assertEquals(1, stats.clampedCount)
        assertEquals(1, stats.overrunCount)
        assertEquals(1, stats.freeCount)
        assertEquals(200.0, stats.thumbLenPx, 1e-9)
        assertEquals(0.25, stats.thumbRatio, 1e-9)
        assertEquals(1, stats.snapHits)
        assertEquals(48.0, stats.maxOvershootPx, 1e-9)
    }
}
