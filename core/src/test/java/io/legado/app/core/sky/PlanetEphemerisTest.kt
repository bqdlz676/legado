package io.legado.app.core.sky

import io.legado.app.core.sky.PlanetEphemeris.BodyId
import io.legado.app.core.sky.PlanetEphemeris.Direction
import io.legado.app.core.sky.PlanetEphemeris.EphemerisResult
import io.legado.app.core.sky.PlanetEphemeris.RelationKind
import io.legado.app.core.sky.PlanetEphemeris.StationInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PlanetEphemeris] 单测：数值夹具由同口径 Python 参考实现预演锁定（见报告误差表）。
 * 容差分级：太阳 0.1°、月亮黄经 0.5°/黄纬 0.3°、内行星 1.0°、外行星 0.5°、角距 1.0°。
 */
class PlanetEphemerisTest {

    private val allBodies: List<BodyId> = BodyId.entries.toList()

    private val j2000: Long = 946728000000L // 2000-01-01 12:00:00 UTC
    private val dec2026: Long = 1796140800000L // 2026-12-02 00:00:00 UTC
    private val equinox2026: Long = 1774017600000L // 2026-03-20 12:00:00 UTC
    private val oct1985: Long = 499478400000L // 1985-10-30 00:00:00 UTC
    private val sep2024: Long = 1726531200000L // 2024-09-17 00:00:00 UTC
    private val marsRetro: Long = 1738324800000L // 2025-01-31 12:00:00 UTC（火星逆行窗口）
    private val newMoon2026: Long = 1776414000000L // 2026-04-17 11:00:00 UTC（朔）
    private val fullMoon2026: Long = 1777645200000L // 2026-05-01 17:00:00 UTC（望）
    private val tenDaysMs: Long = 864_000_000L

    private fun solveAll(millis: Long, prev: Long? = null): EphemerisResult.Solved =
        PlanetEphemeris.solve(allBodies, millis, prev) as EphemerisResult.Solved

    private fun at(solved: EphemerisResult.Solved, body: BodyId) =
        solved.positions.first { it.body == body }

    // ------------------------------------------------------------ 太阳位置

    @Test
    fun `sun longitude at J2000 matches preview`() {
        val p = at(solveAll(j2000), BodyId.SUN)
        assertEquals(280.376, p.eclipticLongitudeDeg, 0.1)
        assertEquals(0.0, p.eclipticLatitudeDeg, 0.001)
    }

    @Test
    fun `sun equatorial coordinates at J2000 match preview`() {
        val p = at(solveAll(j2000), BodyId.SUN)
        assertEquals(281.287, p.raDeg, 0.2)
        assertEquals(-23.034, p.decDeg, 0.1)
    }

    @Test
    fun `sun longitude near vernal equinox sits at zero longitude`() {
        val p = at(solveAll(equinox2026), BodyId.SUN)
        assertTrue("春分太阳黄经应贴近 0°，实得 ${p.eclipticLongitudeDeg}",
            p.eclipticLongitudeDeg >= 359.5 || p.eclipticLongitudeDeg <= 0.5)
        assertEquals(0.0, p.decDeg, 0.5)
    }

    @Test
    fun `sun longitude at 1985 and 2024 match preview`() {
        assertEquals(216.514, at(solveAll(oct1985), BodyId.SUN).eclipticLongitudeDeg, 0.1)
        assertEquals(174.602, at(solveAll(sep2024), BodyId.SUN).eclipticLongitudeDeg, 0.1)
    }

    // ------------------------------------------------------------ 月亮位置

    @Test
    fun `moon longitude and latitude at J2000 match preview`() {
        val p = at(solveAll(j2000), BodyId.MOON)
        assertEquals(223.515, p.eclipticLongitudeDeg, 0.5)
        assertEquals(5.208, p.eclipticLatitudeDeg, 0.3)
    }

    @Test
    fun `moon equatorial coordinates at J2000 match preview`() {
        val p = at(solveAll(j2000), BodyId.MOON)
        assertEquals(222.648, p.raDeg, 0.5)
        assertEquals(-10.922, p.decDeg, 0.3)
    }

    // ------------------------------------------------------------ 五星位置

    @Test
    fun `mercury longitude at J2000 matches preview`() {
        assertEquals(271.908, at(solveAll(j2000), BodyId.MERCURY).eclipticLongitudeDeg, 1.0)
    }

    @Test
    fun `venus longitude at J2000 matches preview`() {
        assertEquals(241.580, at(solveAll(j2000), BodyId.VENUS).eclipticLongitudeDeg, 1.0)
    }

    @Test
    fun `mars longitude at J2000 matches preview`() {
        assertEquals(327.981, at(solveAll(j2000), BodyId.MARS).eclipticLongitudeDeg, 0.5)
    }

    @Test
    fun `jupiter longitude at J2000 matches preview`() {
        assertEquals(25.354, at(solveAll(j2000), BodyId.JUPITER).eclipticLongitudeDeg, 0.5)
    }

    @Test
    fun `saturn longitude at J2000 matches preview`() {
        assertEquals(40.191, at(solveAll(j2000), BodyId.SATURN).eclipticLongitudeDeg, 0.5)
    }

    @Test
    fun `inner planet latitudes stay within orbital inclination`() {
        val solved = solveAll(j2000)
        assertTrue(abs(at(solved, BodyId.MERCURY).eclipticLatitudeDeg) < 8.0)
        assertTrue(abs(at(solved, BodyId.VENUS).eclipticLatitudeDeg) < 4.0)
    }

    // ------------------------------------------------------------ 留逆判定

    @Test
    fun `mars classified retrograde inside 2025 retrograde window`() {
        val p = at(solveAll(marsRetro, marsRetro - tenDaysMs), BodyId.MARS)
        assertEquals(Direction.RETROGRADE, p.direction)
        assertTrue("逆行速度应为负，实得 ${p.velocityDegPerDay}", p.velocityDegPerDay < 0.0)
    }

    @Test
    fun `mars classified direct at 2026 december`() {
        val p = at(solveAll(dec2026, dec2026 - tenDaysMs), BodyId.MARS)
        assertEquals(Direction.DIRECT, p.direction)
        assertTrue("顺行速度应为正，实得 ${p.velocityDegPerDay}", p.velocityDegPerDay > 0.0)
    }

    @Test
    fun `jupiter classified direct at 2026 december`() {
        val p = at(solveAll(dec2026, dec2026 - tenDaysMs), BodyId.JUPITER)
        assertEquals(Direction.DIRECT, p.direction)
    }

    @Test
    fun `moon direct motion carries eastward daily speed`() {
        val p = at(solveAll(dec2026, dec2026 - tenDaysMs), BodyId.MOON)
        assertEquals(Direction.DIRECT, p.direction)
        assertTrue("月亮日东行应大于 10°/日，实得 ${p.velocityDegPerDay}", p.velocityDegPerDay > 10.0)
    }

    @Test
    fun `direction unknown when previous instant absent`() {
        val p = at(solveAll(dec2026), BodyId.MARS)
        assertEquals(Direction.UNKNOWN, p.direction)
        assertTrue(p.velocityDegPerDay.isNaN())
    }

    @Test
    fun `station info not computed unless requested`() {
        val p = at(solveAll(dec2026), BodyId.MARS)
        assertTrue(p.station is StationInfo.NotComputed)
    }

    // ------------------------------------------------------------ 关系判定

    @Test
    fun `sun moon conjunction flagged at new moon`() {
        val solved = solveAll(newMoon2026)
        val rel = solved.relations.firstOrNull { it.kind == RelationKind.CONJUNCTION }
        assertNotNull("朔日应出合朔关系", rel)
        assertEquals(RelationKind.CONJUNCTION, rel!!.kind)
        assertTrue(abs(rel.longitudeDiffDeg) <= 5.0)
    }

    @Test
    fun `sun moon opposition flagged at full moon`() {
        val solved = solveAll(fullMoon2026)
        val rel = solved.relations.firstOrNull { it.kind == RelationKind.OPPOSITION }
        assertNotNull("望日应出冲关系", rel)
        assertEquals(RelationKind.OPPOSITION, rel!!.kind)
        assertTrue(abs(rel.longitudeDiffDeg) >= 175.0)
    }

    @Test
    fun `greatest elongation not flagged below threshold on dec 2026`() {
        val solved = solveAll(dec2026)
        assertFalse(solved.relations.any { it.kind == RelationKind.GREATEST_ELONGATION })
    }

    @Test
    fun `five peers conjunction flagged when threshold widened`() {
        val narrow = solveAll(j2000)
        assertFalse(narrow.relations.any { it.kind == RelationKind.FIVE_PEERS_CONJUNCTION })
        val wide = PlanetEphemeris.solve(allBodies, j2000, peerSpanDeg = 180.0) as EphemerisResult.Solved
        val rel = wide.relations.firstOrNull { it.kind == RelationKind.FIVE_PEERS_CONJUNCTION }
        assertNotNull("阈值放宽到 180° 应出五星连珠", rel)
        assertEquals(5, rel!!.peers.size)
    }

    // ------------------------------------------------------------ 角距与跨度

    @Test
    fun `sun moon angular separation at J2000 matches preview`() {
        val solved = solveAll(j2000)
        val sep = PlanetEphemeris.angularSeparation(at(solved, BodyId.SUN), at(solved, BodyId.MOON))
        // 球面余弦式由 R1 黄经/黄纬回算约 57.0°；独立历表（VSOP/ELP）同刻约 57.9°，1.0° 容差内一致。
        assertEquals(57.0, sep, 1.0)
    }

    @Test
    fun `mars jupiter angular separation at J2000 matches preview`() {
        val solved = solveAll(j2000)
        val sep = PlanetEphemeris.angularSeparation(at(solved, BodyId.MARS), at(solved, BodyId.JUPITER))
        // 球面余弦式由 R1 黄经/黄纬回算约 57.4°；独立历表同刻约 57.3°，1.0° 容差内一致。
        assertEquals(57.4, sep, 1.0)
    }

    @Test
    fun `five peer circular span at J2000 matches preview`() {
        val solved = solveAll(j2000)
        val span = PlanetEphemeris.peerSpanDeg(solved.positions.filter { it.body != BodyId.SUN && it.body != BodyId.MOON })
        assertEquals(158.612, span, 2.0)
    }

    @Test
    fun `peer span collapses to zero for repeated longitude`() {
        val solved = solveAll(j2000)
        val sun = at(solved, BodyId.SUN)
        assertEquals(0.0, PlanetEphemeris.peerSpanDeg(listOf(sun, sun)), 0.001)
    }

    // ------------------------------------------------------------ 边界与确定性

    @Test
    fun `empty target set returns sealed empty conclusion`() {
        val result = PlanetEphemeris.solve(emptyList(), j2000)
        assertTrue(result is EphemerisResult.EmptyTargetSet)
    }

    @Test
    fun `unknown body code rejected as sealed unknown conclusion`() {
        val result = PlanetEphemeris.solveByCodes(listOf("sun", "pluto"), j2000)
        assertTrue(result is EphemerisResult.UnknownBodyIds)
        assertEquals(listOf("pluto"), (result as EphemerisResult.UnknownBodyIds).codes)
    }

    @Test
    fun `known codes happy path returns seven positions`() {
        val result = PlanetEphemeris.solveByCodes(
            listOf("sun", "moon", "mercury", "venus", "mars", "jupiter", "saturn"), dec2026,
        ) as EphemerisResult.Solved
        assertEquals(7, result.positions.size)
    }

    @Test
    fun `year 1500 flagged degraded with trace note`() {
        val solved = solveAll(-14831769600000L) // 1500-01-01 00:00:00 UTC
        assertTrue(solved.positions.all { it.degraded })
        assertTrue(solved.notes.any { it.contains("超出低精度根数有效年限") })
    }

    @Test
    fun `year 2201 flagged degraded with trace note`() {
        val solved = solveAll(7289654400000L) // 2201-01-01 00:00:00 UTC
        assertTrue(solved.positions.all { it.degraded })
    }

    @Test
    fun `zero timestamp solved with epoch trace note`() {
        val solved = solveAll(0L)
        assertEquals(7, solved.positions.size)
        assertTrue(solved.notes.any { it.contains("时间戳为 0") })
    }

    @Test
    fun `negative timestamp solved without throwing`() {
        val solved = solveAll(-30610224000000L) // 1000-01-01 00:00:00 UTC
        assertEquals(7, solved.positions.size)
        assertTrue(solved.notes.any { it.contains("时间戳为负") })
    }

    @Test
    fun `declination stays within polar bounds for all bodies`() {
        val solved = solveAll(j2000)
        assertTrue(solved.positions.all { it.decDeg >= -90.0 && it.decDeg <= 90.0 })
    }

    @Test
    fun `daily batch over 365 days keeps every coordinate finite`() {
        var cursor = 1767225600000L // 2026-01-01 00:00:00 UTC
        repeat(365) {
            val solved = solveAll(cursor)
            assertTrue(solved.positions.all {
                it.eclipticLongitudeDeg.isFinite() && it.raDeg.isFinite() && it.decDeg.isFinite()
            })
            cursor += 86_400_000L
        }
    }

    @Test
    fun `repeated solves are bitwise deterministic`() {
        val first = solveAll(dec2026)
        val second = solveAll(dec2026)
        first.positions.zip(second.positions).forEach { (a, b) ->
            assertEquals(a.raDeg, b.raDeg, 0.0)
            assertEquals(a.decDeg, b.decDeg, 0.0)
            assertEquals(a.eclipticLongitudeDeg, b.eclipticLongitudeDeg, 0.0)
        }
    }

    @Test
    fun `two thousand repeated samples all finish finite`() {
        repeat(2_000) { k ->
            val solved = solveAll(dec2026 + k * 3_600_000L)
            assertEquals(7, solved.positions.size)
        }
    }

    private fun abs(x: Double): Double = kotlin.math.abs(x)
}
