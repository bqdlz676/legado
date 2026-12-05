package io.legado.app.core.campaign

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * 行军路线多段可行进性与宿营决策契约单测（纯 JVM，不依赖 Android / Compose 运行时）。
 *
 * 锁定口径：当日预算内走完路段 → Marched（带回程余粮天数）；日行上限耗尽 → Encamped
 * （按等级取驿站 / 城池 / 野地）；断粮 / 路况不可通 / 无宿营点 → Blocked；缺字段 /
 * 负值 / 系数越界 / 速度未定 → InsufficientData，不兜底成顺利行军。
 */
class MarchRouteContractTest {

    private val sunnyHighway = WeatherRoadwaySpeedContract.SpeedOutcome.Passable(
        coefficient = WeatherRoadwaySpeedContract.WeatherKind.SUNNY.factor *
            WeatherRoadwaySpeedContract.RoadwayKind.HIGHWAY.factor,
        weather = WeatherRoadwaySpeedContract.WeatherKind.SUNNY,
        roadway = WeatherRoadwaySpeedContract.RoadwayKind.HIGHWAY,
        weatherFactor = WeatherRoadwaySpeedContract.WeatherKind.SUNNY.factor,
        roadwayFactor = WeatherRoadwaySpeedContract.RoadwayKind.HIGHWAY.factor,
    )

    private fun rainHighway() = WeatherRoadwaySpeedContract.SpeedOutcome.Passable(
        coefficient = WeatherRoadwaySpeedContract.WeatherKind.RAIN.factor *
            WeatherRoadwaySpeedContract.RoadwayKind.HIGHWAY.factor,
        weather = WeatherRoadwaySpeedContract.WeatherKind.RAIN,
        roadway = WeatherRoadwaySpeedContract.RoadwayKind.HIGHWAY,
        weatherFactor = WeatherRoadwaySpeedContract.WeatherKind.RAIN.factor,
        roadwayFactor = WeatherRoadwaySpeedContract.RoadwayKind.HIGHWAY.factor,
    )

    private fun impassableRainFord() = WeatherRoadwaySpeedContract.SpeedOutcome.Impassable(
        weather = WeatherRoadwaySpeedContract.WeatherKind.RAIN,
        roadway = WeatherRoadwaySpeedContract.RoadwayKind.FORD,
        reason = "雨大河涨，渡口不可涉渡",
    )

    private fun segment(
        id: String,
        name: String,
        lengthKm: Double,
        outcome: WeatherRoadwaySpeedContract.SpeedOutcome = sunnyHighway,
    ) = MarchRouteContract.RouteSegment(
        segmentId = id,
        segmentName = name,
        lengthKm = lengthKm,
        outcome = outcome,
    )

    private fun camp(
        id: String,
        name: String,
        kind: MarchRouteContract.CampKind,
        afterSegmentId: String? = null,
    ) = MarchRouteContract.CampSite(
        siteId = id,
        siteName = name,
        kind = kind,
        afterSegmentId = afterSegmentId,
    )

    private fun request(
        baseDailyKm: Double = 30.0,
        provisionsDays: Double = 5.0,
        segments: List<MarchRouteContract.RouteSegment>,
        camps: List<MarchRouteContract.CampSite> = emptyList(),
        armyId: String = "army-1",
    ) = MarchRouteContract.MarchRequest(
        armyId = armyId,
        baseDailyKm = baseDailyKm,
        provisionsDays = provisionsDays,
        segments = segments,
        camps = camps,
    )

    @Test
    fun `single segment reached within daily cap marches through`() {
        // 主路径·单段到达：里程 20 在日行上限 30 以内，走完落 Marched，回传路段与余粮天数。
        val outcome = MarchRouteContract.Contract.decide(
            request(segments = listOf(segment("seg-a", "官道段", 20.0))),
        )
        assertTrue("单段里程在上限内应推进", outcome is MarchRouteContract.MarchOutcome.Marched)
        val marched = outcome as MarchRouteContract.MarchOutcome.Marched
        assertEquals("走完路段数 = 1", 1, marched.segments.size)
        assertEquals("回传路段标识", "seg-a", marched.segments.first().segmentId)
        assertTrue("余粮天数必须 ≥ 0", marched.remainingDays >= 0.0)
    }

    @Test
    fun `multi segment midway encamps at matched station`() {
        // 主路径·多段中途宿营：两段各 20，当日预算 30，走完第一段后第二段吃不下，
        // 在第一段边界的驿站宿营，落 Encamped。
        val camps = listOf(camp("post-1", "梅子关驿站", MarchRouteContract.CampKind.STATION, "seg-a"))
        val outcome = MarchRouteContract.Contract.decide(
            request(
                segments = listOf(
                    segment("seg-a", "前段", 20.0),
                    segment("seg-b", "后段", 20.0),
                ),
                camps = camps,
            ),
        )
        assertTrue("当日预算耗尽应宿营", outcome is MarchRouteContract.MarchOutcome.Encamped)
        val encamped = outcome as MarchRouteContract.MarchOutcome.Encamped
        assertEquals("宿营点为边界驿站", "post-1", encamped.atNode.siteId)
        assertEquals("驿站等级", MarchRouteContract.CampKind.STATION, encamped.atNode.kind)
    }

    @Test
    fun `insufficient provisions for full route blocks starving`() {
        // 断粮折返：全程预计行军 3 日，余粮仅 1 日，落 Blocked(STARVING)，需朝补给点折返。
        val outcome = MarchRouteContract.Contract.decide(
            request(
                baseDailyKm = 10.0,
                provisionsDays = 1.0,
                segments = listOf(segment("seg-a", "长路段", 30.0)),
            ),
        )
        assertTrue("粮草不足应阻断断粮", outcome is MarchRouteContract.MarchOutcome.Blocked)
        val blocked = outcome as MarchRouteContract.MarchOutcome.Blocked
        assertEquals("阻断归类为断粮", MarchRouteContract.BlockReason.STARVING, blocked.reasonCode)
        assertTrue("理由应点明折返补给", blocked.reason.contains("折返补给"))
    }

    @Test
    fun `impassable roadway blocks march at that segment`() {
        // 路况阻断：雨大河涨渡口不可涉，命中封死组合，落 Blocked(ROADWAY_IMPASSABLE) 并回传命中路段。
        val outcome = MarchRouteContract.Contract.decide(
            request(
                segments = listOf(
                    segment("seg-a", "官道段", 10.0),
                    segment("seg-b", "渡口段", 8.0, impassableRainFord()),
                ),
            ),
        )
        assertTrue("不可通路段应阻断", outcome is MarchRouteContract.MarchOutcome.Blocked)
        val blocked = outcome as MarchRouteContract.MarchOutcome.Blocked
        assertEquals("阻断归类为路况不可通",
            MarchRouteContract.BlockReason.ROADWAY_IMPASSABLE, blocked.reasonCode)
        assertEquals("命中路段为渡口段", "seg-b", blocked.atSegment?.segmentId)
    }

    @Test
    fun `open field forced bivouac when station or city absent`() {
        // 无驿站 / 城池候选：仅有野地兜底点，预算耗尽仍可就地扎营，落 Encamped(OPEN_FIELD)。
        val camps = listOf(camp("field-1", "山麓野地", MarchRouteContract.CampKind.OPEN_FIELD, null))
        val outcome = MarchRouteContract.Contract.decide(
            request(
                segments = listOf(
                    segment("seg-a", "前段", 20.0),
                    segment("seg-b", "后段", 20.0),
                ),
                camps = camps,
            ),
        )
        assertTrue("无据点时野地兜底宿营", outcome is MarchRouteContract.MarchOutcome.Encamped)
        val encamped = outcome as MarchRouteContract.MarchOutcome.Encamped
        assertEquals("野地兜底等级", MarchRouteContract.CampKind.OPEN_FIELD, encamped.atNode.kind)
    }

    @Test
    fun `blocked when camp list empty and encampment required`() {
        // 无宿营点：预算耗尽需宿营但候选表为空，落 Blocked(NO_CAMP_SITE)，不许凭空造据点。
        val outcome = MarchRouteContract.Contract.decide(
            request(
                segments = listOf(
                    segment("seg-a", "前段", 20.0),
                    segment("seg-b", "后段", 20.0),
                ),
                camps = emptyList(),
            ),
        )
        assertTrue("候选表为空应阻断无宿营点", outcome is MarchRouteContract.MarchOutcome.Blocked)
        val blocked = outcome as MarchRouteContract.MarchOutcome.Blocked
        assertEquals("阻断归类为无宿营点", MarchRouteContract.BlockReason.NO_CAMP_SITE, blocked.reasonCode)
    }

    @Test
    fun `zero length segment counts as passed without consuming budget`() {
        // 边界·零长度路段：里程 0 不耗当日预算，按已通过记账；同路线另有 10 公里段仍走完。
        val outcome = MarchRouteContract.Contract.decide(
            request(
                segments = listOf(
                    segment("seg-0", "空段", 0.0),
                    segment("seg-a", "实段", 10.0),
                ),
            ),
        )
        assertTrue("零长度段不应判异常", outcome is MarchRouteContract.MarchOutcome.Marched)
        val marched = outcome as MarchRouteContract.MarchOutcome.Marched
        assertEquals("两段均计入已走完", 2, marched.segments.size)
        assertEquals("空段标识回传", "seg-0", marched.segments.first().segmentId)
    }

    @Test
    fun `zero daily cap yields insufficient data`() {
        // 边界·日行上限 0：当日无法机动，属快照数据异常，落 InsufficientData，不按宿营兜底。
        val outcome = MarchRouteContract.Contract.decide(
            request(baseDailyKm = 0.0, segments = listOf(segment("seg-a", "段", 10.0))),
        )
        assertTrue("日行上限 0 应数据不足",
            outcome is MarchRouteContract.MarchOutcome.InsufficientData)
    }

    @Test
    fun `negative provisions yields insufficient data`() {
        // 边界·粮草为负：属快照数据异常，落 InsufficientData，不按 0 兜底成断粮阻断。
        val outcome = MarchRouteContract.Contract.decide(
            request(provisionsDays = -2.0, segments = listOf(segment("seg-a", "段", 10.0))),
        )
        assertTrue("粮草为负应数据不足",
            outcome is MarchRouteContract.MarchOutcome.InsufficientData)
        if (outcome is MarchRouteContract.MarchOutcome.Blocked) {
            fail("负粮草不得兜底成断粮阻断")
        }
    }

    @Test
    fun `empty segment list yields insufficient data`() {
        // 边界·空路线：路段表为空，落 InsufficientData，不按「原地待命」兜底成宿营。
        val outcome = MarchRouteContract.Contract.decide(request(segments = emptyList()))
        assertTrue("空路线应数据不足",
            outcome is MarchRouteContract.MarchOutcome.InsufficientData)
    }

    @Test
    fun `single point route reaches terminal city camp`() {
        // 单点路线：只有一段且在预算内，终点城池据点作为到达点回传。
        val camps = listOf(camp("city-1", "临江城", MarchRouteContract.CampKind.CITY, "seg-a"))
        val outcome = MarchRouteContract.Contract.decide(
            request(
                segments = listOf(segment("seg-a", "直达段", 15.0)),
                camps = camps,
            ),
        )
        assertTrue("单点路线应推进", outcome is MarchRouteContract.MarchOutcome.Marched)
        val marched = outcome as MarchRouteContract.MarchOutcome.Marched
        assertEquals("到达点为终点城池", "city-1", marched.arrival?.siteId)
        assertEquals("城池等级", MarchRouteContract.CampKind.CITY, marched.arrival?.kind)
    }

    @Test
    fun `decision is deterministic for the same request`() {
        // 确定性：同一快照连算两次，结论必须逐字段相等；纯函数不持有随机与时钟状态。
        val snapshot = request(
            segments = listOf(
                segment("seg-a", "前段", 12.0),
                segment("seg-b", "后段", 12.0),
            ),
            camps = listOf(camp("post-1", "驿站", MarchRouteContract.CampKind.STATION, "seg-a")),
        )
        val first = MarchRouteContract.Contract.decide(snapshot)
        val second = MarchRouteContract.Contract.decide(snapshot)
        assertEquals("两次决策结论必须相等", first, second)
    }

    @Test
    fun `remaining days deduct projected march days`() {
        // 剩余天数计算：里程 15、日行上限 30、系数 1.0 → 预计 0.5 日；余粮 6.0 日 → 剩余 5.5 日。
        val outcome = MarchRouteContract.Contract.decide(
            request(
                baseDailyKm = 30.0,
                provisionsDays = 6.0,
                segments = listOf(segment("seg-a", "段", 15.0)),
            ),
        )
        assertTrue("应推进", outcome is MarchRouteContract.MarchOutcome.Marched)
        val marched = outcome as MarchRouteContract.MarchOutcome.Marched
        assertEquals("余粮 = 6.0 - 15/30", 5.5, marched.remainingDays, 1e-9)
    }

    @Test
    fun `lower weather coefficient shrinks same-day march`() {
        // 天候系数降低日行：同一段 25 公里，晴（系数 1.0）当日走完；雨（系数 0.80）折算
        // 里程 31.25 超出预算 30，当日走不完而宿营。系数只影响当日预算，不改变路段长度。
        val sunny = MarchRouteContract.Contract.decide(
            request(segments = listOf(segment("seg-a", "段", 25.0))),
        )
        val rainy = MarchRouteContract.Contract.decide(
            request(
                segments = listOf(segment("seg-a", "段", 25.0, rainHighway())),
                camps = listOf(camp("field-1", "野地", MarchRouteContract.CampKind.OPEN_FIELD, null)),
            ),
        )
        assertTrue("晴天当日可走完", sunny is MarchRouteContract.MarchOutcome.Marched)
        assertTrue("雨天降速当日走不完", rainy is MarchRouteContract.MarchOutcome.Encamped)
    }

    @Test
    fun `undetermined speed outcome yields insufficient data`() {
        // 边界·路况未知枚举：速度结果未定（缺天候 / 缺路况），落 InsufficientData，不按系数 1.0 兜底。
        val undetermined = WeatherRoadwaySpeedContract.SpeedOutcome.Undetermined("缺天候数据")
        val outcome = MarchRouteContract.Contract.decide(
            request(segments = listOf(segment("seg-a", "段", 10.0, undetermined))),
        )
        assertTrue("速度未定应数据不足",
            outcome is MarchRouteContract.MarchOutcome.InsufficientData)
    }

    @Test
    fun `negative segment length yields insufficient data`() {
        // 边界·路段里程为负：属路线数据异常，落 InsufficientData，不按 0 长度段兜底。
        val outcome = MarchRouteContract.Contract.decide(
            request(segments = listOf(segment("seg-a", "负里程段", -4.0))),
        )
        assertTrue("里程为负应数据不足",
            outcome is MarchRouteContract.MarchOutcome.InsufficientData)
    }

    @Test
    fun `zero provisions blocks starving ahead of passability check`() {
        // 断粮优先级：余粮 0 即落 STARVING 阻断，先于路段可通行性记账；不因路况良好而放行。
        val outcome = MarchRouteContract.Contract.decide(
            request(
                provisionsDays = 0.0,
                segments = listOf(segment("seg-a", "可通路", 10.0)),
            ),
        )
        assertTrue("余粮 0 应断粮阻断", outcome is MarchRouteContract.MarchOutcome.Blocked)
        val blocked = outcome as MarchRouteContract.MarchOutcome.Blocked
        assertEquals("归类为断粮", MarchRouteContract.BlockReason.STARVING, blocked.reasonCode)
        assertNull("断粮阻断不挂具体命中路段", blocked.atSegment)
    }
}
