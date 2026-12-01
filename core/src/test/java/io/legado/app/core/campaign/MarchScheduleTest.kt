package io.legado.app.core.campaign

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 行军日程与辎重消耗推演契约单测（纯 JVM，不依赖 Android / Compose 运行时）。
 * 口径：按期抵达 → Scheduled；可抵达但逾期 → Delayed；未抵达断粮 → Starved；
 * 越界字段 / 非法标识 → InsufficientData。系数口径见 [MarchScheduleContract.Contract] 常量 KDoc。
 */
class MarchScheduleTest {

    /** 请求构造器：默认 100 兵、日行 30 公里、出发日 0、限期 10 日、里程 120 公里、
     *  初始粮草 1000、平原晴天、无补给点；边界用例逐项覆盖。 */
    private fun request(
        strength: Double = 100.0,
        baseDailyKm: Double = 30.0,
        startDay: Int = 0,
        deadlineDays: Int = 10,
        distanceKm: Double = 120.0,
        initialRations: Double = 1000.0,
        terrain: MarchScheduleContract.MarchTerrain = MarchScheduleContract.MarchTerrain.PLAIN,
        weather: MarchScheduleContract.MarchWeather = MarchScheduleContract.MarchWeather.SUNNY,
        points: List<MarchScheduleContract.SupplyPoint> = emptyList(),
    ) = MarchScheduleContract.MarchScheduleRequest(
        armyId = "army-1",
        armyName = "推演军",
        strength = strength,
        baseDailyKm = baseDailyKm,
        startDay = startDay,
        deadlineDays = deadlineDays,
        routeDistanceKm = distanceKm,
        initialRations = initialRations,
        terrain = terrain,
        weather = weather,
        supplyPoints = points,
    )

    /** 补给点构造器：默认里程 60 公里、容量 300、单兵征发上限 3.0。 */
    private fun point(
        id: String,
        atKm: Double = 60.0,
        capacity: Double = 300.0,
        requisitionPerSoldier: Double = 3.0,
    ) = MarchScheduleContract.SupplyPoint(
        pointId = id,
        pointName = "补给点$id",
        atKm = atKm,
        capacity = capacity,
        requisitionPerSoldier = requisitionPerSoldier,
    )

    @Test
    fun `plain sunny marches day by day and arrives on time`() {
        // 平原晴天：日行 30 公里，里程 120 → 4 日抵达；日粮耗 100，4 日后余粮 600。
        val outcome = MarchScheduleContract.Contract.schedule(request())
        assertTrue("平原晴天应按期抵达", outcome is MarchScheduleContract.MarchScheduleOutcome.Scheduled)
        val scheduled = outcome as MarchScheduleContract.MarchScheduleOutcome.Scheduled
        assertEquals("行军日数 = 120 ÷ 30", 4, scheduled.days)
        assertEquals("抵达日 = 出发日 0 + 4", 4, scheduled.arrivalDay)
        assertEquals("逐日节点数 = 4", 4, scheduled.supply.nodes.size)
        assertEquals("末日累计里程 = 120 公里", 120.0,
            scheduled.supply.nodes.last().cumulativeKm, 1e-9)
        assertEquals("四日后余粮 = 1000 − 400", 600.0, scheduled.supply.finalRations, 1e-9)
    }

    @Test
    fun `mountain terrain slows march down`() {
        // 山地系数 0.60：日行 18 公里，120 公里需 7 日；平原同口径仅 4 日。
        val plain = MarchScheduleContract.Contract.schedule(request())
        val mountain = MarchScheduleContract.Contract.schedule(
            request(terrain = MarchScheduleContract.MarchTerrain.MOUNTAIN),
        )
        val plainDays = (plain as MarchScheduleContract.MarchScheduleOutcome.Scheduled).days
        val mountainDays = (mountain as MarchScheduleContract.MarchScheduleOutcome.Scheduled).days
        assertTrue("山地日数应多于平原", mountainDays > plainDays)
        assertEquals("山地日行 18 公里，120 公里需 7 日", 7, mountainDays)
    }

    @Test
    fun `marsh is the slowest land terrain`() {
        // 同里程同天候：平原 4 ≤ 丘陵 5 ≤ 山地 7 ≤ 沼泽 9；沼泽为陆地最慢档。
        val byTerrain = listOf(
            MarchScheduleContract.MarchTerrain.PLAIN,
            MarchScheduleContract.MarchTerrain.HILL,
            MarchScheduleContract.MarchTerrain.MOUNTAIN,
            MarchScheduleContract.MarchTerrain.MARSH,
        ).associateWith { terrain ->
            (MarchScheduleContract.Contract.schedule(request(terrain = terrain))
                as MarchScheduleContract.MarchScheduleOutcome.Scheduled).days
        }
        assertTrue("平原日数 ≤ 丘陵", byTerrain[MarchScheduleContract.MarchTerrain.PLAIN]!! <=
            byTerrain[MarchScheduleContract.MarchTerrain.HILL]!!)
        assertTrue("丘陵日数 ≤ 山地", byTerrain[MarchScheduleContract.MarchTerrain.HILL]!! <=
            byTerrain[MarchScheduleContract.MarchTerrain.MOUNTAIN]!!)
        assertTrue("山地日数 ≤ 沼泽", byTerrain[MarchScheduleContract.MarchTerrain.MOUNTAIN]!! <=
            byTerrain[MarchScheduleContract.MarchTerrain.MARSH]!!)
        assertEquals("沼泽日行 13.5 公里，120 公里需 9 日", 9,
            byTerrain[MarchScheduleContract.MarchTerrain.MARSH])
    }

    @Test
    fun `rain raises daily grain consumption`() {
        // 雨天文耗 ×1.25：首日余粮 300 − 125 = 175；晴天首日余粮 300 − 100 = 200。
        val sunny = MarchScheduleContract.Contract.schedule(
            request(distanceKm = 30.0, initialRations = 300.0),
        )
        val rain = MarchScheduleContract.Contract.schedule(
            request(
                distanceKm = 30.0,
                initialRations = 300.0,
                weather = MarchScheduleContract.MarchWeather.RAIN,
            ),
        )
        val sunnyFirst = (sunny as MarchScheduleContract.MarchScheduleOutcome.Scheduled).supply.nodes.first()
        val rainFirst = (rain as MarchScheduleContract.MarchScheduleOutcome.Scheduled).supply.nodes.first()
        assertEquals("晴天首日余粮", 200.0, sunnyFirst.rationsAfter, 1e-9)
        assertEquals("雨天首日余粮 = 300 − 100 × 1.25", 175.0, rainFirst.rationsAfter, 1e-9)
        assertTrue("雨天余粮应低于晴天", rainFirst.rationsAfter < sunnyFirst.rationsAfter)
    }

    @Test
    fun `snow is the slowest weather`() {
        // 同地形同里程：晴 4 日 ≤ 雨 5 日 ≤ 雪 8 日；雪天为三类天气最慢档。
        val byWeather = listOf(
            MarchScheduleContract.MarchWeather.SUNNY,
            MarchScheduleContract.MarchWeather.RAIN,
            MarchScheduleContract.MarchWeather.SNOW,
        ).associateWith { weather ->
            (MarchScheduleContract.Contract.schedule(request(weather = weather))
                as MarchScheduleContract.MarchScheduleOutcome.Scheduled).days
        }
        assertTrue("晴天日数 ≤ 雨天", byWeather[MarchScheduleContract.MarchWeather.SUNNY]!! <=
            byWeather[MarchScheduleContract.MarchWeather.RAIN]!!)
        assertTrue("雨天日数 ≤ 雪天", byWeather[MarchScheduleContract.MarchWeather.RAIN]!! <=
            byWeather[MarchScheduleContract.MarchWeather.SNOW]!!)
        assertEquals("雪天日行 16.5 公里，120 公里需 8 日", 8,
            byWeather[MarchScheduleContract.MarchWeather.SNOW])
    }

    @Test
    fun `supply point replenishes depleted rations`() {
        // 初始粮草仅 1.5 日量；第 2 日途经 45 公里处补给点补 300，方得以走完全程。
        val points = listOf(point(id = "p1", atKm = 45.0, capacity = 300.0))
        val outcome = MarchScheduleContract.Contract.schedule(
            request(initialRations = 150.0, points = points),
        )
        assertTrue("补给点补足后应按期抵达", outcome is MarchScheduleContract.MarchScheduleOutcome.Scheduled)
        val scheduled = outcome as MarchScheduleContract.MarchScheduleOutcome.Scheduled
        val resupplyNode = scheduled.supply.nodes.first { it.pointId == "p1" }
        assertEquals("补给点实发 300", 300.0, resupplyNode.resupplied, 1e-9)
        assertTrue("收口余粮应 > 0", scheduled.supply.finalRations > 0.0)
    }

    @Test
    fun `requisition amount takes the smaller of capacity and per-soldier cap`() {
        // 容量 50 < 单兵上限 3.0 × 100 兵 = 300；实发取小 = 50。
        val points = listOf(point(id = "p1", atKm = 45.0, capacity = 50.0))
        val outcome = MarchScheduleContract.Contract.schedule(
            request(initialRations = 400.0, points = points),
        )
        val scheduled = outcome as MarchScheduleContract.MarchScheduleOutcome.Scheduled
        val resupplyNode = scheduled.supply.nodes.first { it.pointId == "p1" }
        assertEquals("实发取容量上限 50", 50.0, resupplyNode.resupplied, 1e-9)
    }

    @Test
    fun `arrival within deadline is scheduled`() {
        // 4 日抵达，限期 10 日，余量 6 日 → Scheduled。
        val outcome = MarchScheduleContract.Contract.schedule(request(deadlineDays = 10))
        assertTrue("限期内应落 Scheduled", outcome is MarchScheduleContract.MarchScheduleOutcome.Scheduled)
        val scheduled = outcome as MarchScheduleContract.MarchScheduleOutcome.Scheduled
        assertTrue("抵达日不晚于限期", scheduled.arrivalDay <= 10)
    }

    @Test
    fun `overrun returns delayed with shortfall days`() {
        // 里程 300 公里、日行 30 → 10 日；限期 5 日，逾期 5 日 → Delayed。
        val outcome = MarchScheduleContract.Contract.schedule(
            request(distanceKm = 300.0, deadlineDays = 5, initialRations = 2000.0),
        )
        assertTrue("逾期应落 Delayed", outcome is MarchScheduleContract.MarchScheduleOutcome.Delayed)
        val delayed = outcome as MarchScheduleContract.MarchScheduleOutcome.Delayed
        assertEquals("行军日数 = 10", 10, delayed.days)
        assertEquals("逾期日数 = 10 − 5", 5, delayed.shortfall)
        assertTrue("理由应写明逾期", delayed.reason.contains("逾期"))
    }

    @Test
    fun `starve day computed before arrival`() {
        // 日粮耗 100，初始 250：第 1 日余 150、第 2 日余 50、第 3 日见底 → 断粮日 3。
        val outcome = MarchScheduleContract.Contract.schedule(
            request(initialRations = 250.0),
        )
        assertTrue("粮草不继应落 Starved", outcome is MarchScheduleContract.MarchScheduleOutcome.Starved)
        val starved = outcome as MarchScheduleContract.MarchScheduleOutcome.Starved
        assertEquals("断粮日 = 第 3 日", 3, starved.starveDay)
        assertEquals("断粮前推进日数 = 3", 3, starved.days)
        assertTrue("收口余粮应 ≤ 0", starved.supply.finalRations <= 0.0)
    }

    @Test
    fun `post-starvation decay and collapse risk day`() {
        // 断粮撑持窗口 3 日：断粮日 3 → 溃散风险日 6；每日战力折损两成。
        val outcome = MarchScheduleContract.Contract.schedule(request(initialRations = 250.0))
        val starved = outcome as MarchScheduleContract.MarchScheduleOutcome.Starved
        assertEquals("溃散风险日 = 断粮日 3 + 窗口 3", 6, starved.collapseRiskDay)
        assertEquals("断粮次日战力 = 100 × 0.8", 80.0,
            MarchScheduleContract.Contract.projectedStrength(100.0, 1), 1e-9)
        assertEquals("断粮两日战力 = 100 × 0.8²", 64.0,
            MarchScheduleContract.Contract.projectedStrength(100.0, 2), 1e-9)
    }

    @Test
    fun `zero strength rejected as insufficient data`() {
        val outcome = MarchScheduleContract.Contract.schedule(request(strength = 0.0))
        assertTrue("零兵应落 InsufficientData",
            outcome is MarchScheduleContract.MarchScheduleOutcome.InsufficientData)
        val issue = outcome as MarchScheduleContract.MarchScheduleOutcome.InsufficientData
        assertTrue("理由应写明兵力越界", issue.reason.contains("兵力"))
    }

    @Test
    fun `zero deadline rejected as insufficient data`() {
        val outcome = MarchScheduleContract.Contract.schedule(request(deadlineDays = 0))
        assertTrue("限期 0 应落 InsufficientData",
            outcome is MarchScheduleContract.MarchScheduleOutcome.InsufficientData)
        val issue = outcome as MarchScheduleContract.MarchScheduleOutcome.InsufficientData
        assertTrue("理由应写明限期越界", issue.reason.contains("限期"))
    }

    @Test
    fun `identical inputs yield identical outcome deterministically`() {
        // 两次同参推演结果必须深等；排序兜底到标识，禁抽签。
        val first = MarchScheduleContract.Contract.schedule(request())
        val second = MarchScheduleContract.Contract.schedule(request())
        assertEquals("同参两次推演结果应一致", first, second)
    }

    @Test
    fun `zero daily mileage rejected as insufficient data`() {
        val outcome = MarchScheduleContract.Contract.schedule(request(baseDailyKm = 0.0))
        assertTrue("日行程 0 应落 InsufficientData",
            outcome is MarchScheduleContract.MarchScheduleOutcome.InsufficientData)
    }

    @Test
    fun `negative supply capacity rejected as insufficient data`() {
        val points = listOf(point(id = "p1", capacity = -5.0))
        val outcome = MarchScheduleContract.Contract.schedule(request(points = points))
        assertTrue("补给点容量为负应落 InsufficientData",
            outcome is MarchScheduleContract.MarchScheduleOutcome.InsufficientData)
        val issue = outcome as MarchScheduleContract.MarchScheduleOutcome.InsufficientData
        assertTrue("理由应写明容量为负", issue.reason.contains("容量"))
    }

    @Test
    fun `negative start day rejected as insufficient data`() {
        val outcome = MarchScheduleContract.Contract.schedule(request(startDay = -1))
        assertTrue("出发日为负应落 InsufficientData",
            outcome is MarchScheduleContract.MarchScheduleOutcome.InsufficientData)
        val issue = outcome as MarchScheduleContract.MarchScheduleOutcome.InsufficientData
        assertTrue("理由应写明出发日非法", issue.reason.contains("出发日"))
    }
}
