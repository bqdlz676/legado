package io.legado.app.core.sky

import io.legado.app.core.sky.CelestialCoordinateSolver.CelestialResult
import io.legado.app.core.sky.CelestialCoordinateSolver.RaUnit
import io.legado.app.core.sky.CelestialCoordinateSolver.SkyObserver
import io.legado.app.core.sky.CelestialCoordinateSolver.SkyTarget
import io.legado.app.core.sky.CelestialCoordinateSolver.Visibility
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [CelestialCoordinateSolver] 天球赤道 → 地平换算单测（纯 JVM，只用 org.junit）。
 *
 * 断言口径：方位角 / 高度角数值容差 0.01°；可见性枚举逐条核对；批量顺序与确定性逐序比对。
 * 教材基准点（φ=40°N, λ=0, J2000 历元 2000-01-01 12:00 UT）与长安三时刻预演值
 * 由同口径 Python 参考实现锁定（W23：参考实现预验，非编译 / 运行验证）；
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class CelestialCoordinateSolverTest {

    /** J2000.0 历元 2000-01-01 12:00:00 UTC 毫秒戳。 */
    private val j2000NoonMs: Long = 946_728_000_000L

    /** 教材观测点：北纬 40°，经度 0°。 */
    private val textbookObserver = SkyObserver(latDeg = 40.0, lonDeg = 0.0)

    /** 长安观测点：北纬 34.3416°，东经 108.9398°。 */
    private val changanObserver = SkyObserver(latDeg = 34.3416, lonDeg = 108.9398)

    private fun solved(result: CelestialResult): CelestialResult.Solved =
        result as CelestialResult.Solved

    @Test
    fun `正南子午圈上赤道星高度五十方位正南`() {
        // 红点：球面三角高度式 / 方位角口径反转，高度或方位断言会红。
        val target = SkyTarget(ra = 100.46061837, decDeg = 0.0)
        val r = solved(CelestialCoordinateSolver.solve(target, textbookObserver, j2000NoonMs))
        assertEquals(50.0, r.altitudeDeg, 0.01)
        assertEquals(180.0, r.azimuthDeg, 0.01)
        assertTrue(r.visibility == Visibility.ABOVE_HORIZON)
    }

    @Test
    fun `正西地平线星方位二百七十`() {
        // 红点：时角符号 / 方位角东向取反，方位断言会红。
        val target = SkyTarget(ra = 10.46061837, decDeg = 0.0)
        val r = solved(CelestialCoordinateSolver.solve(target, textbookObserver, j2000NoonMs))
        assertEquals(0.0, r.altitudeDeg, 0.01)
        assertEquals(270.0, r.azimuthDeg, 0.01)
    }

    @Test
    fun `正东地平线星方位九十`() {
        val target = SkyTarget(ra = 190.46061837, decDeg = 0.0)
        val r = solved(CelestialCoordinateSolver.solve(target, textbookObserver, j2000NoonMs))
        assertEquals(0.0, r.altitudeDeg, 0.01)
        assertEquals(90.0, r.azimuthDeg, 0.01)
    }

    @Test
    fun `长安二零二六十二月二日零时赤道星在地平以上`() {
        // 预演值：alt 55.6579°，az 179.6322°（Python 参考实现，同口径公式）。
        val target = SkyTarget(ra = 0.0, decDeg = 0.0)
        val r = solved(CelestialCoordinateSolver.solve(target, changanObserver, 1_796_169_600_000L))
        assertEquals(55.6579, r.altitudeDeg, 0.01)
        assertEquals(179.6322, r.azimuthDeg, 0.01)
        assertTrue(r.visibility == Visibility.ABOVE_HORIZON)
    }

    @Test
    fun `长安二零二六十二月二日十二时赤道星在地平以下`() {
        // 预演值：alt −55.6574°，az 0.5058°。
        val target = SkyTarget(ra = 0.0, decDeg = 0.0)
        val r = solved(CelestialCoordinateSolver.solve(target, changanObserver, 1_796_212_800_000L))
        assertEquals(-55.6574, r.altitudeDeg, 0.01)
        assertEquals(0.5058, r.azimuthDeg, 0.01)
        assertTrue(r.visibility == Visibility.BELOW_HORIZON)
    }

    @Test
    fun `长安二零二六十二月二十日零时赤道星高度五十一`() {
        // 预演值：alt 51.9363°，az 209.2523°。
        val target = SkyTarget(ra = 0.0, decDeg = 0.0)
        val r = solved(CelestialCoordinateSolver.solve(target, changanObserver, 1_797_724_800_000L))
        assertEquals(51.9363, r.altitudeDeg, 0.01)
        assertEquals(209.2523, r.azimuthDeg, 0.01)
        assertTrue(r.visibility == Visibility.ABOVE_HORIZON)
    }

    @Test
    fun `赤经以时输入按时十五度折度`() {
        val target = SkyTarget(ra = 6.0, decDeg = 0.0, raUnit = RaUnit.HOUR)
        val r = solved(CelestialCoordinateSolver.solve(target, textbookObserver, j2000NoonMs))
        assertEquals(90.0, r.raDeg, 0.01)
    }

    @Test
    fun `负赤经折回整圈`() {
        val target = SkyTarget(ra = -90.0, decDeg = 0.0)
        val r = solved(CelestialCoordinateSolver.solve(target, textbookObserver, j2000NoonMs))
        assertEquals(270.0, r.raDeg, 0.01)
    }

    @Test
    fun `整圈赤经与零度等价`() {
        val a = solved(CelestialCoordinateSolver.solve(SkyTarget(0.0, 0.0), changanObserver, 1_796_169_600_000L))
        val b = solved(CelestialCoordinateSolver.solve(SkyTarget(360.0, 0.0), changanObserver, 1_796_169_600_000L))
        assertEquals(a.raDeg, b.raDeg, 0.01)
        assertEquals(a.azimuthDeg, b.azimuthDeg, 0.01)
        assertEquals(a.altitudeDeg, b.altitudeDeg, 0.01)
    }

    @Test
    fun `北天极星高度等于观测点纬度方位正北`() {
        // 红点：极距高度式退化处理错误，高度 / 方位断言会红。
        val target = SkyTarget(ra = 0.0, decDeg = 90.0)
        val r = solved(CelestialCoordinateSolver.solve(target, changanObserver, j2000NoonMs))
        assertEquals(34.3416, r.altitudeDeg, 0.01)
        assertEquals(0.0, r.azimuthDeg, 0.01)
    }

    @Test
    fun `纬度越界钳回并留痕`() {
        val observer = SkyObserver(latDeg = 120.0, lonDeg = 0.0)
        val r = solved(CelestialCoordinateSolver.solve(SkyTarget(0.0, 0.0), observer, j2000NoonMs))
        assertTrue(r.notes.any { it.contains("钳回") })
    }

    @Test
    fun `西经负值经度正常参与地方恒星时`() {
        val observer = SkyObserver(latDeg = 40.0, lonDeg = -73.98)
        val r = solved(CelestialCoordinateSolver.solve(SkyTarget(0.0, 0.0), observer, j2000NoonMs))
        assertTrue(r.lstDeg in 0.0..360.0)
    }

    @Test
    fun `赤经非有限值落非法入参结论`() {
        val target = SkyTarget(ra = Double.NaN, decDeg = 0.0)
        assertTrue(CelestialCoordinateSolver.solve(target, textbookObserver, j2000NoonMs) is CelestialResult.InvalidInput)
    }

    @Test
    fun `赤纬无穷值落非法入参结论`() {
        val target = SkyTarget(ra = 0.0, decDeg = Double.POSITIVE_INFINITY)
        assertTrue(CelestialCoordinateSolver.solve(target, textbookObserver, j2000NoonMs) is CelestialResult.InvalidInput)
    }

    @Test
    fun `纪元零时间戳可解并留痕`() {
        val r = solved(CelestialCoordinateSolver.solve(SkyTarget(0.0, 0.0), changanObserver, 0L))
        assertTrue(r.notes.any { it.contains("时间戳为 0") })
    }

    @Test
    fun `负时间戳可解并留痕`() {
        val r = solved(CelestialCoordinateSolver.solve(SkyTarget(0.0, 0.0), changanObserver, -1_000_000L))
        assertTrue(r.notes.any { it.contains("时间戳为负") })
    }

    @Test
    fun `入参年份与时间戳冲突记入备注`() {
        val observer = SkyObserver(latDeg = 34.3416, lonDeg = 108.9398, observerYear = 1800)
        val r = solved(CelestialCoordinateSolver.solve(SkyTarget(0.0, 0.0), observer, 1_796_169_600_000L))
        assertTrue(r.notes.any { it.contains("冲突") })
    }

    @Test
    fun `地平以上施加大气折射修正`() {
        val target = SkyTarget(ra = 100.46061837, decDeg = 0.0)
        val r = solved(CelestialCoordinateSolver.solve(target, textbookObserver, j2000NoonMs))
        assertTrue(r.refractionApplied)
        assertTrue(r.altitudeRefractedDeg > r.altitudeDeg)
        assertTrue(r.altitudeRefractedDeg - r.altitudeDeg < 0.02)
    }

    @Test
    fun `地平以下不施加折射修正`() {
        val target = SkyTarget(ra = 0.0, decDeg = 0.0)
        val r = solved(CelestialCoordinateSolver.solve(target, changanObserver, 1_796_212_800_000L))
        assertTrue(!r.refractionApplied)
        assertEquals(r.altitudeDeg, r.altitudeRefractedDeg, 0.01)
    }

    @Test
    fun `批量换算结果与入参顺序一一对应`() {
        val targets = listOf(
            SkyTarget(ra = 0.0, decDeg = 10.0),
            SkyTarget(ra = 120.0, decDeg = -20.0),
            SkyTarget(ra = 240.0, decDeg = 45.0),
        )
        val batch = CelestialCoordinateSolver.solveBatch(targets, changanObserver, 1_796_169_600_000L)
        assertEquals(targets.size, batch.size)
        targets.forEachIndexed { i, t ->
            val single = solved(CelestialCoordinateSolver.solve(t, changanObserver, 1_796_169_600_000L))
            val b = solved(batch[i])
            assertEquals(single.azimuthDeg, b.azimuthDeg, 0.01)
            assertEquals(single.altitudeDeg, b.altitudeDeg, 0.01)
        }
    }

    @Test
    fun `同一输入两次换算逐位一致`() {
        val target = SkyTarget(ra = 33.3, decDeg = -12.5)
        val first = solved(CelestialCoordinateSolver.solve(target, changanObserver, 1_796_169_600_000L))
        val second = solved(CelestialCoordinateSolver.solve(target, changanObserver, 1_796_169_600_000L))
        assertEquals(first.azimuthDeg, second.azimuthDeg, 0.01)
        assertEquals(first.altitudeDeg, second.altitudeDeg, 0.01)
        assertEquals(first.notes, second.notes)
    }

    @Test
    fun `方位角落整圈高度角落正负九十区间`() {
        val targets = listOf(
            SkyTarget(ra = 10.0, decDeg = -80.0),
            SkyTarget(ra = 130.0, decDeg = 35.0),
            SkyTarget(ra = 260.0, decDeg = 80.0),
        )
        CelestialCoordinateSolver.solveBatch(targets, textbookObserver, j2000NoonMs).forEach {
            val r = solved(it)
            assertTrue(r.azimuthDeg >= 0.0 && r.azimuthDeg < 360.0)
            assertTrue(r.altitudeDeg >= -90.0 && r.altitudeDeg <= 90.0)
        }
    }

    @Test
    fun `升降星贴地平记贴地平可见性`() {
        val target = SkyTarget(ra = 10.46061837, decDeg = 0.0)
        val r = solved(CelestialCoordinateSolver.solve(target, textbookObserver, j2000NoonMs))
        assertTrue(r.visibility == Visibility.ON_HORIZON)
    }

    @Test
    fun `二一零零年后时间戳可解并留痕外推`() {
        val r = solved(CelestialCoordinateSolver.solve(SkyTarget(0.0, 0.0), changanObserver, 4_102_444_800_000L))
        assertTrue(r.notes.any { it.contains("2100") })
    }

    @Test
    fun `极区观测点备注方位退化`() {
        val observer = SkyObserver(latDeg = 90.0, lonDeg = 0.0)
        val r = solved(CelestialCoordinateSolver.solve(SkyTarget(0.0, 45.0), observer, j2000NoonMs))
        assertTrue(r.notes.any { it.contains("极区") })
    }

    @Test
    fun `角度归一助手负数与多圈折回`() {
        assertEquals(315.0, CelestialCoordinateSolver.normalizeCircle(-45.0), 0.01)
        assertEquals(10.0, CelestialCoordinateSolver.normalizeCircle(370.0), 0.01)
        assertEquals(-170.0, CelestialCoordinateSolver.normalizeMeridian(190.0), 0.01)
        assertEquals(170.0, CelestialCoordinateSolver.normalizeMeridian(-190.0), 0.01)
    }

    @Test
    fun `J二零零零历元儒略日反推年份二千`() {
        assertEquals(2000, CelestialCoordinateSolver.civilYear(2451545.0))
    }
}
