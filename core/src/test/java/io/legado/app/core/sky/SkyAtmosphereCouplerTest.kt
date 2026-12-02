package io.legado.app.core.sky

import io.legado.app.core.layers.ArbiterLod
import io.legado.app.core.perf.SkyDegradeLadder
import io.legado.app.core.sky.SkyAtmosphereCoupler.CouplerRequest
import io.legado.app.core.sky.SkyAtmosphereCoupler.CouplerVerdict
import io.legado.app.core.sky.SkyAtmosphereCoupler.DayPhase
import io.legado.app.core.sky.SkyAtmosphereCoupler.LightPollution
import io.legado.app.core.sky.SkyAtmosphereCoupler.MoonPhase
import io.legado.app.core.sky.SkyAtmosphereCoupler.ObserverPoint
import io.legado.app.core.sky.SkyAtmosphereCoupler.ObservationMoment
import io.legado.app.core.sky.SkyAtmosphereCoupler.SkyLayerRole
import io.legado.app.core.sky.SkyAtmosphereCoupler.TwilightBand
import io.legado.app.core.sky.SkyAtmosphereCoupler.Weather
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SkyAtmosphereCoupler] 星空 × 昼夜 × 大气耦合裁决纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖面钉测：昼 / 蒙影 / 夜三阶段；民用 / 航海 / 天文三段蒙影；极昼 / 极夜；月相四正
 * （朔 / 上弦 / 望 / 下弦）；光污染三档；降级档保效果清单两档以上；缺时刻 / 缺视点兜底；
 * 阴雨关暗层；满月压暗；白昼压制；非法入参 sealed 分支；同输入两次确定性。每条用例标注
 * 「改坏哪条生产规则会让它红」。
 */
class SkyAtmosphereCouplerTest {

    /** 数值断言容差：星等 / 亮度双精度尾差。 */
    private val delta = 1e-6

    /** 夏至附近儒略日（2000-06-21 正午）：赤纬接近 +23.5°，供极昼极夜夹具。 */
    private val JD_SOLSTICE: Double = 2451717.5

    /** 取正常耦合产物；红点：结论落 InsufficientData 时此处直接 ClassCastException。 */
    private fun coupled(verdict: CouplerVerdict) =
        (verdict as CouplerVerdict.Coupled).profile

    /** 最小请求：直给太阳高度角，其余可选项全缺，走保守基线。 */
    private fun adjudicate(
        sunAltitudeDeg: Double? = null,
        observer: ObserverPoint? = null,
        moment: ObservationMoment? = null,
        weather: Weather? = null,
        pollution: LightPollution? = null,
        moonElongationDeg: Double? = null,
        moonIllumination: Double? = null,
        ladder: SkyDegradeLadder.SkyLevel? = null,
        visibleRoles: Set<SkyLayerRole> = emptySet(),
        lod: ArbiterLod? = null,
    ): CouplerVerdict = SkyAtmosphereCoupler.adjudicate(
        CouplerRequest(
            observer = observer,
            moment = moment,
            sunAltitudeDeg = sunAltitudeDeg,
            weather = weather,
            lightPollution = pollution,
            moonElongationDeg = moonElongationDeg,
            moonIllumination = moonIllumination,
            lod = lod,
            ladderLevel = ladder,
            visibleLayerRoles = visibleRoles,
        ),
    )

    // ── 昼夜三阶段 ──

    @Test
    fun `白昼太阳地平以上星空被整体压掉`() {
        // 红点：白昼压制判据改松，银河 / 黄道 / 连线会在白天误显。
        val profile = coupled(adjudicate(sunAltitudeDeg = 20.0))
        assertEquals(DayPhase.DAY, profile.dayPhase)
        assertNull(profile.twilight)
        assertTrue(profile.visibility.skySuppressedByDay)
        assertFalse(profile.visibility.milkyWayVisible)
        assertFalse(profile.visibility.zodiacLineVisible)
        assertFalse(profile.visibility.constellationLinesVisible)
    }

    @Test
    fun `夜间太阳低于负十八度全暗基线银河待显`() {
        // 红点：夜阶段判进蒙影，星等折减与银河可见性会错位。
        val profile = coupled(adjudicate(sunAltitudeDeg = -25.0, pollution = LightPollution.DARK))
        assertEquals(DayPhase.NIGHT, profile.dayPhase)
        assertNull(profile.twilight)
        assertFalse(profile.visibility.skySuppressedByDay)
        assertTrue(profile.visibility.milkyWayVisible)
        assertTrue(profile.visibility.zodiacLineVisible)
        assertTrue(profile.visibility.constellationLinesVisible)
    }

    @Test
    fun `民用蒙影太阳零到负六度亮星初现暗星压暗`() {
        // 红点：民用段判成夜，天光折减 2.0 等会被漏掉。
        val profile = coupled(adjudicate(sunAltitudeDeg = -3.0))
        assertEquals(DayPhase.CIVIL_TWILIGHT, profile.dayPhase)
        assertEquals(TwilightBand.CIVIL, profile.twilight)
        assertFalse(profile.visibility.skySuppressedByDay)
    }

    // ── 曙暮光三段 ──

    @Test
    fun `航海蒙影太阳负六到负十二度`() {
        val profile = coupled(adjudicate(sunAltitudeDeg = -9.0))
        assertEquals(DayPhase.NAUTICAL_TWILIGHT, profile.dayPhase)
        assertEquals(TwilightBand.NAUTICAL, profile.twilight)
    }

    @Test
    fun `天文蒙影太阳负十二到负十八度天光近暗`() {
        val profile = coupled(adjudicate(sunAltitudeDeg = -15.0, pollution = LightPollution.DARK))
        assertEquals(DayPhase.ASTRONOMICAL_TWILIGHT, profile.dayPhase)
        assertEquals(TwilightBand.ASTRONOMICAL, profile.twilight)
        assertTrue(profile.visibility.milkyWayVisible)
    }

    // ── 极昼极夜 ──

    @Test
    fun `北极夏至附近极昼星空仍被压制`() {
        // 红点：极昼标记漏判，白昼压制链在极区会断。
        val observer = ObserverPoint(89.0, 0.0)
        val moment = ObservationMoment(julianDay = JD_SOLSTICE, localSolarHours = 12.0)
        val profile = coupled(adjudicate(observer = observer, moment = moment))
        assertTrue(profile.polarDay)
        assertFalse(profile.polarNight)
        assertTrue(profile.visibility.skySuppressedByDay)
    }

    @Test
    fun `南极夏至附近极夜太阳全天不升`() {
        val observer = ObserverPoint(-89.0, 0.0)
        val moment = ObservationMoment(julianDay = JD_SOLSTICE, localSolarHours = 12.0)
        val profile = coupled(adjudicate(observer = observer, moment = moment))
        assertTrue(profile.polarNight)
        assertFalse(profile.polarDay)
    }

    // ── 月相四正 ──

    @Test
    fun `朔日月离角零度照面为零不压暗星空`() {
        val profile = coupled(adjudicate(sunAltitudeDeg = -25.0, moonElongationDeg = 0.0))
        assertEquals(MoonPhase.NEW_MOON, profile.moon.phase)
        assertEquals(0.0, profile.moon.illuminationFraction, delta)
        assertEquals(0.0, profile.moon.moonlightDimMag, delta)
    }

    @Test
    fun `上弦月离角九十度照面一半压暗零点六等`() {
        val profile = coupled(adjudicate(sunAltitudeDeg = -25.0, moonElongationDeg = 90.0))
        assertEquals(MoonPhase.FIRST_QUARTER, profile.moon.phase)
        assertEquals(0.5, profile.moon.illuminationFraction, delta)
        assertEquals(0.6, profile.moon.moonlightDimMag, delta)
    }

    @Test
    fun `望月离角一百八十度满照压暗一点二等`() {
        val profile = coupled(
            adjudicate(sunAltitudeDeg = -25.0, pollution = LightPollution.DARK, moonElongationDeg = 180.0),
        )
        assertEquals(MoonPhase.FULL_MOON, profile.moon.phase)
        assertEquals(1.0, profile.moon.illuminationFraction, delta)
        assertEquals(1.2, profile.moon.moonlightDimMag, delta)
        // 暗夜基线 6.5 减去满月压暗 1.2 = 5.3。
        assertEquals(5.3, profile.visibility.magLimit, delta)
    }

    @Test
    fun `下弦月离角二百七十度照面一半`() {
        val profile = coupled(adjudicate(sunAltitudeDeg = -25.0, moonElongationDeg = 270.0))
        assertEquals(MoonPhase.LAST_QUARTER, profile.moon.phase)
        assertEquals(0.5, profile.moon.illuminationFraction, delta)
    }

    // ── 光污染三档 ──

    @Test
    fun `暗夜郊野基线极限星等六点五`() {
        val profile = coupled(
            adjudicate(sunAltitudeDeg = -25.0, pollution = LightPollution.DARK),
        )
        assertEquals(6.5, profile.visibility.magLimit, delta)
    }

    @Test
    fun `城郊中度基线极限星等五点零`() {
        val profile = coupled(
            adjudicate(sunAltitudeDeg = -25.0, pollution = LightPollution.MODERATE),
        )
        assertEquals(5.0, profile.visibility.magLimit, delta)
    }

    @Test
    fun `城市亮天基线极限星等四点零且银河关闭`() {
        val profile = coupled(
            adjudicate(sunAltitudeDeg = -25.0, pollution = LightPollution.BRIGHT),
        )
        assertEquals(4.0, profile.visibility.magLimit, delta)
        assertFalse(profile.visibility.milkyWayVisible)
    }

    // ── 降级档保效果清单 ──

    @Test
    fun `基线档全量角色保留无砍项`() {
        val profile = coupled(
            adjudicate(sunAltitudeDeg = -25.0, ladder = SkyDegradeLadder.SkyLevel.L0_FULL),
        )
        assertEquals(SkyLayerRole.entries.size, profile.capability.retained.size)
        assertTrue(profile.capability.dropped.isEmpty())
    }

    @Test
    fun `最严档砍流星尘粒银河保星点黄道连线`() {
        val profile = coupled(
            adjudicate(sunAltitudeDeg = -25.0, ladder = SkyDegradeLadder.SkyLevel.L4_GALAXY_OFF),
        )
        assertTrue(SkyLayerRole.METEOR_SHOWER in profile.capability.dropped)
        assertTrue(SkyLayerRole.DUST_PARTICLES in profile.capability.dropped)
        assertTrue(SkyLayerRole.MILKY_WAY in profile.capability.dropped)
        assertTrue(SkyLayerRole.STAR_POINTS in profile.capability.retained)
        assertTrue(SkyLayerRole.ZODIAC_LINE in profile.capability.retained)
        assertTrue(SkyLayerRole.CONSTELLATION_LINES in profile.capability.retained)
    }

    @Test
    fun `L1 档只砍流星其余保留`() {
        val profile = coupled(
            adjudicate(sunAltitudeDeg = -25.0, ladder = SkyDegradeLadder.SkyLevel.L1_METEOR_OFF),
        )
        assertEquals(listOf(SkyLayerRole.METEOR_SHOWER), profile.capability.dropped)
        assertTrue(SkyLayerRole.DUST_PARTICLES in profile.capability.retained)
        assertTrue(SkyLayerRole.MILKY_WAY in profile.capability.retained)
    }

    // ── 缺时刻 / 缺视点兜底 ──

    @Test
    fun `缺时刻按暗夜保守基线且留痕不猜昼夜`() {
        val profile = coupled(adjudicate(observer = ObserverPoint(34.0, 112.0)))
        assertFalse(profile.timeKnown)
        assertEquals(DayPhase.NIGHT, profile.dayPhase)
        assertFalse(profile.visibility.skySuppressedByDay)
        assertTrue(profile.notes.any { it.contains("时刻缺失") })
    }

    @Test
    fun `缺视点极昼极夜不可判双标记假并留痕`() {
        val moment = ObservationMoment(utcMillis = 1_764_633_600_000L)
        val profile = coupled(adjudicate(moment = moment))
        assertFalse(profile.observerKnown)
        assertFalse(profile.polarDay)
        assertFalse(profile.polarNight)
        assertTrue(profile.notes.any { it.contains("视点缺失") })
    }

    // ── 天气与可见性 ──

    @Test
    fun `阴雨厚云关闭银河黄道与连线`() {
        val profile = coupled(
            adjudicate(sunAltitudeDeg = -25.0, weather = Weather.OVERCAST, pollution = LightPollution.DARK),
        )
        assertFalse(profile.visibility.milkyWayVisible)
        assertFalse(profile.visibility.zodiacLineVisible)
        assertFalse(profile.visibility.constellationLinesVisible)
    }

    @Test
    fun `薄雾只折减星等不关暗层`() {
        val profile = coupled(
            adjudicate(sunAltitudeDeg = -25.0, weather = Weather.HAZY, pollution = LightPollution.DARK),
        )
        // 暗夜 6.5 − 薄雾 0.8 = 5.7；银河仍可见。
        assertEquals(5.7, profile.visibility.magLimit, delta)
        assertTrue(profile.visibility.milkyWayVisible)
    }

    // ── 非法入参 sealed 分支 ──

    @Test
    fun `纬度越界落数据不足不静默夹取`() {
        val verdict = adjudicate(observer = ObserverPoint(95.0, 112.0))
        assertTrue(verdict is CouplerVerdict.InsufficientData)
    }

    @Test
    fun `经度越界落数据不足`() {
        val verdict = adjudicate(observer = ObserverPoint(34.0, 190.0))
        assertTrue(verdict is CouplerVerdict.InsufficientData)
    }

    @Test
    fun `月面照光比例越界落数据不足`() {
        val verdict = adjudicate(moonIllumination = 1.5)
        assertTrue(verdict is CouplerVerdict.InsufficientData)
    }

    @Test
    fun `高度角非有限落数据不足`() {
        val verdict = adjudicate(sunAltitudeDeg = Double.NaN)
        assertTrue(verdict is CouplerVerdict.InsufficientData)
    }

    // ── 回显与确定性 ──

    @Test
    fun `季节与 LOD 入参回显到产物留痕`() {
        val profile = coupled(
            adjudicate(sunAltitudeDeg = -25.0, lod = ArbiterLod.LOD2),
        )
        assertEquals(ArbiterLod.LOD2, profile.lod)
        assertNull(profile.season)
    }

    @Test
    fun `同输入两次裁决逐字段相等确定性`() {
        val request = CouplerRequest(
            sunAltitudeDeg = -15.0,
            weather = Weather.CLEAR,
            lightPollution = LightPollution.MODERATE,
            moonElongationDeg = 120.0,
            ladderLevel = SkyDegradeLadder.SkyLevel.L2_DUST_OFF,
        )
        val first = coupled(SkyAtmosphereCoupler.adjudicate(request))
        val second = coupled(SkyAtmosphereCoupler.adjudicate(request))
        assertEquals(first.dayPhase, second.dayPhase)
        assertEquals(first.visibility.magLimit, second.visibility.magLimit, delta)
        assertEquals(first.moon.phase, second.moon.phase)
        assertEquals(first.capability.retained, second.capability.retained)
        assertEquals(first.capability.dropped, second.capability.dropped)
    }

    @Test
    fun `色表只回传规格色板 token 夜间亮度基线零点一五`() {
        val profile = coupled(adjudicate(sunAltitudeDeg = -25.0))
        assertEquals(SkyAtmosphereCoupler.NIGHT_BRIGHTNESS_BASE, profile.palette.nightBrightness, delta)
        assertEquals(0.15, profile.visibility.nightBrightness, delta)
        assertTrue(profile.palette.night.baseToken.name.isNotEmpty())
    }
}
