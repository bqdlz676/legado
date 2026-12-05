package io.legado.app.core.layers

import io.legado.app.core.layers.PhenologyLineGeometry.REASON_BOTH_HEMISPHERE
import io.legado.app.core.layers.PhenologyLineGeometry.REASON_JIEQI_OUT_OF_RANGE
import io.legado.app.core.layers.PhenologyLineGeometry.REASON_NONFINITE
import io.legado.app.core.layers.PhenologyLineGeometry.REASON_PHASE_OUT_OF_RANGE
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * [PhenologyLineGeometry] 回归线 / 直射点 / 雪线 / 物候线几何与季相色带单测
 * （纯 JVM，只用 org.junit）。
 *
 * 锁定切片-27:374 直射公式、切片-27:432 节气黄经锚角、切片-27:317/318/323/324 色名档；
 * 节气越界 / 进度越界 / 非有限 / 双半球 / 步长 0 / 步长 >360 / 缩放档 0 / 南半球镜像 /
 * 雪线夹取 / 色名白名单 / 色带边界 / 稳定序 / 一万次确定性各有封闭分支。每条用例标注
 * 「改坏哪条生产规则会让它红」。
 */
class PhenologyLineGeometryTest {

    /** 夹具快捷求值；默认夏至交节、年份相位中性、北半球、缩放档 3、不分段。 */
    private fun geometryOf(
        jieqi: Int = 9,
        phase: Double = 0.0,
        yearPhase: Double? = 0.5,
        hemisphere: Hemisphere = Hemisphere.NORTH,
        zoomTier: Int = 3,
        step: Double? = null,
    ): PhenologyGeometry {
        val verdict = PhenologyLineGeometry.evaluate(jieqi, phase, yearPhase, hemisphere, zoomTier, step)
        return when (verdict) {
            is PhenologyGeometryVerdict.Resolved -> verdict.geometry
            is PhenologyGeometryVerdict.Degraded -> verdict.geometry
            is PhenologyGeometryVerdict.Rejected -> throw AssertionError("应为可出几何，实得 Rejected：${verdict.reason}")
        }
    }

    /** 取拒绝结论；非 Rejected 直接判失败，避免下游空指针掩盖拒绝原因。 */
    private fun rejectedOf(verdict: PhenologyGeometryVerdict): String = when (verdict) {
        is PhenologyGeometryVerdict.Rejected -> verdict.reason
        else -> throw AssertionError("应为 Rejected，实得：$verdict")
    }

    @Test
    fun `tropics are symmetric obliquity with gold token`() {
        // 红点：回归线纬度符号反了，或色名档 / 透明度对不上切片-27:317。
        val geo = geometryOf()
        val north = geo.tropics.first { it.key == "tropic.cancer" }
        val south = geo.tropics.first { it.key == "tropic.capricorn" }
        assertEquals("北回归线纬度", 23.44, north.latDeg, 0.01)
        assertEquals("南回归线纬度", -23.44, south.latDeg, 0.01)
        assertEquals("回归线 token", "brandGold", north.colorToken)
        assertEquals("回归线透明度", 0.35, north.alpha, 0.0001)
        assertTrue("回归线恒显示", north.show && south.show)
    }

    @Test
    fun `subsolar at summer solstice equals obliquity`() {
        // 红点：夏至直射点未抵北回归线，或公式用错倾角。
        val geo = geometryOf(jieqi = 9, phase = 0.0)
        assertEquals("夏至直射纬度", 23.44, geo.subsolarLatDeg, 0.01)
    }

    @Test
    fun `subsolar at winter solstice equals negative obliquity`() {
        // 红点：冬至直射点符号未取负。
        val geo = geometryOf(jieqi = 21, phase = 0.0)
        assertEquals("冬至直射纬度", -23.44, geo.subsolarLatDeg, 0.01)
    }

    @Test
    fun `subsolar at equinoxes near zero`() {
        // 红点：二分直射点未回赤道。
        val spring = geometryOf(jieqi = 3, phase = 0.0)
        val autumn = geometryOf(jieqi = 15, phase = 0.0)
        assertEquals("春分直射纬度", 0.0, spring.subsolarLatDeg, 0.01)
        assertEquals("秋分直射纬度", 0.0, autumn.subsolarLatDeg, 0.01)
    }

    @Test
    fun `subsolar stays within tropics for all terms and phases`() {
        // 红点：直射纬度越出回归线带（公式越界未夹取 / 黄经推算错）。
        for (jieqi in 0 until PhenologyLineGeometry.JIEQI_COUNT) {
            for (phase in listOf(0.0, 0.5, 1.0)) {
                val geo = geometryOf(jieqi = jieqi, phase = phase)
                assertTrue(
                    "节气 $jieqi 进度 $phase 直射点在回归线内",
                    geo.subsolarLatDeg >= -23.44 - 0.01 && geo.subsolarLatDeg <= 23.44 + 0.01,
                )
            }
        }
    }

    @Test
    fun `beginning of spring declination is still negative`() {
        // 红点：立春仍在冬至后，直射点应在南半球（δ<0）。
        val geo = geometryOf(jieqi = 0, phase = 0.0)
        assertTrue("立春直射点在南半球", geo.subsolarLatDeg < 0.0)
    }

    @Test
    fun `out of range jieqi index rejected`() {
        // 红点：越界节气序号被静默兜底成某一节气。
        val low = rejectedOf(PhenologyLineGeometry.evaluate(-1, 0.0, 0.5))
        val high = rejectedOf(PhenologyLineGeometry.evaluate(24, 0.0, 0.5))
        assertEquals(REASON_JIEQI_OUT_OF_RANGE, low)
        assertEquals(REASON_JIEQI_OUT_OF_RANGE, high)
    }

    @Test
    fun `phase outside unit interval rejected while endpoints resolve`() {
        // 红点：进度越界被夹取而未拒绝；或 0 / 1 端点被误拒。
        val before = rejectedOf(PhenologyLineGeometry.evaluate(9, -0.1, 0.5))
        val after = rejectedOf(PhenologyLineGeometry.evaluate(9, 1.2, 0.5))
        assertEquals(REASON_PHASE_OUT_OF_RANGE, before)
        assertEquals(REASON_PHASE_OUT_OF_RANGE, after)
        assertTrue("进度 0 可求值", PhenologyLineGeometry.evaluate(9, 0.0, 0.5) is PhenologyGeometryVerdict.Resolved)
        assertTrue("进度 1 可求值", PhenologyLineGeometry.evaluate(9, 1.0, 0.5) is PhenologyGeometryVerdict.Resolved)
    }

    @Test
    fun `nonfinite input rejected`() {
        // 红点：NaN / 无穷穿透进几何计算。
        val nan = rejectedOf(PhenologyLineGeometry.evaluate(9, Double.NaN, 0.5))
        val inf = rejectedOf(PhenologyLineGeometry.evaluate(9, 0.0, Double.POSITIVE_INFINITY))
        assertEquals(REASON_NONFINITE, nan)
        assertEquals(REASON_NONFINITE, inf)
    }

    @Test
    fun `zero longitude step yields single segment and flag`() {
        // 红点：步长 0 被当成正常步长死循环，或未留痕。
        val geo = geometryOf(step = 0.0)
        val line = geo.tropics.first()
        assertEquals("步长 0 退化为单段", 1, line.segments.size)
        assertTrue("未分段留痕", geo.flags.contains(GeometryFlag.NO_SEGMENTATION))
    }

    @Test
    fun `longitude step above 360 clamped to 360 with flag`() {
        // 红点：步长 >360 未夹取，或未打夹取标记。
        val geo = geometryOf(step = 720.0)
        assertEquals("超大步长退化为单段", 1, geo.tropics.first().segments.size)
        assertTrue("步长夹取留痕", geo.flags.contains(GeometryFlag.STEP_CLAMPED_TO_360))
    }

    @Test
    fun `normal step splits parallel into segments with pole to equator endpoints`() {
        // 红点：切段端点序列缺首末经线，或段数不对。
        val geo = geometryOf(step = 60.0)
        val segments = geo.tropics.first().segments
        assertEquals("60° 步长共 6 段", 6, segments.size)
        assertEquals("首段起点经线", -180.0, segments.first().start.lngDeg, 0.01)
        assertEquals("末段终点经线", 180.0, segments.last().end.lngDeg, 0.01)
    }

    @Test
    fun `zero zoom tier degrades and hides phenology front`() {
        // 红点：缩放档 0 仍显锋线，或未落 Degraded 留痕。
        val verdict = PhenologyLineGeometry.evaluate(9, 0.0, 0.5, Hemisphere.NORTH, 0, null)
        assertTrue("缩放档 0 落 Degraded", verdict is PhenologyGeometryVerdict.Degraded)
        val geo = (verdict as PhenologyGeometryVerdict.Degraded).geometry
        assertFalse("锋线在非法远档隐藏", geo.phenologyFront.show)
        assertTrue("缩放档 0 留痕", geo.flags.contains(GeometryFlag.ZERO_ZOOM_TIER))
    }

    @Test
    fun `both hemispheres requested rejected`() {
        // 红点：双半球被静默按某一半球出几何。
        val reason = rejectedOf(PhenologyLineGeometry.evaluate(9, 0.0, 0.5, Hemisphere.BOTH))
        assertEquals(REASON_BOTH_HEMISPHERE, reason)
    }

    @Test
    fun `southern hemisphere mirrors latitude and reverses season`() {
        // 红点：南半球未取镜像负号，或季节未相反（冬夏雪线偏移方向判反）。
        val north = geometryOf(jieqi = 21, hemisphere = Hemisphere.NORTH)
        val south = geometryOf(jieqi = 21, hemisphere = Hemisphere.SOUTH)
        assertTrue("北半球雪线为正", (north.snowline?.latDeg ?: 0.0) > 0.0)
        assertTrue("南半球雪线为负", (south.snowline?.latDeg ?: 0.0) < 0.0)
        assertTrue("冬至南半球为夏，雪线更靠极地", kotlin.math.abs(south.snowline!!.latDeg) > kotlin.math.abs(north.snowline!!.latDeg))
        assertTrue("南半球锋线取负", south.phenologyFront.latDeg < 0.0)
    }

    @Test
    fun `clamp latitude holds within plus minus ninety and flags out of range`() {
        // 红点：越界纬度未夹取，或夹取后未留痕。
        val high = PhenologyLineGeometry.clampLatitude(95.0)
        val low = PhenologyLineGeometry.clampLatitude(-100.0)
        val mid = PhenologyLineGeometry.clampLatitude(30.0)
        assertEquals("越北夹到 90", 90.0, high.latDeg, 0.01)
        assertTrue("越北留痕", high.outOfRange)
        assertEquals("越南夹到 -90", -90.0, low.latDeg, 0.01)
        assertTrue("越南留痕", low.outOfRange)
        assertFalse("温带不夹取", mid.outOfRange)
    }

    @Test
    fun `line color tokens are spec names and band names come from cover types`() {
        // 红点：自造裸色值 / 新造色名档，或引用了白名单外 token。
        val geo = geometryOf()
        val lines = geo.tropics + listOfNotNull(geo.snowline, geo.phenologyFront)
        lines.forEach { line ->
            assertTrue("token 在白名单：${line.colorToken}", PhenologyLineGeometry.SPEC_TOKENS.contains(line.colorToken))
            assertFalse("禁裸色值", line.colorToken.contains("#"))
        }
        val coverNames = CoverType.values().map { it.colorName }.toSet()
        geo.bands.forEach { band ->
            assertTrue("地貌色名来自覆盖类型：${band.surfaceColorName}", coverNames.contains(band.surfaceColorName))
        }
    }

    @Test
    fun `bands ordered pole to equator with valid boundaries and weights`() {
        // 红点：色带纬区上下界颠倒、越界权重，或排序不是极地向赤道。
        val geo = geometryOf()
        for (band in geo.bands) {
            assertTrue("纬区下界 ≤ 上界", band.latAbsMin <= band.latAbsMax)
            assertTrue("权重 ∈ [0,1]", band.transitionWeight in 0.0..1.0)
            assertEquals("色带所属半球", Hemisphere.NORTH, band.side)
        }
        for (i in 1 until geo.bands.size) {
            assertTrue("按绝对值由极地向赤道递减", geo.bands[i - 1].latAbsMax >= geo.bands[i].latAbsMin)
        }
    }

    @Test
    fun `repeated evaluation is deterministic and stable order`() {
        // 红点：同输入两次求值不一致（帧内随机 / 全局状态泄漏），或列表序漂移。
        val first = geometryOf(jieqi = 10, phase = 0.4)
        val second = geometryOf(jieqi = 10, phase = 0.4)
        assertEquals("两次求值全等", first, second)
        var probe = first
        repeat(10000) {
            probe = geometryOf(jieqi = 10, phase = 0.4)
        }
        assertEquals("一万次求值后仍与首值全等", first, probe)
        assertEquals("回归线稳定序：北在前", "tropic.cancer", probe.tropics.first().key)
    }

    @Test
    fun `missing year phase degrades with neutral fallback`() {
        // 红点：年份相位缺省被当成非法拒绝，或未打缺省标记。
        val verdict = PhenologyLineGeometry.evaluate(9, 0.0, null, Hemisphere.NORTH, 3, null)
        assertTrue("缺年份相位落 Degraded", verdict is PhenologyGeometryVerdict.Degraded)
        val geo = (verdict as PhenologyGeometryVerdict.Degraded).geometry
        assertTrue("缺年份相位留痕", geo.flags.contains(GeometryFlag.MISSING_YEAR_PHASE))
        assertTrue("中性口径仍出雪线纬线", geo.snowline != null)
    }

    @Test
    fun `front line carries key latitude and visibility flag`() {
        // 红点：锋线缺名称键 / 纬度 / 显示档，或纬度越出地球范围。
        val geo = geometryOf()
        val front = geo.phenologyFront
        assertEquals("锋线名称键", "phenology.front", front.key)
        assertTrue("锋线纬度在 ±90 内", front.latDeg >= -90.0 && front.latDeg <= 90.0)
        assertTrue("近档锋线显示", front.show)
        assertEquals("锋线 token", "brandGold", front.colorToken)
        assertEquals("锋线透明度", 0.20, front.alpha, 0.0001)
    }

    @Test
    fun `summer northern front positive and southern front negative mirror`() {
        // 红点：夏半年锋线南北半球镜像符号判反。
        val north = geometryOf(jieqi = 9, hemisphere = Hemisphere.NORTH)
        val south = geometryOf(jieqi = 9, hemisphere = Hemisphere.SOUTH)
        assertTrue("北半球夏半年锋线在北侧", north.phenologyFront.latDeg > 0.0)
        assertTrue("南半球夏半年锋线在南侧", south.phenologyFront.latDeg < 0.0)
        assertEquals("锋线纬度镜像等幅", kotlin.math.abs(north.phenologyFront.latDeg),
            kotlin.math.abs(south.phenologyFront.latDeg), 0.01)
    }

    @Test
    fun `subsolar tokens follow halo and heart split`() {
        // 红点：直射点光晕 / 心部 token 对不上切片-27:318。
        val geo = geometryOf()
        assertEquals("光晕 token", "colorGlow", geo.subsolarHaloToken)
        assertEquals("心部 token", "brandGold", geo.subsolarHeartToken)
    }
}
