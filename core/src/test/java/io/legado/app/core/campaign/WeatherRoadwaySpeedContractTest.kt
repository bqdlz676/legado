package io.legado.app.core.campaign

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * 天候 / 路况速度系数契约单测（纯 JVM，不依赖 Android / Compose 运行时）。
 *
 * 锁定口径：晴 + 官道基准 1.00；封死组合走 Impassable；缺数据 / 未知标签走 Undetermined；
 * 可通行系数恒为两因子乘积；政策层把系数折算成当日里程，阻断与未定态不兜底成正常行军。
 */
class WeatherRoadwaySpeedContractTest {

    private fun destination() = MapFocusContract.FocusEntity(
        id = "zunyi",
        name = "遵义",
        lat = 27.7,
        lng = 106.9,
        tier = 1,
    )

    private fun context(
        baseDailyKm: Double,
        layers: MapLayerContract.LayerState = MapLayerContract.LayerState.DEFAULT,
        destination: MapFocusContract.FocusEntity? = destination(),
    ) = MarchAdvancePolicy.MarchContext(
        baseDailyKm = baseDailyKm,
        destination = destination,
        visibleLayers = layers,
    )

    @Test
    fun `sunny highway keeps baseline coefficient one`() {
        // 主路径：基准天气 + 基准路况，综合系数必须为 1.00，不夹带额外折减。
        val outcome = WeatherRoadwaySpeedContract.Contract.resolve(
            WeatherRoadwaySpeedContract.WeatherKind.SUNNY,
            WeatherRoadwaySpeedContract.RoadwayKind.HIGHWAY,
        )
        assertTrue("晴 + 官道应可通行", outcome is WeatherRoadwaySpeedContract.SpeedOutcome.Passable)
        val passable = outcome as WeatherRoadwaySpeedContract.SpeedOutcome.Passable
        assertEquals("晴 + 官道基准系数 1.00", 1.0, passable.coefficient, 1e-9)
    }

    @Test
    fun `rain on ford is impassable and carries reason`() {
        // 可通行性为否：雨大河涨渡口封死，结果必须是 Impassable 且带中文理由。
        val outcome = WeatherRoadwaySpeedContract.Contract.resolve(
            WeatherRoadwaySpeedContract.WeatherKind.RAIN,
            WeatherRoadwaySpeedContract.RoadwayKind.FORD,
        )
        assertTrue("雨 + 涉水应判不可通行", outcome is WeatherRoadwaySpeedContract.SpeedOutcome.Impassable)
        val blocked = outcome as WeatherRoadwaySpeedContract.SpeedOutcome.Impassable
        assertTrue("不可通行理由应点明渡口", blocked.reason.contains("渡口"))
    }

    @Test
    fun `missing weather or roadway yields undetermined not default one`() {
        // 缺数据：任一输入为 null 必须 Undetermined，不许静默按 1.0 兜底。
        val missingWeather = WeatherRoadwaySpeedContract.Contract.resolve(
            null,
            WeatherRoadwaySpeedContract.RoadwayKind.HIGHWAY,
        )
        val missingRoadway = WeatherRoadwaySpeedContract.Contract.resolve(
            WeatherRoadwaySpeedContract.WeatherKind.SUNNY,
            null,
        )
        assertTrue("缺天候应未定", missingWeather is WeatherRoadwaySpeedContract.SpeedOutcome.Undetermined)
        assertTrue("缺路况应未定", missingRoadway is WeatherRoadwaySpeedContract.SpeedOutcome.Undetermined)
        if (missingWeather is WeatherRoadwaySpeedContract.SpeedOutcome.Passable) {
            fail("缺天候不得返回可通行系数")
        }
    }

    @Test
    fun `unrecognized label resolves to undetermined`() {
        // 未知枚举：规格外标签（台风 / 栈道）解析为 null，查表落 Undetermined，不猜最近条目。
        val weather = WeatherRoadwaySpeedContract.Contract.parseWeather("台风")
        val roadway = WeatherRoadwaySpeedContract.Contract.parseRoadway("栈道")
        assertEquals("未知天气标签解析不出", null, weather)
        assertEquals("未知路况标签解析不出", null, roadway)
        val outcome = WeatherRoadwaySpeedContract.Contract.resolve(weather, roadway)
        assertTrue("未知标签组合应未定", outcome is WeatherRoadwaySpeedContract.SpeedOutcome.Undetermined)
    }

    @Test
    fun `extreme weather stacked on worst mud stays passable with low coefficient`() {
        // 极端叠加：雪 + 泥泞仍可通行，但系数压到两因子乘积低位，不得判成不可通行。
        val outcome = WeatherRoadwaySpeedContract.Contract.resolve(
            WeatherRoadwaySpeedContract.WeatherKind.SNOW,
            WeatherRoadwaySpeedContract.RoadwayKind.MUD,
        )
        assertTrue("雪 + 泥泞应仍可通行", outcome is WeatherRoadwaySpeedContract.SpeedOutcome.Passable)
        val passable = outcome as WeatherRoadwaySpeedContract.SpeedOutcome.Passable
        val expected = WeatherRoadwaySpeedContract.WeatherKind.SNOW.factor *
            WeatherRoadwaySpeedContract.RoadwayKind.MUD.factor
        assertEquals("雪 + 泥泞系数为两因子乘积", expected, passable.coefficient, 1e-9)
        assertTrue("极端叠加系数应低于 0.5", passable.coefficient < 0.5)
        assertTrue("系数不得为负或零", passable.coefficient > 0.0)
    }

    @Test
    fun `combination consistency coefficient equals product across all pairs`() {
        // 组合一致性：所有可通行组合的系数恒为天候因子 × 路况因子，且交换天气 / 路况口径对称；
        // 全部可通行系数落在 (0, 1]，不出现越界魔法数。
        for (weather in WeatherRoadwaySpeedContract.WeatherKind.entries) {
            for (roadway in WeatherRoadwaySpeedContract.RoadwayKind.entries) {
                val outcome = WeatherRoadwaySpeedContract.Contract.resolve(weather, roadway)
                when (outcome) {
                    is WeatherRoadwaySpeedContract.SpeedOutcome.Passable -> {
                        val expected = weather.factor * roadway.factor
                        assertEquals("${weather.name}+${roadway.name} 系数等于乘积",
                            expected, outcome.coefficient, 1e-9)
                        assertTrue("系数应 ≤ 1", outcome.coefficient <= 1.0 + 1e-9)
                        assertTrue("系数应 > 0", outcome.coefficient > 0.0)
                    }
                    is WeatherRoadwaySpeedContract.SpeedOutcome.Impassable ->
                        assertTrue("封死组合必须在涉水档", roadway == WeatherRoadwaySpeedContract.RoadwayKind.FORD)
                    is WeatherRoadwaySpeedContract.SpeedOutcome.Undetermined ->
                        fail("封闭枚举输入不应出现未定态")
                }
            }
        }
    }

    @Test
    fun `policy corrected distance equals base times coefficient`() {
        // 政策主路径：晴 + 官道系数 1.00，当日里程 = 基础里程 × 系数；路线层可见标志只读图层快照。
        val layers = MapLayerContract.LayerState(
            visible = MapLayerContract.LayerState.DEFAULT.visible +
                MapLayerContract.CampaignLayer.ROUTE,
        )
        val outcome = WeatherRoadwaySpeedContract.Contract.resolve(
            WeatherRoadwaySpeedContract.WeatherKind.SUNNY,
            WeatherRoadwaySpeedContract.RoadwayKind.HIGHWAY,
        )
        val advance = MarchAdvancePolicy.Policy.advance(context(baseDailyKm = 20.0, layers = layers), outcome)
        assertTrue("应给出修正后里程", advance is MarchAdvancePolicy.MarchAdvance.Corrected)
        val corrected = advance as MarchAdvancePolicy.MarchAdvance.Corrected
        assertEquals("修正里程 = 基础里程 × 系数", 20.0, corrected.adjustedKm, 1e-9)
        assertTrue("路线层可见标志应读自图层快照", corrected.routeLayerVisible)
    }

    @Test
    fun `policy blocks advance when outcome impassable`() {
        // 政策阻断：不可通行结果下当日不推进，落成 Blocked，不带修正里程。
        val outcome = WeatherRoadwaySpeedContract.Contract.resolve(
            WeatherRoadwaySpeedContract.WeatherKind.FOG,
            WeatherRoadwaySpeedContract.RoadwayKind.FORD,
        )
        val advance = MarchAdvancePolicy.Policy.advance(context(baseDailyKm = 20.0), outcome)
        assertTrue("不可通行应阻断推进", advance is MarchAdvancePolicy.MarchAdvance.Blocked)
        val blocked = advance as MarchAdvancePolicy.MarchAdvance.Blocked
        assertEquals("阻断理由回源自查表结果", outcome.let {
            (it as WeatherRoadwaySpeedContract.SpeedOutcome.Impassable).reason
        }, blocked.reason)
    }

    @Test
    fun `policy unspecified when destination missing or base distance negative`() {
        // 政策缺数据：缺目的地实体、基础里程为负，均落 Unspecified，不按正常行军兜底。
        val missingDestination = MarchAdvancePolicy.Policy.advance(
            context(baseDailyKm = 20.0, destination = null),
            WeatherRoadwaySpeedContract.Contract.resolve(
                WeatherRoadwaySpeedContract.WeatherKind.SUNNY,
                WeatherRoadwaySpeedContract.RoadwayKind.HIGHWAY,
            ),
        )
        val negativeBase = MarchAdvancePolicy.Policy.advance(
            context(baseDailyKm = -5.0),
            WeatherRoadwaySpeedContract.Contract.resolve(
                WeatherRoadwaySpeedContract.WeatherKind.SUNNY,
                WeatherRoadwaySpeedContract.RoadwayKind.HIGHWAY,
            ),
        )
        assertTrue("缺目的地应未定", missingDestination is MarchAdvancePolicy.MarchAdvance.Unspecified)
        assertTrue("基础里程为负应未定", negativeBase is MarchAdvancePolicy.MarchAdvance.Unspecified)
    }

    @Test
    fun `hidden route layer does not block march but records flag false`() {
        // 关闭语义对账：路线层被关只是渲染闸门，不阻断行军；政策只把可见标志记成 false。
        val outcome = WeatherRoadwaySpeedContract.Contract.resolve(
            WeatherRoadwaySpeedContract.WeatherKind.RAIN,
            WeatherRoadwaySpeedContract.RoadwayKind.HIGHWAY,
        )
        val advance = MarchAdvancePolicy.Policy.advance(context(baseDailyKm = 15.0), outcome)
        assertTrue("路线层关闭不应阻断行军", advance is MarchAdvancePolicy.MarchAdvance.Corrected)
        val corrected = advance as MarchAdvancePolicy.MarchAdvance.Corrected
        assertFalse("路线层关闭标志应记为 false", corrected.routeLayerVisible)
        val expected = 15.0 * WeatherRoadwaySpeedContract.WeatherKind.RAIN.factor
        assertEquals("雨天气候折减后的里程", expected, corrected.adjustedKm, 1e-9)
    }
}
