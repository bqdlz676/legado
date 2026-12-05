package io.legado.app.core.anomaly

import io.legado.app.core.anomaly.AnomalyWitnessJudgeContract.AnomalyKind
import io.legado.app.core.anomaly.AnomalyWitnessJudgeContract.BodySnapshot
import io.legado.app.core.anomaly.AnomalyWitnessJudgeContract.CriterionState
import io.legado.app.core.anomaly.AnomalyWitnessJudgeContract.Direction
import io.legado.app.core.anomaly.AnomalyWitnessJudgeContract.WitnessResult.Established
import io.legado.app.core.anomaly.AnomalyWitnessJudgeContract.WitnessResult.Insufficient
import io.legado.app.core.anomaly.AnomalyWitnessJudgeContract.WitnessResult.Refuted
import io.legado.app.core.anomaly.AnomalyWitnessJudgeContract.WitnessResult.Rejected
import io.legado.app.core.anomaly.AnomalyWitnessJudgeContract.Strength
import io.legado.app.core.anomaly.AnomalyWitnessJudgeContract.WitnessRequest
import io.legado.app.core.anomaly.AnomalyWitnessJudgeContract.WitnessResult
import io.legado.app.core.anomaly.AnomalyWitnessJudgeContract.Contract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
/**
 * [AnomalyWitnessJudgeContract] 成立判定与强度裁决单测（纯 JVM，只用 org.junit）。
 * 断言落到：成立 / 不成立 / 数据不足枚举、强度档、命中 / 未命中门限比较数值、依据明细
 * 条数、稳定序与误差带宽临界；每条用例标注「改坏哪条生产规则会让它红」。
 */
class AnomalyWitnessJudgeTest {

    private fun body(
        id: String, lon: Double? = 100.0, lat: Double? = 0.0, ra: Double? = null,
        dec: Double? = null, direction: Direction = Direction.DIRECT,
        daysToStation: Double? = null, angles: Map<String, Double> = emptyMap(),
        error: Double = 0.5, elongation: Double? = null,
    ) = BodySnapshot(id, lon, lat, ra, dec, direction, daysToStation, angles, error, elongation)

    private fun request(
        kind: AnomalyKind?, bodies: List<BodySnapshot>, diff: Double? = null,
        extras: Map<String, Double> = emptyMap(), observer: Boolean = true,
    ) = WitnessRequest(
        kind, bodies, diff, if (observer) 30.0 else null, if (observer) 120.0 else null, extras,
    )

    private fun established(r: WitnessResult): Established {
        assertTrue("应落 Established，实得 $r", r is Established); return r as Established
    }

    private fun refuted(r: WitnessResult): Refuted {
        assertTrue("应落 Refuted，实得 $r", r is Refuted); return r as Refuted
    }

    private fun insufficient(r: WitnessResult): Insufficient {
        assertTrue("应落 Insufficient，实得 $r", r is Insufficient); return r as Insufficient
    }

    private fun rejected(r: WitnessResult): Rejected {
        assertTrue("应落 Rejected，实得 $r", r is Rejected); return r as Rejected
    }

    private fun evidence(r: WitnessResult, key: String) =
        established(r).evidences.first { it.criterionKey == key }

    // ── 荧惑守心 ──

    @Test
    fun `守心角距留逆心宿带俱满足判显档`() {
        // 红点：角距 / 留逆 / 黄经带门限或方向挂错，强度与状态断言会红。
        val mars = body(Contract.BODY_MARS, 58.0, direction = Direction.STATIONARY,
            daysToStation = 5.0, angles = mapOf(Contract.BODY_XINSU to 1.0))
        val r = established(AnomalyWitnessJudge.judge(
            request(AnomalyKind.MARS_RETROGRADE_COR, listOf(mars, body(Contract.BODY_XINSU, 58.0)))))
        assertEquals(Strength.MARKED, r.strength)
        val sep = evidence(r, "mars-xinsu-separation")
        assertEquals(1.0, sep.observed!!, 1.0e-9)
        assertEquals(Contract.COR_SEPARATION_COMMON_DEG, sep.thresholdDeg!!, 1.0e-9)
        assertEquals(CriterionState.MET, sep.state)
        // 计数口径与裁决件一致：只数硬判据；observer-location / fall-count 为软判据，
        // 缺了记 SOFT_MISSING、齐备也只留痕，不计入硬判据条数。
        val softKeys = setOf("observer-location", "fall-count")
        assertEquals(
            3,
            r.evidences.count { it.criterionKey !in softKeys && it.state != CriterionState.SOFT_MISSING },
        )
    }

    @Test
    fun `守心角距零度仍判满足`() {
        val mars = body(Contract.BODY_MARS, 58.0, direction = Direction.STATIONARY,
            daysToStation = 5.0, angles = mapOf(Contract.BODY_XINSU to 0.0))
        val r = established(AnomalyWitnessJudge.judge(
            request(AnomalyKind.MARS_RETROGRADE_COR, listOf(mars, body(Contract.BODY_XINSU, 58.0)))))
        assertEquals(Strength.MARKED, r.strength)
    }

    @Test
    fun `守心角距入常见档未入显档判常见`() {
        // 红点：显档 2° / 常见档 5° 对调，强度会红。
        val mars = body(Contract.BODY_MARS, 58.0, direction = Direction.RETROGRADE,
            daysToStation = 10.0, angles = mapOf(Contract.BODY_XINSU to 3.5))
        val r = established(AnomalyWitnessJudge.judge(
            request(AnomalyKind.MARS_RETROGRADE_COR, listOf(mars, body(Contract.BODY_XINSU, 58.0)))))
        assertEquals(Strength.COMMON, r.strength)
    }

    @Test
    fun `守心余量落入误差带宽判临界`() {
        // 红点：误差余量未消费（硬判成立 / 不成立），强度与状态会红。
        val mars = body(Contract.BODY_MARS, 58.0, direction = Direction.RETROGRADE,
            daysToStation = 10.0, angles = mapOf(Contract.BODY_XINSU to 4.8), error = 1.0)
        val xinsu = body(Contract.BODY_XINSU, 58.0, error = 1.0)
        val r = established(AnomalyWitnessJudge.judge(
            request(AnomalyKind.MARS_RETROGRADE_COR, listOf(mars, xinsu))))
        assertEquals(Strength.MARGINAL, r.strength)
        val sep = evidence(r, "mars-xinsu-separation")
        assertEquals(CriterionState.MARGINAL, sep.state)
        assertEquals(2.0, sep.toleranceDeg, 1.0e-9)
    }

    @Test
    fun `守心角距过远判不成立回带最差判据`() {
        val mars = body(Contract.BODY_MARS, 120.0, direction = Direction.RETROGRADE,
            daysToStation = 10.0, angles = mapOf(Contract.BODY_XINSU to 12.0))
        val r = refuted(AnomalyWitnessJudge.judge(
            request(AnomalyKind.MARS_RETROGRADE_COR, listOf(mars, body(Contract.BODY_XINSU, 58.0)))))
        assertEquals("mars-xinsu-separation", r.nearestMiss.criterionKey)
        assertTrue(r.nearestMiss.gapDeg!! < 0.0)
        assertEquals(5.0 - 12.0, r.nearestMiss.gapDeg!!, 1.0e-9)
    }

    @Test
    fun `守心标留但距留超限判标志天数矛盾`() {
        // 红点：留逆标志与距留天数矛盾未识别，detailKey 与 Refuted 会红。
        val mars = body(Contract.BODY_MARS, 58.0, direction = Direction.STATIONARY,
            daysToStation = 45.0, angles = mapOf(Contract.BODY_XINSU to 1.0))
        val r = refuted(AnomalyWitnessJudge.judge(
            request(AnomalyKind.MARS_RETROGRADE_COR, listOf(mars, body(Contract.BODY_XINSU, 58.0)))))
        assertEquals("mars-station-retrograde", r.nearestMiss.criterionKey)
        assertEquals(Contract.DETAIL_STATION_CONFLICT, r.nearestMiss.detailKey)
    }

    @Test
    fun `守心心宿快照缺失判数据不足`() {
        val r = insufficient(AnomalyWitnessJudge.judge(
            request(AnomalyKind.MARS_RETROGRADE_COR, listOf(body(Contract.BODY_MARS, 58.0)))))
        assertEquals(Contract.REASON_BODY_MISSING, r.reasonKey)
        assertTrue(r.missingFields.contains(Contract.BODY_XINSU))
    }

    @Test
    fun `守心火星黄经缺失判坐标不足回带缺键`() {
        val mars = body(Contract.BODY_MARS, null, direction = Direction.RETROGRADE,
            daysToStation = 10.0, angles = mapOf(Contract.BODY_XINSU to 1.0))
        val r = insufficient(AnomalyWitnessJudge.judge(
            request(AnomalyKind.MARS_RETROGRADE_COR, listOf(mars, body(Contract.BODY_XINSU, 58.0)))))
        assertEquals(Contract.REASON_COORD_MISSING, r.reasonKey)
        assertTrue(r.missingFields.contains("mars-in-xinsu-band"))
    }
    // ── 彗孛入斗 ──

    @Test
    fun `彗孛入斗角距近北斗判显档`() {
        val comet = body(Contract.BODY_COMET, angles = mapOf(Contract.BODY_BEIDOU to 4.0))
        val r = established(AnomalyWitnessJudge.judge(
            request(AnomalyKind.COMET_BEIDOU, listOf(comet, body(Contract.BODY_BEIDOU)))))
        assertEquals(Strength.MARKED, r.strength)
    }
    // ── 交食 ──

    @Test
    fun `日食朔日近零黄纬受限判显档`() {
        val moon = body(Contract.BODY_MOON, lat = 1.0)
        val r = established(AnomalyWitnessJudge.judge(
            request(AnomalyKind.SOLAR_ECLIPSE, listOf(body(Contract.BODY_SUN), moon), diff = 0.5)))
        assertEquals(Strength.MARKED, r.strength)
        val diff = evidence(r, "sun-moon-conjunction")
        assertEquals(0.5, diff.observed!!, 1.0e-9)
        assertEquals(Contract.SYZYGY_COMMON_DEG, diff.thresholdDeg!!, 1.0e-9)
    }

    @Test
    fun `日食黄经差三百六十度回绕近零仍判成立`() {
        val moon = body(Contract.BODY_MOON, lat = 1.0)
        val r = established(AnomalyWitnessJudge.judge(
            request(AnomalyKind.SOLAR_ECLIPSE, listOf(body(Contract.BODY_SUN), moon), diff = 360.0)))
        assertEquals(Strength.MARKED, r.strength)
    }

    @Test
    fun `日食黄经差远离合朔判不成立`() {
        val moon = body(Contract.BODY_MOON, lat = 1.0)
        val r = refuted(AnomalyWitnessJudge.judge(
            request(AnomalyKind.SOLAR_ECLIPSE, listOf(body(Contract.BODY_SUN), moon), diff = 8.0)))
        assertEquals("sun-moon-conjunction", r.nearestMiss.criterionKey)
        assertTrue(r.nearestMiss.gapDeg!! < 0.0)
    }

    @Test
    fun `日食黄纬正负极点超限判不成立`() {
        for (polar in listOf(90.0, -90.0)) {
            val moon = body(Contract.BODY_MOON, lat = polar)
            val r = refuted(AnomalyWitnessJudge.judge(
                request(AnomalyKind.SOLAR_ECLIPSE, listOf(body(Contract.BODY_SUN), moon), diff = 0.5)))
            assertEquals("moon-ecliptic-latitude", r.nearestMiss.criterionKey)
        }
    }

    @Test
    fun `日食黄经差落误差带宽判临界`() {
        val moon = body(Contract.BODY_MOON, lat = 1.0, error = 1.0)
        val r = established(AnomalyWitnessJudge.judge(
            request(AnomalyKind.SOLAR_ECLIPSE, listOf(body(Contract.BODY_SUN), moon), diff = 2.4)))
        assertEquals(Strength.MARGINAL, r.strength)
    }

    @Test
    fun `月食冲日百八十度判显档`() {
        val moon = body(Contract.BODY_MOON, lat = 2.0)
        val r = established(AnomalyWitnessJudge.judge(
            request(AnomalyKind.LUNAR_ECLIPSE, listOf(moon, body(Contract.BODY_SUN)), diff = 180.0)))
        assertEquals(Strength.MARKED, r.strength)
    }
    // ── 五星连珠 ──

    @Test
    fun `五星黄经跨度小判显档连珠`() {
        val peers = listOf(10.0, 12.0, 14.0, 16.0, 18.0).zip(Contract.PEER_PLANET_KEYS)
            .map { (lon, id) -> body(id, lon) }
        val r = established(AnomalyWitnessJudge.judge(request(AnomalyKind.FIVE_PLANETS_ALIGN, peers)))
        assertEquals(Strength.MARKED, r.strength)
        assertEquals(8.0, evidence(r, "five-peers-longitude-spread").observed!!, 1.0e-9)
    }

    @Test
    fun `五星黄经跨度过大判不成立`() {
        val peers = listOf(0.0, 20.0, 40.0, 60.0, 80.0).zip(Contract.PEER_PLANET_KEYS)
            .map { (lon, id) -> body(id, lon) }
        val r = refuted(AnomalyWitnessJudge.judge(request(AnomalyKind.FIVE_PLANETS_ALIGN, peers)))
        assertEquals("five-peers-longitude-spread", r.nearestMiss.criterionKey)
    }

    // ── 客星 / 太白 / 天狗 / 星陨 / 景星 ──

    @Test
    fun `客星快照在且坐标有限判常见`() {
        val r = established(AnomalyWitnessJudge.judge(
            request(AnomalyKind.GUEST_STAR, listOf(body(Contract.BODY_GUEST_STAR, 200.0)))))
        assertEquals(Strength.COMMON, r.strength)
    }

    @Test
    fun `客星经纬赤经俱缺判数据不足`() {
        val guest = body(Contract.BODY_GUEST_STAR, lon = null, ra = null)
        val r = insufficient(AnomalyWitnessJudge.judge(request(AnomalyKind.GUEST_STAR, listOf(guest))))
        assertEquals(Contract.REASON_COORD_MISSING, r.reasonKey)
    }

    @Test
    fun `太白距角充足判显档昼见`() {
        val r = established(AnomalyWitnessJudge.judge(
            request(AnomalyKind.VENUS_DAYLIGHT, listOf(body(Contract.BODY_VENUS, elongation = 42.0)))))
        assertEquals(Strength.MARKED, r.strength)
    }

    @Test
    fun `太白距角不足判不成立`() {
        val r = refuted(AnomalyWitnessJudge.judge(
            request(AnomalyKind.VENUS_DAYLIGHT, listOf(body(Contract.BODY_VENUS, elongation = 20.0)))))
        assertEquals("venus-elongation", r.nearestMiss.criterionKey)
    }

    @Test
    fun `天狗与景星快照在各判常见`() {
        val dog = established(AnomalyWitnessJudge.judge(
            request(AnomalyKind.SKY_DOG, listOf(body(Contract.BODY_SKY_DOG, 300.0)))))
        assertEquals(Strength.COMMON, dog.strength)
        val star = established(AnomalyWitnessJudge.judge(
            request(AnomalyKind.AUSPICIOUS_STAR, listOf(body(Contract.BODY_AUSPICIOUS_STAR, 80.0)))))
        assertEquals(Strength.COMMON, star.strength)
    }

    @Test
    fun `星陨带计数判成立计数明细在列`() {
        val fall = body(Contract.BODY_FALLING_STAR, ra = 120.0, dec = 30.0)
        val r = established(AnomalyWitnessJudge.judge(
            request(AnomalyKind.STAR_FALL, listOf(fall), extras = mapOf("fall-count" to 3.0))))
        val count = r.evidences.first { it.criterionKey == "fall-count" }
        assertEquals(3.0, count.observed!!, 1.0e-9)
        assertEquals(CriterionState.MET, count.state)
    }

    @Test
    fun `星陨无计数软缺仍判成立`() {
        val r = established(AnomalyWitnessJudge.judge(
            request(AnomalyKind.STAR_FALL, listOf(body(Contract.BODY_FALLING_STAR, ra = 120.0, dec = 30.0)))))
        val count = r.evidences.first { it.criterionKey == "fall-count" }
        assertEquals(CriterionState.SOFT_MISSING, count.state)
        assertNull(count.observed)
    }

    // ── 边界 ──

    @Test
    fun `未知类型码落不可受理`() {
        val r = rejected(Contract.judgeByCode("NOT_AN_ANOMALY", request(AnomalyKind.GUEST_STAR, emptyList())))
        assertEquals(Contract.REASON_UNKNOWN_KIND, r.reasonKey)
    }

    @Test
    fun `类型缺失判数据不足`() {
        val r = insufficient(AnomalyWitnessJudge.judge(request(null, emptyList())))
        assertEquals(Contract.REASON_KIND_MISSING, r.reasonKey)
        assertEquals(listOf(Contract.FIELD_KIND), r.missingFields)
    }

    @Test
    fun `非有限数值落不可受理不抛异常`() {
        val r = rejected(AnomalyWitnessJudge.judge(
            request(AnomalyKind.GUEST_STAR, listOf(body(Contract.BODY_GUEST_STAR, Double.NaN)))))
        assertEquals(Contract.REASON_NON_FINITE, r.reasonKey)
    }

    @Test
    fun `观测点缺失只留软缺不阻断成立`() {
        val r = established(AnomalyWitnessJudge.judge(
            request(AnomalyKind.GUEST_STAR, listOf(body(Contract.BODY_GUEST_STAR, 200.0)), observer = false)))
        val obs = r.evidences.first { it.criterionKey == "observer-location" }
        assertEquals(CriterionState.SOFT_MISSING, obs.state)
    }

    @Test
    fun `批量裁决顺序与入参一一对应稳定`() {
        val batch = AnomalyWitnessJudge.judgeBatch(listOf(
            request(AnomalyKind.GUEST_STAR, listOf(body(Contract.BODY_GUEST_STAR, 200.0))),
            request(AnomalyKind.GUEST_STAR, emptyList()),
        ))
        assertTrue(batch[0] is Established)
        assertTrue(batch[1] is Insufficient)
        assertEquals(2, batch.size)
    }

    @Test
    fun `连续万次同裁判定逐次相等`() {
        val mars = body(Contract.BODY_MARS, 58.0, direction = Direction.STATIONARY,
            daysToStation = 5.0, angles = mapOf(Contract.BODY_XINSU to 1.0))
        val req = request(AnomalyKind.MARS_RETROGRADE_COR, listOf(mars, body(Contract.BODY_XINSU, 58.0)))
        val first = AnomalyWitnessJudge.judge(req)
        repeat(9999) { assertEquals(first, AnomalyWitnessJudge.judge(req)) }
        assertNotNull(first)
    }

    @Test
    fun `误差量级非正按零余量处置并留痕`() {
        val guest = body(Contract.BODY_GUEST_STAR, 200.0, error = -1.0)
        val r = established(AnomalyWitnessJudge.judge(request(AnomalyKind.GUEST_STAR, listOf(guest))))
        val ev = r.evidences.first { it.criterionKey == "guest-star-present" }
        assertEquals(Contract.DETAIL_ERROR_NONPOSITIVE, ev.detailKey)
        assertEquals(0.0, ev.toleranceDeg, 1.0e-9)
    }
}
