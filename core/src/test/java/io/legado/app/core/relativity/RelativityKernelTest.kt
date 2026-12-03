package io.legado.app.core.relativity

import io.legado.app.core.relativity.ClockPairDrift.ClockPairDriftRequest
import io.legado.app.core.relativity.LabAnchors.AnchorSatelliteRecord
import io.legado.app.core.relativity.LabAnchors.AnchorCheck
import io.legado.app.core.relativity.LabAnchors.LabAnchorExpectation
import io.legado.app.core.relativity.RelativityLabCurve.LabPoint
import io.legado.app.core.relativity.RelativityStageDirector.SatelliteClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 相对论四段演化内核单测（纯 JVM，不依赖平台界面框架运行时）。
 *
 * 锁定口径：四段推进 / 回退与端点钳制；帧数值取自输入 clock 而非内核重算；SR+GR+偏心≈net；
 * 双钟漂移序列单调与量级（GPS 一日 ≈38.45 μs、ISS 一日 ≈−24.7 μs）；phonePpm 与相对论项
 * 严格分离；lab 插值端点与锚点一致；临界高度二分复现解析解 1 km 内；缺数据落兜底帧不崩溃。
 * 测试只写不跑，执行留 B 段云端 CI。
 */
class RelativityKernelTest {

    // ── 夹具：取自 satellites.json / lab.json 实测值 ──

    /** GPS：SR −7.2087，GR +45.6608，净 +38.4521，偏心 0。 */
    private val gpsClock = SatelliteClock(
        refSrUsPerDay = -7.2087,
        refGrUsPerDay = 45.6608,
        refNetUsPerDay = 38.4521,
        refEccTermUsPerDay = 0.0,
    )

    /** ISS：SR −28.2664，GR +3.5454，净 −24.7209，偏心 0。 */
    private val issClock = SatelliteClock(
        refSrUsPerDay = -28.2664,
        refGrUsPerDay = 3.5454,
        refNetUsPerDay = -24.7209,
        refEccTermUsPerDay = 0.0,
    )

    // ── 一、四段状态机 ──

    @Test
    fun `四段从地面推进到净差 段下标 1 到 4 帧值取自输入 clock`() {
        var state = RelativityStageDirector.initial("gps", gpsClock)
        val frames = (1..4).map {
            val frame = RelativityStageDirector.frame(state)
            state = RelativityStageDirector.advance(state)
            frame
        }

        assertEquals(1, frames[0].stageIndex)
        assertEquals(2, frames[1].stageIndex)
        assertEquals(3, frames[2].stageIndex)
        assertEquals(4, frames[3].stageIndex)

        // 地面段基准零；狭义段 = 输入 SR；广义段 = 输入 GR；净差段 = 输入 net。
        assertEquals(0.0, frames[0].valueUsPerDay.toDouble(), 1e-9)
        assertEquals(gpsClock.refSrUsPerDay, frames[1].valueUsPerDay, 1e-9)
        assertEquals(gpsClock.refGrUsPerDay, frames[2].valueUsPerDay, 1e-9)
        assertEquals(gpsClock.refNetUsPerDay, frames[3].valueUsPerDay, 1e-9)

        // 相邻差：地面 0；狭义 = SR；广义 = GR − SR；净差 = net − GR。
        assertEquals(0.0, frames[0].deltaFromPrevUsPerDay.toDouble(), 1e-9)
        assertEquals(gpsClock.refSrUsPerDay, frames[1].deltaFromPrevUsPerDay, 1e-9)
        assertEquals(gpsClock.refGrUsPerDay - gpsClock.refSrUsPerDay, frames[2].deltaFromPrevUsPerDay, 1e-9)
        assertEquals(gpsClock.refNetUsPerDay - gpsClock.refGrUsPerDay, frames[3].deltaFromPrevUsPerDay, 1e-9)
    }

    @Test
    fun `回退从净差退到地面 两端钳制不越界`() {
        var state = RelativityStageDirector.initial("gps", gpsClock)
        repeat(4) { state = RelativityStageDirector.advance(state) }
        assertEquals(4, RelativityStageDirector.frame(state).stageIndex)

        repeat(4) { state = RelativityStageDirector.retreat(state) }
        assertEquals(1, RelativityStageDirector.frame(state).stageIndex)

        // 已在首段再回退仍停首段；已在末段再推进仍停末段。
        state = RelativityStageDirector.retreat(state)
        assertEquals(1, RelativityStageDirector.frame(state).stageIndex)
        var top = RelativityStageDirector.initial("gps", gpsClock)
        repeat(5) { top = RelativityStageDirector.advance(top) }
        assertEquals(4, RelativityStageDirector.frame(top).stageIndex)
    }

    @Test
    fun `帧数值是搬运输入 不以内核公式重算第二套数`() {
        // 构造一组偏离典型值的 clock，断言帧逐字段等于入参，排除内核另算 SR/GR/net 的可能。
        val clock = SatelliteClock(refSrUsPerDay = -11.1, refGrUsPerDay = 22.2, refNetUsPerDay = 11.1, refEccTermUsPerDay = 0.3)
        val state = RelativityStageDirector.initial("galileo", clock)
        val frames = RelativityStageDirector.frames(state)
        assertEquals(clock.refSrUsPerDay, frames[1].valueUsPerDay, 1e-9)
        assertEquals(clock.refGrUsPerDay, frames[2].valueUsPerDay, 1e-9)
        assertEquals(clock.refNetUsPerDay, frames[3].valueUsPerDay, 1e-9)
    }

    @Test
    fun `自洽校验 GPS 通过 残差近零`() {
        val result = RelativityStageDirector.verifySelfConsistency(gpsClock)
        assertTrue(result is RelativityStageDirector.ConsistencyResult.Consistent)
    }

    @Test
    fun `自洽校验净差对不上 落 Inconsistent 不静默`() {
        val broken = SatelliteClock(refSrUsPerDay = -7.2, refGrUsPerDay = 45.6, refNetUsPerDay = 1.0, refEccTermUsPerDay = 0.0)
        val result = RelativityStageDirector.verifySelfConsistency(broken)
        assertTrue(result is RelativityStageDirector.ConsistencyResult.Inconsistent)
    }

    @Test
    fun `缺卫星 clock 为 null 出兜底帧 数值置零不崩溃`() {
        val state = RelativityStageDirector.initial("unknown_sat", null)
        val frame = RelativityStageDirector.frame(state)
        assertTrue(frame.missing)
        assertEquals(0.0, frame.valueUsPerDay.toDouble(), 1e-9)
        assertEquals(0.0, frame.deltaFromPrevUsPerDay.toDouble(), 1e-9)
        assertEquals("unknown_sat", frame.anchoredSatelliteId)

        val all = RelativityStageDirector.frames(state)
        assertEquals(4, all.size)
        assertTrue(all.all { it.missing })
    }

    // ── 二、双钟漂移 ──

    @Test
    fun `GPS 一日累计相对论漂移约 38 45 微秒 ISS 约负 24 7 微秒`() {
        val dayMillis = 86_400_000L
        val gps = ClockPairDrift.drift(ClockPairDriftRequest(0, dayMillis, dayMillis, gpsClock.refNetUsPerDay))
        assertEquals(gpsClock.refNetUsPerDay, gps.visibleRelativityDriftUs, 1e-6)

        val iss = ClockPairDrift.drift(ClockPairDriftRequest(0, dayMillis, dayMillis, issClock.refNetUsPerDay))
        assertEquals(issClock.refNetUsPerDay, iss.visibleRelativityDriftUs, 1e-6)
    }

    @Test
    fun `漂移序列单调 GPS 递增 ISS 递减`() {
        val span = 86_400_000L
        val gps = ClockPairDrift.drift(ClockPairDriftRequest(0, span, 10_000L, gpsClock.refNetUsPerDay))
        val gpsRel = gps.samples.map { it.satelliteRelativityDriftUs }
        assertTrue(gpsRel.zipWithNext { a, b -> b >= a }.all { it })

        val iss = ClockPairDrift.drift(ClockPairDriftRequest(0, span, 10_000L, issClock.refNetUsPerDay))
        val issRel = iss.samples.map { it.satelliteRelativityDriftUs }
        assertTrue(issRel.zipWithNext { a, b -> b <= a }.all { it })
    }

    @Test
    fun `phonePpm 单独一路 不与相对论项相加 卫星序列不受 ppm 影响`() {
        val span = 86_400_000L
        val withPpm = ClockPairDrift.drift(ClockPairDriftRequest(0, span, span, gpsClock.refNetUsPerDay, phonePpm = 20.0))
        val withoutPpm = ClockPairDrift.drift(ClockPairDriftRequest(0, span, span, gpsClock.refNetUsPerDay, phonePpm = 0.0))

        // 卫星相对论两路逐样本相等：ppm 不得进入卫星钟。
        assertEquals(
            withoutPpm.samples.map { it.satelliteRelativityDriftUs },
            withPpm.samples.map { it.satelliteRelativityDriftUs },
        )
        // 晶振一路：20 ppm × 86400 s = 1.728e6 μs（≈1.728 秒/日，与 observer_runtime 口径一致）。
        assertEquals(1_728_000.0, withPpm.phoneCrystalDriftUs, 1.0)
        assertEquals(withPpm.phoneCrystalDriftUs, withPpm.samples.last().groundClockDriftUs, 1e-9)
        // 无 ppm 时晶振一路为零。
        assertEquals(0.0, withoutPpm.phoneCrystalDriftUs.toDouble(), 1e-9)
    }

    @Test
    fun `一日相对论偏移低于肉眼阈值 判不可见`() {
        val gps = ClockPairDrift.drift(ClockPairDriftRequest(0, 86_400_000L, 86_400_000L, gpsClock.refNetUsPerDay))
        assertFalse(gps.visibleToNakedEye)
        assertEquals(ClockPairDrift.NAKED_EYE_THRESHOLD_US, gps.nakedEyeThresholdUs, 1e-9)
    }

    @Test
    fun `非法区间或步长 返回空序列零值兜底不崩溃`() {
        val reversed = ClockPairDrift.drift(ClockPairDriftRequest(100L, 0L, 10L, gpsClock.refNetUsPerDay))
        assertTrue(reversed.samples.isEmpty())
        assertEquals(0.0, reversed.visibleRelativityDriftUs.toDouble(), 1e-9)

        val badTick = ClockPairDrift.drift(ClockPairDriftRequest(0L, 1000L, 0L, gpsClock.refNetUsPerDay))
        assertTrue(badTick.samples.isEmpty())
        assertFalse(badTick.visibleToNakedEye)
    }

    // ── 三、实验室曲线 ──

    /** 内嵌扫描夹具：端点 + 临界高度附近三点 + 三档锚点（数值回源 lab.json / satellites.json）。 */
    private fun curve(): RelativityLabCurve = RelativityLabCurve(
        listOf(
            LabPoint(200.0, 7.7843, 2.597e-05, -29.1258, 1.8266, -27.2992),
            LabPoint(400.0, 7.6686, 2.558e-05, -28.2664, 3.5454, -24.7209),
            LabPoint(2400.0, 6.7386, 2.248e-05, -21.8262, 16.4257, -5.4004),
            LabPoint(2840.0, 6.5758, 2.193e-05, -20.7844, 18.5094, -2.275),
            LabPoint(3280.0, 6.4242, 2.143e-05, -19.8375, 20.4031, 0.5656),
            LabPoint(3720.0, 6.2827, 2.096e-05, -18.9731, 22.1319, 3.1587),
            LabPoint(20200.0, 3.8726, 1.292e-05, -7.2087, 45.6608, 38.4521),
            LabPoint(35786.0, 3.0747, 1.026e-05, -4.544, 50.9901, 46.4462),
            LabPoint(42000.0, 2.8704, 9.57e-06, -3.9603, 52.1575, 48.1971),
        ),
    )

    @Test
    fun `插值在锚点高度上与 satellites 数值逐位一致`() {
        val curve = curve()
        assertEquals(-24.7209, curve.netAt(400.0), 1e-4)
        assertEquals(38.4521, curve.netAt(20200.0), 1e-4)
        assertEquals(46.4462, curve.netAt(35786.0), 1e-4)
    }

    @Test
    fun `端点外钳制 不外推`() {
        val curve = curve()
        assertEquals(curve.netAt(200.0), curve.netAt(100.0), 1e-9)
        assertEquals(curve.netAt(42000.0), curve.netAt(50000.0), 1e-9)
    }

    @Test
    fun `临界高度二分复现解析解 误差小于 1 公里`() {
        val critical = curve().criticalAltitudeKm()
        assertTrue(critical.isFinite())
        // 解析解 h=R⊕/2 ≈ 3189.068 km；门禁 <1 km。
        assertTrue(abs(critical - 3189.068) < 1.0)
    }

    @Test
    fun `速度比 v 除 c 随高度递减 端点内插值落在量程`() {
        val curve = curve()
        val low = curve.speedRatioAt(200.0)
        val high = curve.speedRatioAt(42000.0)
        assertTrue(low > high)
        assertTrue(curve.speedRatioAt(20200.0) in high..low)
    }

    // ── 四、端点锚校验 ──

    @Test
    fun `三档锚点全部对齐 出 Match`() {
        val records = mapOf(
            "iss" to AnchorSatelliteRecord("iss", 400.0, issClock),
            "gps" to AnchorSatelliteRecord("gps", 20200.0, gpsClock),
            "beidou_geo" to AnchorSatelliteRecord(
                "beidou_geo", 35786.0,
                SatelliteClock(-4.544, 50.9901, 46.4462, 0.0),
            ),
        )
        val expectations = mapOf(
            "iss" to LabAnchorExpectation("iss", 400.0, -24.7209, -28.2664, 3.5454),
            "gps" to LabAnchorExpectation("gps", 20200.0, 38.4521, -7.2087, 45.6608),
            "beidou_geo" to LabAnchorExpectation("beidou_geo", 35786.0, 46.4462, -4.544, 50.9901),
        )
        val checks = LabAnchors.check(records, expectations)
        assertEquals(3, checks.size)
        assertTrue(checks.all { it is AnchorCheck.Match })
    }

    @Test
    fun `锚点字段分歧 落 Mismatch 写明分歧 缺记录落 Missing`() {
        val records = mapOf(
            "iss" to AnchorSatelliteRecord("iss", 400.0, issClock),
            // gps 记录缺失；beidou_geo 净差被改错。
            "beidou_geo" to AnchorSatelliteRecord(
                "beidou_geo", 35786.0,
                SatelliteClock(-4.544, 50.9901, 99.9, 0.0),
            ),
        )
        val expectations = mapOf(
            "iss" to LabAnchorExpectation("iss", 400.0, -24.7209, -28.2664, 3.5454),
            "gps" to LabAnchorExpectation("gps", 20200.0, 38.4521, -7.2087, 45.6608),
            "beidou_geo" to LabAnchorExpectation("beidou_geo", 35786.0, 46.4462, -4.544, 50.9901),
        )
        val byId = LabAnchors.check(records, expectations).associateBy {
            when (it) {
                is AnchorCheck.Match -> it.id
                is AnchorCheck.Mismatch -> it.id
                is AnchorCheck.Missing -> it.id
            }
        }
        assertTrue(byId["gps"] is AnchorCheck.Missing)
        assertTrue(byId["beidou_geo"] is AnchorCheck.Mismatch)
        assertTrue(byId["iss"] is AnchorCheck.Match)
    }

    // ── 小助手 ──

    private fun abs(v: Double): Double = kotlin.math.abs(v)
}
