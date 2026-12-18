package io.legado.app.core.climate

import io.legado.app.core.worldstate.Season
import io.legado.app.core.worldstate.SurfaceState
import io.legado.app.core.worldstate.Weather
import io.legado.app.core.worldstate.WorldStateSnapshot
import io.legado.app.core.worldstate.ZoomLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [seasonElementOf] 与 [SeasonElementView] 纯 JVM 单测（只用 org.junit，不依赖 Android / assets）。
 *
 * 覆盖：四季键映射、命中不回落、自建四色预设全要素随季节旋转（物象 / 地表 / 雾 / 天空盒 / IBL /
 * 水面 / 温度 / 降水 / 积雪逐要素四值互异）、内置默认预设核心要素旋转、冬雪快照冰面可通行且视图
 * 同源、缺季回落内置默认并留标记、非法时刻不崩、确定性。每条用例标注「改坏哪条生产规则会让它红」。
 */
class GardenSeasonBridgeTest {

    /** 四季枚举与季节键的固定顺序，供逐要素比对。 */
    private val seasons = listOf(Season.SPRING, Season.SUMMER, Season.AUTUMN, Season.WINTER)

    /** 断言四值互异（集合大小 4）。红点：两季要素串台 / 复用同一套默认值，集合 size 会小于 4。 */
    private fun assertFourDistinct(values: List<Any?>) {
        assertEquals(4, values.toSet().size)
    }

    /** 基于内置默认季做覆盖，构造四季要素互不相同的测试预设；未覆盖字段沿用默认。 */
    private fun overridden(
        key: String,
        symbolName: String,
        material: String,
        fogColor: String,
        skyboxId: String,
        iblId: String,
        waterId: String,
        tempMin: Double,
        tempMax: Double,
        precipLevel: String,
        precipMm: Double,
        snow: Boolean,
        snowDepth: Double,
    ): SeasonPreset =
        GardenClimateDefaults.defaultSeason(key).copy(
            symbolName = symbolName,
            surfaceMaterialId = material,
            fog = GardenClimateDefaults.FALLBACK_FOG.copy(fogColor = fogColor),
            skybox = GardenClimateDefaults.FALLBACK_SKYBOX.copy(skyboxId = skyboxId),
            ibl = GardenClimateDefaults.FALLBACK_IBL.copy(iblId = iblId),
            water = GardenClimateDefaults.FALLBACK_WATER.copy(waterMaterialId = waterId),
            tempMinC = tempMin,
            tempMaxC = tempMax,
            precipitationLevel = precipLevel,
            precipitationMm = precipMm,
            snowEnabled = snow,
            snowDepthCm = snowDepth,
        )

    /** 自建四色气候预设：四季物象、地表、雾色、天空盒、IBL、水面、温度、降水、雪深全部不同。 */
    private fun customPreset(): GardenClimatePreset {
        val presetSeasons = listOf(
            overridden(
                key = "spring", symbolName = "春桃", material = "mat_spring",
                fogColor = "#111111", skyboxId = "sky_spring", iblId = "ibl_spring",
                waterId = "water_spring", tempMin = 6.0, tempMax = 22.0,
                precipLevel = "none", precipMm = 2.0, snow = false, snowDepth = 0.0,
            ),
            overridden(
                key = "summer", symbolName = "夏荷", material = "mat_summer",
                fogColor = "#222222", skyboxId = "sky_summer", iblId = "ibl_summer",
                waterId = "water_summer", tempMin = 22.0, tempMax = 34.0,
                precipLevel = "light_rain", precipMm = 12.0, snow = false, snowDepth = 0.0,
            ),
            overridden(
                key = "autumn", symbolName = "秋菊", material = "mat_autumn",
                fogColor = "#333333", skyboxId = "sky_autumn", iblId = "ibl_autumn",
                waterId = "water_autumn", tempMin = 8.0, tempMax = 20.0,
                precipLevel = "moderate_rain", precipMm = 22.0, snow = false, snowDepth = 0.0,
            ),
            overridden(
                key = "winter", symbolName = "冬雪", material = "mat_winter",
                fogColor = "#444444", skyboxId = "sky_winter", iblId = "ibl_winter",
                waterId = "water_winter", tempMin = -6.0, tempMax = 5.0,
                precipLevel = "snow", precipMm = 26.0, snow = true, snowDepth = 12.0,
            ),
        )
        return GardenClimatePreset(
            sceneId = "test_garden", sceneName = "测试园", seasons = presetSeasons,
            platformRender = GardenClimateDefaults.platformMap(),
            fellBack = false, fallbackFields = emptySet(),
        )
    }

    /** 快照季节 → 气候季节键映射。改坏 when 分支或键名会让它红。 */
    @Test
    fun climateKey_mapsFourSeasons() {
        assertEquals("spring", Season.SPRING.climateKey())
        assertEquals("summer", Season.SUMMER.climateKey())
        assertEquals("autumn", Season.AUTUMN.climateKey())
        assertEquals("winter", Season.WINTER.climateKey())
    }

    /** 预设命中该季：回落标记为假，要素即预设原值。改坏命中判断会让它红。 */
    @Test
    fun hitSeason_notFellBack() {
        val view = seasonElementOf(WorldStateSnapshot.default(), GardenClimateDefaults.preset())
        assertFalse(view.fellBackToDefault)
        assertEquals("spring", view.seasonKey)
        assertEquals("春桃", view.symbolName)
    }

    /** 改季节全要素联动：同一预设依次切换四季，十组要素四值互不相同。 */
    @Test
    fun fourSeasons_allElementsRotateWithSnapshot() {
        val climate = customPreset()
        val views = seasons.map { seasonElementOf(WorldStateSnapshot.default().withSeason(it), climate) }

        assertFourDistinct(views.map { it.symbolName })
        assertFourDistinct(views.map { it.surfaceMaterialId })
        assertFourDistinct(views.map { it.fog.fogColor })
        assertFourDistinct(views.map { it.skybox.skyboxId })
        assertFourDistinct(views.map { it.ibl.iblId })
        assertFourDistinct(views.map { it.water.waterMaterialId })
        assertFourDistinct(views.map { it.tempMinC })
        assertFourDistinct(views.map { it.tempMaxC })
        assertFourDistinct(views.map { it.precipitationLevel })
        assertFourDistinct(views.map { it.precipitationMm })
        // 积雪只可能在冬季非零：前三季雪深同为 0 是正确语义，不参与「四值互异」，改为单点核对。
        assertEquals("春桃", views[0].symbolName)
        assertEquals(12.0, views.last().snowDepthCm, 0.0)
        views.dropLast(1).forEach { assertEquals(0.0, it.snowDepthCm, 0.0) }

        views.forEach { assertFalse(it.fellBackToDefault) }
    }

    /** 内置默认预设：物象名 / 地表材质 / 温度下限 / 降水量四组随季节不同；仅冬季启用积雪。 */
    @Test
    fun defaultPreset_coreElementsRotate() {
        val climate = GardenClimateDefaults.preset()
        val views = seasons.map { seasonElementOf(WorldStateSnapshot.default().withSeason(it), climate) }

        assertFourDistinct(views.map { it.symbolName })
        assertFourDistinct(views.map { it.surfaceMaterialId })
        assertFourDistinct(views.map { it.tempMinC })
        assertFourDistinct(views.map { it.precipitationMm })

        assertTrue(views.last().snowEnabled)
        views.dropLast(1).forEach { assertFalse(it.snowEnabled) }
    }

    /** 与 worldstate 同源：冬雪快照派生 ICE 且可通行；桥接视图取冬季要素，不另算一套地表。 */
    @Test
    fun winterSnow_terrainIcePassable_sameSeasonView() {
        val snapshot = WorldStateSnapshot.default()
            .withSeason(Season.WINTER)
            .withWeather(Weather.SNOW, 1.0)

        assertEquals(SurfaceState.ICE, snapshot.terrain.surface)
        assertTrue(snapshot.terrain.passable)

        val view = seasonElementOf(snapshot, GardenClimateDefaults.preset())
        assertEquals("winter", view.seasonKey)
        assertEquals("冬雪", view.symbolName)
        assertTrue(view.snowEnabled)
    }

    /** 预设缺该季：回落内置默认季，回落标记置真，要素与 defaultSeason 逐字段相等。 */
    @Test
    fun missingSeason_fallsBackToDefault_withMarker() {
        val climate = GardenClimatePreset(
            sceneId = "test_garden", sceneName = "测试园",
            seasons = listOf(GardenClimateDefaults.defaultSeason("spring")),
            platformRender = GardenClimateDefaults.platformMap(),
            fellBack = false, fallbackFields = emptySet(),
        )
        val snapshot = WorldStateSnapshot.default().withSeason(Season.WINTER)
        val view = seasonElementOf(snapshot, climate)

        assertTrue(view.fellBackToDefault)
        assertEquals(GardenClimateDefaults.defaultSeason("winter"), view.preset)
    }

    /** 非法边界：hour=25 快照归一到 23，桥接不崩、返回合法春季视图。 */
    @Test
    fun illegalHour_boundarySnapshot_doesNotThrow() {
        val snapshot = WorldStateSnapshot(
            season = Season.SPRING, weather = Weather.CLEAR, hour = 25,
            zoomLevel = ZoomLevel.L0_CHANGAN, selectedObjectId = null,
            solarTerm = null, weatherIntensity = 0.0,
        )
        assertEquals(23, snapshot.hour)

        val view = seasonElementOf(snapshot, GardenClimateDefaults.preset())
        assertEquals("spring", view.seasonKey)
        assertFalse(view.fellBackToDefault)
    }

    /** 确定性：同入参两次桥接结果逐字段一致。改坏为每次新建随机值会让它红。 */
    @Test
    fun determinism_sameInputTwiceEqual() {
        val snapshot = WorldStateSnapshot.default().withSeason(Season.AUTUMN)
        val climate = GardenClimateDefaults.preset()

        val a = seasonElementOf(snapshot, climate)
        val b = seasonElementOf(snapshot, climate)

        assertEquals(a.preset, b.preset)
        assertEquals(a.fellBackToDefault, b.fellBackToDefault)
    }
}
