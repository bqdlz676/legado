package io.legado.app.core.anomaly

import io.legado.app.core.anomaly.AnomalyDirector.AnomalyDirectorResult
import io.legado.app.core.anomaly.AnomalyDirector.AnomalyRequest
import io.legado.app.core.anomaly.AnomalyDirector.AnomalyType
import io.legado.app.core.anomaly.AnomalyDirector.BodyInput
import io.legado.app.core.anomaly.AnomalyDirector.CutLayer
import io.legado.app.core.anomaly.AnomalyDirector.PerformanceTier
import io.legado.app.core.anomaly.AnomalyDirector.RejectionReason
import io.legado.app.core.anomaly.AnomalyDirector.SkyWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 异象演出编排内核单测（纯 JVM，不依赖平台界面框架运行时）。
 *
 * 锁定口径：三段关键帧齐全、段边界与档内时长逐档钉死；极盛 magLimit / fov 具体值可断言；
 * 复位快照逐字段等于演出前窗口；降档阶梯次序与裁层留痕；互斥拒入；同输入百次编排逐帧相等。
 * 测试只写不跑，执行留 B 段云端 CI。
 */
class AnomalyDirectorTest {

    /** 天体夹具：b1 赤经 100 / 赤纬 10，b2 赤经 120 / 赤纬 30；目标中心均值 (110, 20)。 */
    private fun bodies(): List<BodyInput> = listOf(
        BodyInput("b1", eclipticLonDeg = 100.0, eclipticLatDeg = 2.0, raDeg = 100.0, decDeg = 10.0),
        BodyInput("b2", eclipticLonDeg = 120.0, eclipticLatDeg = -2.0, raDeg = 120.0, decDeg = 30.0),
    )

    /** 窗口夹具：fov 60、1080×1920、blend 1.0、magLimit 6.5。 */
    private fun window(): SkyWindow = SkyWindow(
        centerRaDeg = 180.0, centerDecDeg = 20.0, fovDeg = 60.0,
        widthPx = 1080, heightPx = 1920, skyBlend = 1.0f, magLimit = 6.5f,
    )

    private fun request(
        tier: PerformanceTier = PerformanceTier.HEAVY,
        type: AnomalyType = AnomalyType.KEXING,
        alreadyPlaying: Boolean = false,
        lowEndDevice: Boolean = false,
        budgetOverrun: Boolean = false,
        bodies: List<BodyInput> = bodies(),
        window: SkyWindow = window(),
        overrideDurationMs: Long? = null,
    ): AnomalyRequest = AnomalyRequest(
        type = type,
        bodies = bodies,
        tier = tier,
        window = window,
        lowEndDevice = lowEndDevice,
        budgetOverrun = budgetOverrun,
        alreadyPlaying = alreadyPlaying,
        selectedId = "star-antares",
        overrideDurationMs = overrideDurationMs,
    )

    private fun requireReady(result: AnomalyDirectorResult) =
        (result as AnomalyDirectorResult.Ready).timeline

    private fun requireRejected(result: AnomalyDirectorResult): RejectionReason {
        assertTrue("应落 Rejected，实得 $result", result is AnomalyDirectorResult.Rejected)
        return (result as AnomalyDirectorResult.Rejected).reason
    }

    @Test
    fun `heavy timeline carries five ordered keyframes`() {
        val timeline = requireReady(AnomalyDirector.build(request()))
        assertEquals("关键帧条数", 5, timeline.keyframes.size)
        val offsets = timeline.keyframes.map { it.offsetMs }
        assertEquals("时刻严格递增", offsets, offsets.sorted())
    }

    @Test
    fun `light tier total duration is 3600 ms`() {
        val timeline = requireReady(AnomalyDirector.build(request(PerformanceTier.LIGHT)))
        assertEquals(3_600L, timeline.totalDurationMs)
    }

    @Test
    fun `medium tier total duration is 4800 ms`() {
        val timeline = requireReady(AnomalyDirector.build(request(PerformanceTier.MEDIUM)))
        assertEquals(4_800L, timeline.totalDurationMs)
    }

    @Test
    fun `heavy tier total duration is 6000 ms`() {
        val timeline = requireReady(AnomalyDirector.build(request()))
        assertEquals(6_000L, timeline.totalDurationMs)
    }

    @Test
    fun `heavy segment boundaries are 2000 4000 6000`() {
        val timeline = requireReady(AnomalyDirector.build(request()))
        assertEquals(2_000L, timeline.openingMs)
        assertEquals(4_000L, timeline.climaxMs)
        assertEquals(6_000L, timeline.closingMs)
        assertEquals(timeline.closingMs, timeline.totalDurationMs)
    }

    @Test
    fun `climax magLimit per tier matches profile`() {
        val heavy = requireReady(AnomalyDirector.build(request(PerformanceTier.HEAVY)))
        val medium = requireReady(AnomalyDirector.build(request(PerformanceTier.MEDIUM)))
        val light = requireReady(AnomalyDirector.build(request(PerformanceTier.LIGHT)))
        assertEquals(11.5f, heavy.keyframes[2].magLimit)
        assertEquals(10.0f, medium.keyframes[2].magLimit)
        assertEquals(9.0f, light.keyframes[2].magLimit)
    }

    @Test
    fun `heavy climax fov zooms to 60 times 0_60`() {
        val timeline = requireReady(AnomalyDirector.build(request()))
        assertEquals(36.0, timeline.keyframes[2].fovDeg, 1.0e-9)
    }

    @Test
    fun `opening frame keeps snapshot blend and magLimit`() {
        val timeline = requireReady(AnomalyDirector.build(request()))
        val first = timeline.keyframes.first()
        assertEquals(1.0f, first.skyBlend)
        assertEquals(6.5f, first.magLimit)
    }

    @Test
    fun `reset snapshot equals pre-show window field by field`() {
        val req = request()
        val timeline = requireReady(AnomalyDirector.build(req))
        val snap = timeline.reset
        assertEquals("star-antares", snap.selectedId)
        assertEquals(req.window.centerRaDeg, snap.centerRaDeg, 1.0e-9)
        assertEquals(req.window.centerDecDeg, snap.centerDecDeg, 1.0e-9)
        assertEquals(req.window.fovDeg, snap.fovDeg, 1.0e-9)
        assertEquals(req.window.skyBlend, snap.skyBlend)
        assertEquals(req.window.magLimit, snap.magLimit)
    }

    @Test
    fun `highlight ids cover every body and pulse targets first body`() {
        val timeline = requireReady(AnomalyDirector.build(request()))
        assertEquals(setOf("b1", "b2"), timeline.keyframes[2].highlightIds)
        assertEquals(setOf("b1"), timeline.keyframes[2].pulseIds)
    }

    @Test
    fun `arrive frame centers on mean body coordinates`() {
        val timeline = requireReady(AnomalyDirector.build(request()))
        val arrive = timeline.keyframes[1]
        assertEquals(110.0, arrive.centerRaDeg, 1.0e-9)
        assertEquals(20.0, arrive.centerDecDeg, 1.0e-9)
    }

    @Test
    fun `closing frame restores center fov and clears highlight`() {
        val timeline = requireReady(AnomalyDirector.build(request()))
        val end = timeline.keyframes.last()
        assertEquals(180.0, end.centerRaDeg, 1.0e-9)
        assertEquals(20.0, end.centerDecDeg, 1.0e-9)
        assertEquals(60.0, end.fovDeg, 1.0e-9)
        assertEquals(emptySet<String>(), end.highlightIds)
        assertEquals(emptySet<String>(), end.pulseIds)
    }

    @Test
    fun `second request while playing is rejected by mutex`() {
        val reason = requireRejected(AnomalyDirector.build(request(alreadyPlaying = true)))
        assertEquals(RejectionReason.ALREADY_PLAYING, reason)
    }

    @Test
    fun `empty body list is rejected as insufficient bodies`() {
        val reason = requireRejected(AnomalyDirector.build(request(bodies = emptyList())))
        assertEquals(RejectionReason.EMPTY_BODIES, reason)
    }

    @Test
    fun `missing ephemeris coordinate is rejected`() {
        val broken = listOf(
            BodyInput("b1", 100.0, 2.0, Double.NaN, 10.0),
        )
        val reason = requireRejected(AnomalyDirector.build(request(bodies = broken)))
        assertEquals(RejectionReason.MISSING_COORDINATES, reason)
    }

    @Test
    fun `zero fov is rejected`() {
        val bad = window().copy(fovDeg = 0.0)
        val reason = requireRejected(AnomalyDirector.build(request(window = bad)))
        assertEquals(RejectionReason.FOV_OUT_OF_RANGE, reason)
    }

    @Test
    fun `one hundred eighty fov is rejected`() {
        val bad = window().copy(fovDeg = 180.0)
        val reason = requireRejected(AnomalyDirector.build(request(window = bad)))
        assertEquals(RejectionReason.FOV_OUT_OF_RANGE, reason)
    }

    @Test
    fun `zero viewport dimension is rejected`() {
        val bad = window().copy(widthPx = 0)
        val reason = requireRejected(AnomalyDirector.build(request(window = bad)))
        assertEquals(RejectionReason.VIEWPORT_ZERO, reason)
    }

    @Test
    fun `zero override duration is rejected`() {
        val reason = requireRejected(AnomalyDirector.build(request(overrideDurationMs = 0L)))
        assertEquals(RejectionReason.ZERO_DURATION, reason)
    }

    @Test
    fun `non finite snapshot center is rejected`() {
        val bad = window().copy(centerRaDeg = Double.POSITIVE_INFINITY)
        val reason = requireRejected(AnomalyDirector.build(request(window = bad)))
        assertEquals(RejectionReason.NON_FINITE_SNAPSHOT, reason)
    }

    @Test
    fun `low end device cuts layers along meteor dust mag galaxy ladder`() {
        val timeline = requireReady(AnomalyDirector.build(request(lowEndDevice = true)))
        val layers = timeline.trimmed.map { it.layer }
        assertEquals(
            listOf(CutLayer.METEOR, CutLayer.DUST, CutLayer.MAG_LIMIT, CutLayer.GALAXY),
            layers,
        )
        assertEquals(1, timeline.trimmed[0].step)
        assertEquals(4, timeline.trimmed[3].step)
        val climax = timeline.keyframes[2]
        assertTrue(!climax.meteorOn && !climax.dustOn && !climax.galaxyOn)
        assertEquals(9.0f, climax.magLimit)
    }

    @Test
    fun `budget overrun follows same ladder and keeps body highlight`() {
        val timeline = requireReady(AnomalyDirector.build(request(budgetOverrun = true)))
        assertEquals(4, timeline.trimmed.size)
        val climax = timeline.keyframes[2]
        assertEquals(setOf("b1", "b2"), climax.highlightIds)
        assertEquals(setOf("b1"), climax.pulseIds)
    }

    @Test
    fun `clean medium keeps all layers and leaves trimmed empty`() {
        val timeline = requireReady(AnomalyDirector.build(request(PerformanceTier.MEDIUM)))
        assertTrue(timeline.trimmed.isEmpty())
        val climax = timeline.keyframes[2]
        assertTrue(climax.meteorOn && climax.dustOn && climax.galaxyOn)
    }

    @Test
    fun `downgraded timeline differs from clean one in layer mag and trimmed list`() {
        val clean = requireReady(AnomalyDirector.build(request()))
        val cut = requireReady(AnomalyDirector.build(request(lowEndDevice = true)))
        assertTrue(clean.keyframes[2].meteorOn != cut.keyframes[2].meteorOn)
        assertTrue(clean.keyframes[2].magLimit != cut.keyframes[2].magLimit)
        assertTrue(clean.trimmed != cut.trimmed)
    }

    @Test
    fun `fast forward rate drops with heavier tier`() {
        val light = requireReady(AnomalyDirector.build(request(PerformanceTier.LIGHT)))
        val medium = requireReady(AnomalyDirector.build(request(PerformanceTier.MEDIUM)))
        val heavy = requireReady(AnomalyDirector.build(request()))
        assertEquals(1.5, light.fastForwardRate, 1.0e-9)
        assertEquals(1.25, medium.fastForwardRate, 1.0e-9)
        assertEquals(1.0, heavy.fastForwardRate, 1.0e-9)
    }

    @Test
    fun `text keys are ascii keys without display sentence`() {
        val timeline = requireReady(AnomalyDirector.build(request(type = AnomalyType.RISHI)))
        assertTrue(timeline.keyframes[0].textKey.endsWith(".opening"))
        assertTrue(timeline.keyframes[2].textKey.endsWith(".climax"))
        assertTrue(timeline.keyframes.last().textKey.endsWith(".closing"))
        timeline.keyframes.forEach { frame ->
            assertTrue(frame.textKey.matches(Regex("[a-z0-9._]+")))
        }
    }

    @Test
    fun `override duration rescales three segments proportionally`() {
        val timeline = requireReady(AnomalyDirector.build(request(overrideDurationMs = 2_400L)))
        assertEquals(2_400L, timeline.totalDurationMs)
        assertEquals(800L, timeline.openingMs)
        assertEquals(1_600L, timeline.climaxMs)
    }

    @Test
    fun `spec rhythm constants match frozen values`() {
        assertEquals(1_200L, AnomalyDirector.PULSE_PERIOD_MS)
        assertEquals(60L, AnomalyDirector.PRESS_ZOOM_MS)
        assertEquals(1.6, AnomalyDirector.PRESS_ZOOM_SCALE, 1.0e-9)
        assertEquals(800L, AnomalyDirector.VIEW_SWITCH_MS)
    }

    @Test
    fun `one hundred repeated builds are frame for frame identical`() {
        val first = requireReady(AnomalyDirector.build(request()))
        repeat(99) {
            val again = requireReady(AnomalyDirector.build(request()))
            assertEquals(first, again)
        }
    }

    @Test
    fun `selected id never appears inside frames and survives reset`() {
        val timeline = requireReady(AnomalyDirector.build(request()))
        assertEquals("star-antares", timeline.reset.selectedId)
        timeline.keyframes.forEach { frame ->
            assertTrue(frame.highlightIds.isEmpty() || frame.highlightIds.first() != "star-antares")
        }
    }
}
