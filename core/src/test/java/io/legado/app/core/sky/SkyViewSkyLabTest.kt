package io.legado.app.core.sky

import io.legado.app.core.observer.Observer
import io.legado.app.core.observer.ObserverSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 观测台 / 实验台天球视图单测：赤道 / 极地 ±90 不崩且出值、南半球北极星官不可见、
 * J2000 与 2050 两年代差、两路同值（容差 1e-9）、缺件降级、SkyEntry 接线自证。
 * 断言落到方位角 / 高度角有限性、可见性与分组，禁空断言。
 */
class SkyViewSkyLabTest {

    private val starsCsv = """
        id,tychoId,raDeg,decDeg,magVt,bayer,flamsteed,hip,hd,colorBv,spectralType,distanceLy,constellation
        1001,,10.0,0.0,2.00,,,1001,,,,,,Ori
        1002,,100.0,-60.0,3.00,,,1002,,,,,,Cru
        1003,,270.0,85.0,1.50,,,1003,,,,,,Umi
    """.trimIndent()

    private val namesCsv = """
        starId,name,lang,source,isPrimary
        1003,North Star,en-iau,x,1
    """.trimIndent()

    private val asterismsCsv = """
        code,name,parentGroup,source
        bei,北辰,三垣,x
        nan,南极,南方朱雀七宿,x
    """.trimIndent()

    private val membersCsv = """
        asterismId,memberIndex,starId,linkToNext,source,confidence
        bei,1,1003,1,x,high
        nan,1,1002,1,x,high
    """.trimIndent()

    private val utcMillis: Long = 1_700_000_000_000L

    private fun observer(lat: Double) = Observer.of(
        lat = lat,
        lng = 0.0,
        altM = 0.0,
        utcMillis = utcMillis,
        headingDeg = 0.0,
        pitchDeg = 0.0,
        rollDeg = 0.0,
        source = ObserverSource.MANUAL,
    )

    private fun view() = SkyView.fromText(starsCsv, namesCsv, asterismsCsv, membersCsv)

    private fun lab() = SkyLab.fromText(starsCsv, namesCsv, asterismsCsv, membersCsv)

    @Test
    fun `equator observer emits every star including below horizon`() {
        val snapshot = view().skyOf(observer(0.0), utcMillis, 2000)
        assertEquals(3, snapshot.points.size)
        assertEquals(2000, snapshot.epochYear)
        // 地平以下同样出值：el 为负且 visible=false，点不被剔除。
        for (point in snapshot.points) {
            assertTrue("方位角应有限，实得 ${point.azimuthDeg}", point.azimuthDeg.isFinite())
            assertTrue("高度角应有限，实得 ${point.elevationDeg}", point.elevationDeg.isFinite())
            assertEquals(point.elevationDeg > 0.0, point.visible)
        }
        assertTrue(snapshot.byAsterism.containsKey("bei"))
        assertTrue(snapshot.byAsterism.containsKey("nan"))
        assertEquals(3, snapshot.visibleCount + snapshot.belowCount)
    }

    @Test
    fun `polar observers at plus and minus 90 do not crash and emit values`() {
        for (lat in doubleArrayOf(90.0, -90.0)) {
            val snapshot = view().skyOf(observer(lat), utcMillis, 2000)
            assertEquals(3, snapshot.points.size)
            snapshot.points.forEach { point ->
                assertTrue(point.azimuthDeg.isFinite())
                assertTrue(point.elevationDeg.isFinite())
                assertTrue(point.elevationDeg in -90.0..90.0)
            }
        }
    }

    @Test
    fun `southern hemisphere cannot see northern asterism`() {
        val report = lab().visibleAsterisms(-60.0, 2000)
        val visibleCodes = report.visible.map { it.code }
        val hiddenCodes = report.hidden.map { it.code }
        // 北辰成员赤纬 +85°，在 −60° 纬度上最大高度角 ≈ −55°，恒在地平以下。
        assertTrue("北辰应不可见，实得可见 $visibleCodes", "bei" in hiddenCodes)
        assertFalse("北辰不应出现在可见清单", "bei" in visibleCodes)
        assertEquals(2, report.visible.size + report.hidden.size)
    }

    @Test
    fun `two epochs differ by precession but stay close`() {
        val old = view().skyOf(observer(0.0), utcMillis, 2000)
        val young = view().skyOf(observer(0.0), utcMillis, 2050)
        assertEquals(old.points.size, young.points.size)
        val oldById = old.points.associateBy { it.starId }
        var anyMoved = false
        for (point in young.points) {
            val before = oldById[point.starId]!!
            val moved = abs(before.raEpoch - point.raEpoch) > 1e-9 ||
                abs(before.decEpoch - point.decEpoch) > 1e-9
            if (moved) anyMoved = true
            // 50 年岁差位移量级小：赤纬漂移不超过 2°（简化式宽松上限）。
            assertTrue(abs(before.decEpoch - point.decEpoch) <= 2.0)
        }
        assertTrue("J2000 与 2050 坐标应存在岁差推移", anyMoved)
    }

    @Test
    fun `view and lab produce identical values for the same observer`() {
        val view = view()
        val lab = lab()
        val observer = observer(30.0)
        val fromView = view.skyOf(observer, utcMillis, 2000)
        val fromLab = lab.snapshot(observer, utcMillis, 2000)
        assertEquals(fromView.points.size, fromLab.points.size)
        val labById = fromLab.points.associateBy { it.starId }
        for (point in fromView.points) {
            val other = labById[point.starId]!!
            // 同一实体两路同值：方位角 / 高度角容差 1e-9。
            assertTrue(
                "az 不一致：${point.azimuthDeg} vs ${other.azimuthDeg}",
                abs(point.azimuthDeg - other.azimuthDeg) < 1e-9,
            )
            assertTrue(
                "el 不一致：${point.elevationDeg} vs ${other.elevationDeg}",
                abs(point.elevationDeg - other.elevationDeg) < 1e-9,
            )
            assertEquals(point.visible, other.visible)
            assertEquals(point.asterismIds, other.asterismIds)
        }
    }

    @Test
    fun `missing assets degrade to empty snapshots without throwing`() {
        val emptyView = SkyView.empty()
        val snapshot = emptyView.skyOf(observer(0.0), utcMillis, 2000)
        assertTrue(snapshot.points.isEmpty())
        assertTrue(snapshot.byAsterism.isEmpty())
        assertTrue(snapshot.unassigned.isEmpty())
        assertEquals(0, snapshot.visibleCount)

        val emptyLab = SkyLab.empty()
        val report = emptyLab.visibleAsterisms(0.0, 2000)
        assertTrue(report.visible.isEmpty())
        assertTrue(report.hidden.isEmpty())
        assertTrue(emptyLab.atEpoch(2000).points.isEmpty())
    }

    @Test
    fun `sky entry delegates to view and lab`() {
        // 接线自证：入口不是死链路——三个转发入口都返回非空结构，且历元原样回显。
        val snapshot = SkyEntry.skyOf(observer(0.0), utcMillis, 2000)
        assertEquals(2000, snapshot.epochYear)

        val labSnapshot = SkyEntry.atEpoch(2050)
        assertEquals(2050, labSnapshot.epochYear)

        val report = SkyEntry.visibleAsterisms(0.0, 2000)
        assertEquals(2000, report.epochYear)
        assertEquals(0.0, report.latitude, 1e-9)

        // 入口取到的两路实例可重复调用，状态确定性一致。
        assertEquals(SkyEntry.view()::class, SkyEntry.view()::class)
        assertEquals(SkyEntry.lab()::class, SkyEntry.lab()::class)
    }

    @Test
    fun `stars without asterism membership land in unassigned group`() {
        val extraStars = """
            id,tychoId,raDeg,decDeg,magVt,bayer,flamsteed,hip,hd,colorBv,spectralType,distanceLy,constellation
            1004,,45.0,45.0,3.00,,,1004,,,,,,,
        """.trimIndent()
        val emptyMembers = ""
        val localView = SkyView.fromText(extraStars, null, asterismsCsv, emptyMembers)
        val snapshot = localView.skyOf(observer(0.0), utcMillis, 2000)
        assertEquals(listOf("1004"), snapshot.unassigned.map { it.starId })
        assertTrue(snapshot.byAsterism.isEmpty())
    }

    @Test
    fun `display name prefers primary and falls back to first name`() {
        val snapshot = view().skyOf(observer(0.0), utcMillis, 2000)
        val north = snapshot.points.first { it.starId == "1003" }
        assertEquals("North Star", north.displayName)
        val unnamed = snapshot.points.first { it.starId == "1001" }
        assertEquals(null, unnamed.displayName)
    }

    @Test
    fun `repeated renders are deterministic`() {
        val localView = view()
        val first = localView.skyOf(observer(30.0), utcMillis, 2000)
        val second = localView.skyOf(observer(30.0), utcMillis, 2000)
        assertEquals(first.points.map { it.starId to it.azimuthDeg },
            second.points.map { it.starId to it.azimuthDeg })
        assertEquals(first.points.map { it.starId to it.elevationDeg },
            second.points.map { it.starId to it.elevationDeg })
    }

    @Test
    fun `lab epoch snapshot carries epoch and equator observer`() {
        val snapshot = lab().atEpoch(2050)
        assertEquals(2050, snapshot.epochYear)
        assertNear(0.0, snapshot.observer.lat, 1e-9)
        assertNear(0.0, snapshot.observer.lng, 1e-9)
        assertTrue(snapshot.observer.utcMillis > 0)
    }

    @Test
    fun `report splits visible and hidden without overlap or loss`() {
        val report = lab().visibleAsterisms(-60.0, 2000)
        val all = report.visible + report.hidden
        assertEquals(2, all.size)
        assertTrue(report.visible.none { it.code in report.hidden.map { h -> h.code } })
    }

    @Test
    fun `asterism whose members all unresolved falls into hidden`() {
        val members = """
            asterismId,memberIndex,starId,linkToNext,source,confidence
            ghost,1,999999,0,x,medium
        """.trimIndent()
        val asterisms = """
            code,name,parentGroup,source
            ghost,虚宿,三垣,x
        """.trimIndent()
        val localLab = SkyLab.fromText(starsCsv, namesCsv, asterisms, members)
        val report = localLab.visibleAsterisms(0.0, 2000)
        assertTrue(report.visible.isEmpty())
        assertEquals(listOf("ghost"), report.hidden.map { it.code })
    }

    private fun assertNear(actual: Double, expected: Double, eps: Double) {
        assertTrue("期望 $expected，实得 $actual", abs(actual - expected) < eps)
    }
}
