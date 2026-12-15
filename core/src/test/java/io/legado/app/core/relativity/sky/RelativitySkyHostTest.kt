package io.legado.app.core.relativity.sky

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/**
 * 第一人称天球内核纯 JVM 验收（R4 地面模式）。
 *
 * 验收锚点（docs/交接-相对论R2.md 第二节第 3 条 + 本单 hint）：
 * ① 天球按 az/el 落位，卫星位置随观测者经纬度与时刻变化（两个观测点断言出不同 az/el）；
 * ② 无传感器退回手动拖动，姿态可改，不出空白态；
 * ③ 过境倒计时按阈值口径算；无窗口给 NaN（展示层落「近期无过境」）；
 * ④ 离线根数 ≤7 天 OK、≤30 天 WARN、>30 天 LOW；纪元不可解析 UNKNOWN。
 */
class RelativitySkyHostTest {

    private val config = RelativitySkyConfig(
        projection = "spherical_altaz",
        fovDeg = 60.0,
        upAxis = "phoneY",
        sensorRequired = listOf("compass", "gyro"),
        fallbackNote = "无罗盘/陀螺仪时触屏拖动天球",
        initialAzDeg = 0.0,
        initialElDeg = 0.0,
        azPerScreenWidthDeg = 60.0,
        elPerScreenHeightDeg = 90.0,
        azWrapDeg = 360.0,
        elClampMin = -90.0,
        elClampMax = 90.0,
        defaultLat = 0.0,
        defaultLng = 0.0,
        defaultAltM = 0.0,
        defaultLabel = "赤道原点（专题演示默认点）",
        earthRadiusKm = 6378.137,
    )

    private val thresholds = PassThresholds(minElevationDeg = 10.0, sampleStepSec = 10, minDurationSec = 60)

    private val policy = StalenessPolicy(okDays = 7, warnDays = 30)

    private val stations = listOf(
        SkyStation("beijing", "北京站", 39.9042, 116.4074),
        SkyStation("equator", "赤道站", 0.0, 0.0),
        SkyStation("sydney", "悉尼站", -33.8688, 151.2093),
    )

    private fun epochIso(offsetDays: Int, utcMillis: Long): String {
        val cal = Calendar.getInstance(CalendarClocks.utc)
        cal.timeInMillis = utcMillis - offsetDays * 86_400_000L
        return String.format(
            "%04d-%02d-%02dT%02d:%02d:%02dZ",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH),
            cal.get(Calendar.HOUR_OF_DAY),
            cal.get(Calendar.MINUTE),
            cal.get(Calendar.SECOND),
        )
    }

    private fun satellite(
        id: String,
        epochISO: String?,
        windows: Map<String, List<PassWindow>> = emptyMap(),
    ): SkySatellite = SkySatellite(
        id = id,
        name = "测试星",
        nameEn = "TEST",
        epochISO = epochISO,
        altitudeKm = 400.0,
        inclinationDeg = 55.0,
        periodMin = 95.0,
        footprintRadiusKm = 1_200.0,
        subsats = listOf(
            SubsatPoint(0.0, 0.0, 0.0, 0.0),
            SubsatPoint(2_850.0, 20.0, 90.0, 90.0),
            SubsatPoint(5_700.0, 0.0, 180.0, 180.0),
        ),
        windows = windows,
    )

    // ── ① 两观测点 az/el 不同 ──

    @Test
    fun `two observers yield different az and el`() {
        val now = Calendar.getInstance(CalendarClocks.utc).timeInMillis
        val host = RelativitySkyHost(config, thresholds, policy, stations, listOf(satellite("iss", epochIso(0, now))))

        host.setLocation(39.9042, 116.4074, 0.0)
        val bj = host.frame(now).points.first()

        host.setLocation(0.0, 0.0, 0.0)
        val eq = host.frame(now).points.first()

        assertNotEquals(bj.azDeg, eq.azDeg, 1e-6)
        assertNotEquals(bj.elDeg, eq.elDeg, 1e-6)
        // 方位角落在 0–360，高度角夹在 -90~90。
        assertTrue(bj.azDeg in 0.0..360.0)
        assertTrue(eq.elDeg in -90.0..90.0)
    }

    // ── ② 无传感器退回手动拖动，姿态可改 ──

    @Test
    fun `manual drag changes device heading without sensor`() {
        val now = Calendar.getInstance(CalendarClocks.utc).timeInMillis
        val host = RelativitySkyHost(config, thresholds, policy, stations, listOf(satellite("iss", epochIso(0, now))))
        host.setSensorPose(available = false, 0.0, 0.0, 0.0)
        val before = host.frame(now).points.first().deviceAzDeg

        host.applyDrag(30.0, 0.0)
        val after = host.frame(now).points.first().deviceAzDeg

        assertFalse(host.frame(now).sensorAligned)
        assertNotEquals(before, after, 1e-6)
    }

    @Test
    fun `sensor pose overrides manual drag`() {
        val now = Calendar.getInstance(CalendarClocks.utc).timeInMillis
        val host = RelativitySkyHost(config, thresholds, policy, stations, listOf(satellite("iss", epochIso(0, now))))
        host.applyDrag(45.0, 0.0)
        host.setSensorPose(available = true, 180.0, 10.0, 0.0)
        val frame = host.frame(now)
        assertTrue(frame.sensorAligned)
        assertEquals(180.0, host.observer.headingDeg, 1e-6)
        assertEquals(10.0, host.observer.pitchDeg, 1e-6)
    }

    // ── ③ 过境倒计时 ──

    @Test
    fun `active window reports active and zero countdown`() {
        val now = Calendar.getInstance(CalendarClocks.utc).timeInMillis
        val windows = mapOf("equator" to listOf(PassWindow(0.0, 600.0, 45.0)))
        val host = RelativitySkyHost(
            config, thresholds, policy, stations,
            listOf(satellite("iss", epochIso(0, now), windows)),
        )
        // 周期内 tSec ≈ 0（epoch 对齐 now），落在 [0,600] 内。
        val pass = host.frame(now).passes.first()
        assertTrue(pass.active)
        assertEquals(0.0, pass.countdownSec, 1e-6)
    }

    @Test
    fun `upcoming window counts down remaining seconds`() {
        val now = Calendar.getInstance(CalendarClocks.utc).timeInMillis
        val windows = mapOf("equator" to listOf(PassWindow(1_200.0, 1_800.0, 42.0)))
        val host = RelativitySkyHost(
            config, thresholds, policy, stations,
            listOf(satellite("iss", epochIso(0, now), windows)),
        )
        val pass = host.frame(now).passes.first()
        assertFalse(pass.active)
        assertTrue(pass.countdownSec > 0.0)
        // epoch 截断到秒，tSec 含亚秒余量，倒计时落在 [1199,1200) 区间。
        assertTrue(pass.countdownSec in 1_199.0..1_200.0)
    }

    @Test
    fun `missing window yields NaN countdown for no-pass state`() {
        val now = Calendar.getInstance(CalendarClocks.utc).timeInMillis
        val host = RelativitySkyHost(
            config, thresholds, policy, stations,
            listOf(satellite("iss", epochIso(0, now), emptyMap())),
        )
        val pass = host.frame(now).passes.first()
        assertFalse(pass.active)
        assertTrue(pass.countdownSec.isNaN())
    }

    // ── ④ 时效档位 ──

    @Test
    fun `staleness bands ok warn low unknown`() {
        val now = Calendar.getInstance(CalendarClocks.utc).timeInMillis
        val ok = RelativitySkyHost(config, thresholds, policy, stations, listOf(satellite("iss", epochIso(3, now))))
        val warn = RelativitySkyHost(config, thresholds, policy, stations, listOf(satellite("iss", epochIso(10, now))))
        val low = RelativitySkyHost(config, thresholds, policy, stations, listOf(satellite("iss", epochIso(40, now))))
        val unknown = RelativitySkyHost(config, thresholds, policy, stations, listOf(satellite("iss", null)))

        assertEquals(Staleness.OK, ok.frame(now).staleness)
        assertEquals(Staleness.WARN, warn.frame(now).staleness)
        assertEquals(Staleness.LOW, low.frame(now).staleness)
        assertEquals(Staleness.UNKNOWN, unknown.frame(now).staleness)
    }

    // ── 兜底态：无数据不空白 ──

    @Test
    fun `empty satellite table reports missing frame without crashing`() {
        val now = Calendar.getInstance(CalendarClocks.utc).timeInMillis
        val host = RelativitySkyHost(config, thresholds, policy, stations, emptyList())
        val frame = host.frame(now)
        assertTrue(frame.missing)
        assertTrue(frame.points.isEmpty())
        assertTrue(frame.passes.isEmpty())
    }
}

/** 测试时钟小工具：固定 UTC 时区，避免本地时区把 epoch 解析偏一天。 */
private object CalendarClocks {
    val utc: java.util.TimeZone = java.util.TimeZone.getTimeZone("UTC")
}
