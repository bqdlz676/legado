package io.legado.app.core.a2.luojing2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * luojing2 三件（Mount / Sector / LuojingStats）纯 JVM 单测。
 *
 * 口径回源生产件 KDoc：正北 0°、顺时针为正、[0,360)；每山 15°；交界 ±0.1° 标
 * boundary 取前山；扇区边界标 edge 计入后一扇；N ≤0 判 invalid 兜底 8。
 * 每条用例标注「改坏哪条规则会让它红」。
 */
class Luojing2Test {

    /** 正常：正北 0° 落子山，序号 0。 */
    @Test
    fun northFallsOnZi() {
        val hit = MountLocator.locate(0.0)
        assertEquals("子", hit.mountain)
        assertEquals(0, hit.index)
        assertFalse(hit.wrapped)
        assertFalse(hit.boundary)
    }

    /** 正常：四正位落卯（东 90）、午（南 180）、酉（西 270）。 */
    @Test
    fun cardinalDirectionsMatchMounts() {
        assertEquals("卯", MountLocator.locate(90.0).mountain)
        assertEquals("午", MountLocator.locate(180.0).mountain)
        assertEquals("酉", MountLocator.locate(270.0).mountain)
    }

    /** 正常：四维位落艮（45）、巽（135）、坤（225）、乾（315）。 */
    @Test
    fun diagonalDirectionsMatchQuadrants() {
        assertEquals("艮", MountLocator.locate(45.0).mountain)
        assertEquals("巽", MountLocator.locate(135.0).mountain)
        assertEquals("坤", MountLocator.locate(225.0).mountain)
        assertEquals("乾", MountLocator.locate(315.0).mountain)
    }

    /** 边界：7.5° 是子癸交界线，标 boundary 并取前山子。 */
    @Test
    fun boundaryLineTakesPreviousMount() {
        val hit = MountLocator.locate(7.5)
        assertTrue(hit.boundary)
        assertEquals("子", hit.mountain)
        assertEquals(0, hit.index)
    }

    /** 边界：容差内 7.4°（距交界 0.1°）仍判 boundary；容差外 7.3° 不判。 */
    @Test
    fun boundaryToleranceWindow() {
        assertTrue(MountLocator.locate(7.4).boundary)
        assertFalse(MountLocator.locate(7.3).boundary)
    }

    /** 边界：跨正北的交界 352.5° 取前山壬（序号 23）。 */
    @Test
    fun boundaryAcrossZeroTakesPreviousMount() {
        val hit = MountLocator.locate(352.5)
        assertTrue(hit.boundary)
        assertEquals("壬", hit.mountain)
        assertEquals(23, hit.index)
    }

    /** 越界：负角 -10° 包回 350°，标 wrapped；≥360 的 370° 同样归一标 wrapped。 */
    @Test
    fun outOfRangeAngleIsWrapped() {
        val neg = MountLocator.locate(-10.0)
        assertTrue(neg.wrapped)
        assertEquals(350.0, neg.angle, 1e-9)
        val over = MountLocator.locate(370.0)
        assertTrue(over.wrapped)
        assertEquals(10.0, over.angle, 1e-9)
    }

    /** 正常：8 扇区下 90° 落第 2 扇（每扇 45°）。 */
    @Test
    fun sectorDivisionNormal() {
        val hit = SectorDivider.divide(90.0, 8)
        assertEquals(2, hit.sector)
        assertEquals(8, hit.sectorCount)
        // 90° = 2×45°，正落扇区交界线，按口径标 edge。
        assertTrue(hit.edge)
        assertFalse(hit.invalid)
    }

    /** 边界：45° 正落扇区交界，标 edge 并计入后一扇第 1 扇。 */
    @Test
    fun sectorBoundaryGoesToLaterSector() {
        val hit = SectorDivider.divide(45.0, 8)
        assertTrue(hit.edge)
        assertEquals(1, hit.sector)
    }

    /** 非法输入：扇区数 0、负数均判 invalid，兜底 8 扇区。 */
    @Test
    fun nonPositiveSectorCountFallsBackToEight() {
        val zero = SectorDivider.divide(30.0, 0)
        assertTrue(zero.invalid)
        assertEquals(8, zero.sectorCount)
        val neg = SectorDivider.divide(30.0, -3)
        assertTrue(neg.invalid)
        assertEquals(8, neg.sectorCount)
    }

    /** 越界：400° 与 40° 归一后落同一扇区。 */
    @Test
    fun outOfRangeAngleNormalizesInSector() {
        assertEquals(SectorDivider.divide(40.0, 8).sector, SectorDivider.divide(400.0, 8).sector)
    }

    /** 正常：统计计数与逐条标记一致；主扇区取票数最高者。 */
    @Test
    fun statsAccumulatesMarksAndDominantSector() {
        val recorder = LuojingStatsRecorder()
        recorder.record(MountLocator.locate(0.0), SectorDivider.divide(0.0, 8))
        recorder.record(MountLocator.locate(90.0), SectorDivider.divide(90.0, 8))
        recorder.record(MountLocator.locate(90.0), SectorDivider.divide(90.0, 8))
        val stats = recorder.snapshot()
        assertEquals(3, stats.locateCount)
        assertEquals(0, stats.boundaryCount)
        assertEquals(0, stats.invalidCount)
        // 三条记录：0° 落交界、两次 90° 各落交界，edge 共 3 次。
        assertEquals(3, stats.edgeCount)
        assertEquals(2, stats.mainSector)
    }

    /** 正常：平均公差为落角到山正中的最短弧，零记录快照各项归零、主扇区空。 */
    @Test
    fun averageToleranceAndEmptyBaseline() {
        val recorder = LuojingStatsRecorder()
        recorder.record(MountLocator.locate(90.0), SectorDivider.divide(90.0, 8))
        val stats = recorder.snapshot()
        assertEquals(0.0, stats.avgTolerance, 1e-9)

        val empty = LuojingStats.Empty
        assertEquals(0L, empty.locateCount)
        assertNull(empty.mainSector)
        assertEquals(0.0, empty.avgTolerance, 1e-9)
    }
}
