package io.legado.app.core.wire

import io.legado.app.core.anomaly.AnomalyDirector
import io.legado.app.core.anomaly.AnomalyLexiconContract.AnomalyType
import io.legado.app.core.anomaly.AnomalyLexiconContract.Confidence
import io.legado.app.core.anomaly.AnomalyLexiconContract.MatchedAnomaly
import io.legado.app.core.anomaly.AnomalyLexiconContract.ShowTier
import io.legado.app.core.anomaly.AnomalyLexiconContract.SourceAnchor
import io.legado.app.core.anomaly.AnomalyPlanetWireArbiterContract.ConcurrentAnomaly
import io.legado.app.core.anomaly.AnomalyPlanetWireArbiterContract.DayPhase
import io.legado.app.core.anomaly.AnomalyPlanetWireArbiterContract.LayerRole
import io.legado.app.core.anomaly.AnomalyPlanetWireArbiterContract.PlanetSnapshot
import io.legado.app.core.anomaly.AnomalyPlanetWireArbiterContract.TheaterSnapshot
import io.legado.app.core.anomaly.AnomalyWitnessJudgeContract.BodySnapshot
import io.legado.app.core.anomaly.AnomalyWitnessJudgeContract.Direction
import io.legado.app.core.anomaly.AnomalyWitnessJudgeContract.WitnessResult
import io.legado.app.core.layers.ArbiterLod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 异象跨件网关 [AnomalyPipelines] 单测（纯 JVM，只用 org.junit；内存 fixture）。
 *
 * 覆盖：词表类型 → 编排枚举 A7 映射逐类对齐、A1 见证请求类型 / 天体透传、
 * 判定未成立时编排与接线两步故障收口（不产半成品计划）。断言落到枚举名、清单条数
 * 与 [StepOutcome] 分支；不触时钟 / 网络 / 文件，不跑编译期真值。
 */
class AnomalyPipelinesTest {

    private fun anchorFallback(): SourceAnchor = SourceAnchor(
        bookName = "", sectionName = "", lineNo = null, quote = "",
        sourceResolved = false, fallbackReason = "内置兜底占位",
    )

    private fun matched(type: AnomalyType): MatchedAnomaly = MatchedAnomaly(
        type = type,
        bodies = emptyList(),
        tier = ShowTier.MEDIUM,
        anchor = anchorFallback(),
        confidence = Confidence.NEAR_INFER,
        matchedHeadword = type.name,
        matchLength = 4,
        unknownBodies = emptyList(),
        missingFields = listOf("bookName", "sectionName", "lineNo", "quote"),
    )

    private fun snapshot(body: String) = BodySnapshot(
        body = body,
        eclipticLongitudeDeg = 100.0,
        eclipticLatitudeDeg = 0.0,
        raDeg = null,
        decDeg = null,
        direction = Direction.DIRECT,
        daysToStation = null,
        angles = emptyMap(),
        errorDeg = 0.5,
        elongationDeg = null,
    )

    private fun input(
        type: AnomalyType,
        bodies: List<BodySnapshot> = emptyList(),
    ): AnomalyPipelines.AnomalyChainInput = AnomalyPipelines.AnomalyChainInput(
        matched = matched(type),
        bodySnapshots = bodies,
        bodyInputs = emptyList(),
        bodyVisibility = emptyList(),
        window = AnomalyDirector.SkyWindow(
            centerRaDeg = 0.0, centerDecDeg = 0.0, fovDeg = 60.0,
            widthPx = 800, heightPx = 600, skyBlend = 0.5f, magLimit = 6.0f,
        ),
        planet = PlanetSnapshot(
            lod = ArbiterLod.LOD2,
            ladder = null,
            suppressedByDay = false,
            dayPhase = DayPhase.NIGHT,
            visibleRoles = emptySet<LayerRole>(),
            selectedId = null,
            lowEndDevice = false,
            budgetOverrun = false,
        ),
        theater = TheaterSnapshot(theaterActive = false, activeSkyPerformance = false),
        concurrent = emptyList<ConcurrentAnomaly>(),
        requestAtMs = 0L,
        progressMs = 0L,
        lowEndDevice = false,
        budgetOverrun = false,
        alreadyPlaying = false,
        selectedId = null,
    )

    @Test
    fun `A7 词表类型逐类映射到编排枚举`() {
        val expected = mapOf(
            AnomalyType.MARS_RETROGRADE_COR to AnomalyDirector.AnomalyType.YINGHUO_SHOUXIN,
            AnomalyType.COMET_BEIDOU to AnomalyDirector.AnomalyType.HUIBEI_RUDOU,
            AnomalyType.SOLAR_ECLIPSE to AnomalyDirector.AnomalyType.RISHI,
            AnomalyType.LUNAR_ECLIPSE to AnomalyDirector.AnomalyType.YUESHI,
            AnomalyType.FIVE_PLANETS_ALIGN to AnomalyDirector.AnomalyType.WUXING_LIANZHU,
            AnomalyType.GUEST_STAR to AnomalyDirector.AnomalyType.KEXING,
            AnomalyType.VENUS_DAYLIGHT to AnomalyDirector.AnomalyType.TAIBAI_ZHOUJIAN,
            AnomalyType.SKY_DOG to AnomalyDirector.AnomalyType.TIANGOU,
            AnomalyType.STAR_FALL to AnomalyDirector.AnomalyType.XINGYUN,
            AnomalyType.AUSPICIOUS_STAR to AnomalyDirector.AnomalyType.JINGXING,
        )
        AnomalyType.values().forEach { type ->
            val mapped = AnomalyPipelines.directorTypeOf(type)
            assertEquals(expected[type], mapped)
        }
    }

    @Test
    fun `A1 见证请求类型名对齐且天体清单透传`() {
        val bodies = listOf(snapshot("body:mars"), snapshot("body:xinsu"))
        val request = AnomalyPipelines.toWitnessRequest(input(AnomalyType.MARS_RETROGRADE_COR, bodies))
        assertEquals(AnomalyWitnessJudgeKindName, request.kind?.name)
        assertEquals(2, request.bodies.size)
        assertEquals("body:mars", request.bodies.first().body)
        assertNull(request.sunMoonLongitudeDiffDeg)
    }

    @Test
    fun `判定未成立时编排与接线两步故障收口不产半成品`() {
        val outcome = AnomalyPipelines.runChain(input(AnomalyType.MARS_RETROGRADE_COR))
        // 判定件对「缺观测」返回 Insufficient 结论值而非异常：判定步本身是 Ok，但结论明确未成立。
        // 故障收口责任在编排与接线两步，不在判定步——故此处断 Ok + 结论非 Established。
        val judgeOk = outcome.judge as? StepOutcome.Ok<*>
        assertTrue("判定步应正常返回结论，实得 ${outcome.judge}", judgeOk != null)
        assertTrue(
            "见证应未成立，实得 ${judgeOk?.value}",
            judgeOk?.value is WitnessResult && judgeOk.value !is WitnessResult.Established,
        )
        assertTrue("编排应收口故障，实得 ${outcome.director}", outcome.director is StepOutcome.Fault)
        assertTrue("接线应收口故障，实得 ${outcome.wire}", outcome.wire is StepOutcome.Fault)
    }

    private companion object {
        const val AnomalyWitnessJudgeKindName: String = "MARS_RETROGRADE_COR"
    }
}
