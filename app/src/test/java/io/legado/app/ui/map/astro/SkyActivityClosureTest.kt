package io.legado.app.ui.map.astro

import io.legado.app.core.chronicle.GanzhiCosmoAdvisor
import io.legado.app.core.chronicle.GanzhiCosmoContract
import io.legado.app.core.chronicle.JieqiSolver
import io.legado.app.core.chronicle.JieqiSolverContract
import io.legado.app.core.chronicle.SexagenaryCycleAdvisor
import io.legado.app.core.chronicle.SexagenaryCycleContract
import io.legado.app.ui.map.globe.astro.StarField
import io.legado.app.ui.map.globe.astro.contract.CameraYawPitch
import io.legado.app.ui.map.globe.astro.contract.ObserverLatLon
import io.legado.app.ui.map.globe.astro.contract.SkyFrame
import io.legado.app.ui.map.globe.astro.contract.SkyParams
import io.legado.app.ui.map.globe.astro.contract.SkyViewMode
import io.legado.app.ui.map.globe.astro.data.StarCatalog
import io.legado.app.ui.map.globe.astro.data.StarStore
import io.legado.app.ui.map.globe.astro.proj.StarProjectionSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/**
 * W906 星空闭环接线验收（纯 JVM，不碰 Android / Compose / 资产 / 网络）。
 *
 * 覆盖三条闭环口径：
 *  - 给定时间 + 经纬：内置夹具星表经投影行星源取到可见星，颗数落 [0, 目录规模]；
 *  - 视角变化：同一批星在不同偏航下的屏幕投影位置 / 可见性发生变化（投影随姿态走，
 *    不是固定散点）；
 *  - 节气边界：四立二分二至锚黄经落对应节气序位；越量程时间戳落 InsufficientData，
 *    不就近夹取；年干支 / 月建经 core 公开方法解析到确定结论。
 *
 * 每条用例注释写明「改坏会红在哪一行」。
 */
class SkyActivityClosureTest {

    private companion object {
        /** 视口口径：540×960，与既有投影测试同画幅。 */
        const val VIEW_W = 540f
        const val VIEW_H = 960f
        const val OBSERVER_LAT = 34.34
        const val OBSERVER_LON = 108.94
        const val LST_DEG = 0.0
    }

    /** 投影出口夹具：顺序收集可见星标量，不接 Android 缓冲。 */
    private class Sink : StarProjectionSource.ProjectionSink {
        val xs = ArrayList<Float>()
        val ys = ArrayList<Float>()
        val mags = ArrayList<Float>()
        val ids = ArrayList<Long>()
        val count: Int get() = ids.size

        override fun add(px: Float, py: Float, mag: Float, id: Long, colorBv: Double) {
            xs += px; ys += py; mags += mag; ids += id
        }
    }

    private fun l0Row(id: Long, ra: String, dec: String, mag: String, bv: String): Array<String> =
        arrayOf(id.toString(), "TYC", ra, dec, mag, "", "", "", "", bv, "", "", "And")

    private fun store(vararg rows: Array<String>): StarStore =
        StarStore(StarCatalog.parseRows(rows.toList()))

    private fun heavenFrame(yaw: Double): SkyFrame = SkyFrame(
        mode = SkyViewMode.SKY_HEAVEN,
        cameraYawPitch = CameraYawPitch(yawDeg = yaw, pitchDeg = 0.0),
        observerLatLon = ObserverLatLon(OBSERVER_LAT, OBSERVER_LON),
        siderealTimeDeg = LST_DEG,
        magLimit = SkyParams.MAG_BRIGHT_ENTITY,
    )

    // ── 用例①：给定时间 + 经纬，星表取到 N 颗可见星 ──────────────────────────────

    /**
     * 夹具三颗亮星（前半球两颗、背面一颗）；投影后可见颗数必须 > 0 且不超过目录规模。
     * 改坏推演：投影源接错目录 / 星等上限裁光全部星 → visible = 0，第一条断言红；
     * 出口缓冲扩容丢星 → visible 与 sink.count 不一致，第二条断言红。
     */
    @Test
    fun `给定时间与经纬 星表投影取到可见星且不越目录规模`() {
        val s = store(
            l0Row(1001, "20.0", "30.0", "1.0", "0.12"),
            l0Row(1002, "21.0", "-30.0", "2.0", "0.30"),
            l0Row(1003, "200.0", "10.0", "3.0", "0.40"),
        )
        assertEquals(3, s.size)

        val sink = Sink()
        val source = StarProjectionSource.fromFrame(heavenFrame(0.0), VIEW_W, VIEW_H, ObserverLatLon(OBSERVER_LAT, OBSERVER_LON))
        val visible = source.project(s, SkyParams.MAG_BRIGHT_ENTITY, sink)

        assertTrue("前半球亮星必须有可见投影", visible > 0)
        assertEquals("返回颗数与出口缓冲一致", visible, sink.count)
        assertTrue("可见颗数不得超过目录规模", sink.count <= s.size)
    }

    // ── 用例②：视角变化 → 投影坐标在屏内比例变化 ────────────────────────────────

    /**
     * 同一批星、同一画幅，偏航 0° 与 180° 两帧：屏幕 x 坐标均值必须发生可测偏移，
     * 或可见颗数发生翻转；两者都不变说明投影没跟相机姿态走（固定散点）。
     * 改坏推演：投影源忽略 yawDeg → 两帧 xs 逐位相同，均值差断言红。
     */
    @Test
    fun `视角偏航变化 投影位置或可见性随之改变`() {
        val s = store(
            l0Row(1001, "20.0", "30.0", "1.0", "0.12"),
            l0Row(1002, "21.0", "-30.0", "2.0", "0.30"),
            l0Row(1004, "90.0", "0.0", "2.5", "0.20"),
        )

        val sinkA = Sink()
        StarProjectionSource.fromFrame(heavenFrame(0.0), VIEW_W, VIEW_H, ObserverLatLon(OBSERVER_LAT, OBSERVER_LON))
            .project(s, SkyParams.MAG_BRIGHT_ENTITY, sinkA)
        val sinkB = Sink()
        StarProjectionSource.fromFrame(heavenFrame(180.0), VIEW_W, VIEW_H, ObserverLatLon(OBSERVER_LAT, OBSERVER_LON))
            .project(s, SkyParams.MAG_BRIGHT_ENTITY, sinkB)

        val meanA = if (sinkA.count == 0) 0f else sinkA.xs.average().toFloat()
        val meanB = if (sinkB.count == 0) 0f else sinkB.xs.average().toFloat()
        val moved = kotlin.math.abs(meanA - meanB) > 1f
        val flipped = sinkA.count != sinkB.count
        assertTrue("偏航 180° 后投影位置应偏移或可见星应翻转", moved || flipped)
    }

    // ── 用例③：节气判定边界（锚黄经序位 + 越量程拒绝）────────────────────────────

    /**
     * 二分二至锚黄经必须落对应节气序位：春分 0°→3、夏至 90°→9、秋分 180°→15、冬至 270°→21。
     * 改坏推演：立春锚点 / 步长 15° 口径被改 → 锚点序位错位，对应 assertEquals 红。
     */
    @Test
    fun `二分二至锚黄经归属对应节气序位`() {
        assertEquals(3, JieqiSolverContract.Contract.termIndexAt(0.0))
        assertEquals(9, JieqiSolverContract.Contract.termIndexAt(90.0))
        assertEquals(15, JieqiSolverContract.Contract.termIndexAt(180.0))
        assertEquals(21, JieqiSolverContract.Contract.termIndexAt(270.0))
    }

    /**
     * 越量程时间戳必须落 InsufficientData：不夹取到边界、不落默认节气。
     * 改坏推演：闸门被删 / 改为就近截断 → 结论变成 Resolved，本断言红。
     */
    @Test
    fun `时间戳越量程 节气求解拒绝而不臆断`() {
        val out = JieqiSolver.solve(
            utcMillis = Long.MIN_VALUE,
            zoneOffsetMinutes = 480,
            followLocalDay = true,
            snap = JieqiSolverContract.SnapRequest(enabled = false, radiusDeg = 0.0),
        )
        assertTrue("越量程必须落 InsufficientData", out is JieqiSolverContract.JieqiOutcome.InsufficientData)
    }

    // ── 用例④：年干支 / 月建经 core 公开方法解析 ────────────────────────────────

    /**
     * 2026 年正推干支 = 丙午、生肖马；公历 3 月节后建支 = 卯。
     * 改坏推演：锚点年 / 取模口径被改 → ganzhi 不等，第一条 assertEquals 红。
     */
    @Test
    fun `年干支与月建解析到确定结论`() {
        val yearOut = SexagenaryCycleAdvisor.resolveYear(2026)
        assertTrue(yearOut is SexagenaryCycleContract.CycleResult.Resolved)
        assertEquals("丙午", (yearOut as SexagenaryCycleContract.CycleResult.Resolved).ganzhi)
        assertEquals("马", yearOut.zodiac)

        val jian = GanzhiCosmoAdvisor.monthJian(month = 3, pastJieqi = true)
        assertTrue(jian is GanzhiCosmoContract.MonthJianResult.Resolved)
        assertEquals("卯", (jian as GanzhiCosmoContract.MonthJianResult.Resolved).branch)
    }

    // ── 用例⑤：程序化星空种子确定性（兜底路径可复现）───────────────────────────

    /**
     * 同种子两次实例化：星数、首星方向、大小与金标必须逐位一致；兜底散点可复现是单测
     * 与离线兜底的共同前提。改坏推演：种子被改成随机源 → 首星方向不等，断言红。
     */
    @Test
    fun `StarField 同种子实例确定性一致`() {
        val a = StarField()
        val b = StarField()
        assertEquals(a.stars.size, b.stars.size)
        assertEquals(a.stars.first().direction, b.stars.first().direction)
        assertEquals(a.stars.first().gold, b.stars.first().gold)
        assertEquals(a.stars.first().sizePx, b.stars.first().sizePx, 0f)
    }

    // ── 用例⑥：页面纯文案装配（节气 · 干支 · 月建三槽非空）──────────────────────

    /**
     * [SkyCosmoLabel.describe] 对正常瞬间三槽都给出可读文案；内核拒绝态也回落占位串，
     * 不返回 null / 空白。改坏推演：装配函数漏接某内核 → 对应槽位落「待定」以外的空值，
     * 非空断言红。
     */
    @Test
    fun `CosmoLabel 三槽文案均可读`() {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
        cal.set(2026, Calendar.DECEMBER, 7, 4, 0, 0)
        val label = SkyCosmoLabel.describe(cal.timeInMillis, 480)
        assertTrue(label.jieqi.isNotBlank())
        assertTrue(label.yearGanzhi.isNotBlank())
        assertTrue(label.monthJian.isNotBlank())
    }
}
