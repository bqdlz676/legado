package io.legado.app.core.climate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [GardenClimateParser] 纯 JVM 单测（只用 org.junit，不依赖 Android / assets）。
 *
 * 覆盖：合法 JSON 全字段解析、四季物象齐全、雾曲线 / 平台映射解析、缺字段回落、坏 JSON
 * 整体回落且不抛、未知枚举回落、越界数值夹紧、空季节列表回落、默认值本身合法、确定性、
 * 非对象根回落。每条用例标注「改坏哪条生产规则会让它红」。
 */
class GardenClimateParserTest {

    /** 最小合法全字段 JSON：结构对齐 assets/scene/garden/climate.json，四季 + 两平台档齐全。 */
    private val fullJson = """
        {
          "scene_id": "daguanyuan",
          "scene_name": "大观园",
          "seasons": [
            {
              "season": "spring", "season_name": "春",
              "symbol_id": "peach_blossom", "symbol_name": "春桃",
              "symbol_description": "桃枝灼灼",
              "generation_rule": "桃株布点",
              "temperature": {"min_c": 6.0, "max_c": 22.0},
              "precipitation": {"level": "light_rain", "mm": 18.0},
              "snow_cover": {"enabled": false, "depth_cm": 0.0},
              "surface_material_id": "spring_lawn",
              "fog": {"fog_start": 12.0, "fog_end": 60.0, "fog_color": "#C9D8E6",
                      "initial_fog": 0.35, "mid_duration": 4.0, "max_duration": 12.0},
              "skybox": {"skybox_id": "skybox_spring", "sun_elevation_deg": 48.0, "sun_azimuth_deg": 135.0},
              "ibl": {"ibl_id": "ibl_spring", "intensity": 0.85},
              "water_material": {"water_material_id": "water_spring", "roughness": 0.15, "reflectance": 0.60}
            },
            {
              "season": "summer", "season_name": "夏",
              "symbol_id": "lotus", "symbol_name": "夏荷",
              "symbol_description": "荷塘接天",
              "generation_rule": "荷叶按水面生成",
              "temperature": {"min_c": 22.0, "max_c": 34.0},
              "precipitation": {"level": "moderate_rain", "mm": 32.0},
              "snow_cover": {"enabled": false, "depth_cm": 0.0},
              "surface_material_id": "summer_pond",
              "fog": {"fog_start": 20.0, "fog_end": 80.0, "fog_color": "#DCEFEA",
                      "initial_fog": 0.25, "mid_duration": 3.0, "max_duration": 10.0},
              "skybox": {"skybox_id": "skybox_summer", "sun_elevation_deg": 62.0, "sun_azimuth_deg": 180.0},
              "ibl": {"ibl_id": "ibl_summer", "intensity": 1.00},
              "water_material": {"water_material_id": "water_lotus", "roughness": 0.08, "reflectance": 0.75}
            },
            {
              "season": "autumn", "season_name": "秋",
              "symbol_id": "chrysanthemum", "symbol_name": "秋菊",
              "symbol_description": "篱边菊黄",
              "generation_rule": "菊花按篱落布点",
              "temperature": {"min_c": 8.0, "max_c": 20.0},
              "precipitation": {"level": "light_rain", "mm": 4.0},
              "snow_cover": {"enabled": false, "depth_cm": 0.0},
              "surface_material_id": "autumn_gravel",
              "fog": {"fog_start": 15.0, "fog_end": 70.0, "fog_color": "#E8D9C2",
                      "initial_fog": 0.30, "mid_duration": 5.0, "max_duration": 14.0},
              "skybox": {"skybox_id": "skybox_autumn", "sun_elevation_deg": 38.0, "sun_azimuth_deg": 205.0},
              "ibl": {"ibl_id": "ibl_autumn", "intensity": 0.80},
              "water_material": {"water_material_id": "water_marsh", "roughness": 0.20, "reflectance": 0.50}
            },
            {
              "season": "winter", "season_name": "冬",
              "symbol_id": "snow", "symbol_name": "冬雪",
              "symbol_description": "大雪压檐",
              "generation_rule": "积雪分层堆积",
              "temperature": {"min_c": -6.0, "max_c": 5.0},
              "precipitation": {"level": "snow", "mm": 26.0},
              "snow_cover": {"enabled": true, "depth_cm": 12.0},
              "surface_material_id": "winter_snow",
              "fog": {"fog_start": 10.0, "fog_end": 55.0, "fog_color": "#E4ECF2",
                      "initial_fog": 0.45, "mid_duration": 6.0, "max_duration": 16.0},
              "skybox": {"skybox_id": "skybox_winter", "sun_elevation_deg": 22.0, "sun_azimuth_deg": 160.0},
              "ibl": {"ibl_id": "ibl_winter", "intensity": 0.65},
              "water_material": {"water_material_id": "water_ice", "roughness": 0.30, "reflectance": 0.40}
            }
          ],
          "platform_render": {
            "android_gl3": {"shadows": true, "volumetric_fog": true, "bloom": "high",
                            "point_lights": true, "reflection": true},
            "android_gl2": {"shadows": false, "volumetric_fog": false, "bloom": "medium",
                            "point_lights": false, "reflection": false}
          }
        }
    """

    private fun parse(json: String?) = GardenClimateParser.parse(json)

    /** 按季节键取季；取不到直接红。 */
    private fun seasonOf(preset: GardenClimatePreset, season: String): SeasonPreset =
        preset.seasons.first { it.season == season }

    /** 合法 JSON：场景 id/名称、四季、两平台档全部解析成功，无回落。改坏取值映射会让它红。 */
    @Test
    fun fullParse_allFieldsPresent_noFallback() {
        val preset = parse(fullJson)
        assertEquals("daguanyuan", preset.sceneId)
        assertEquals("大观园", preset.sceneName)
        assertEquals(4, preset.seasons.size)
        assertTrue(preset.platformRender.containsKey("android_gl3"))
        assertTrue(preset.platformRender.containsKey("android_gl2"))
        assertFalse(preset.fellBack)
        assertTrue(preset.fallbackFields.isEmpty())
    }

    /** 四季物象齐全：春桃 / 夏荷 / 秋菊 / 冬雪。改坏季节键或物象映射会让它红。 */
    @Test
    fun fourSeasons_symbolsComplete() {
        val preset = parse(fullJson)
        assertEquals("peach_blossom", seasonOf(preset, "spring").symbolId)
        assertEquals("春桃", seasonOf(preset, "spring").symbolName)
        assertEquals("lotus", seasonOf(preset, "summer").symbolId)
        assertEquals("夏荷", seasonOf(preset, "summer").symbolName)
        assertEquals("chrysanthemum", seasonOf(preset, "autumn").symbolId)
        assertEquals("秋菊", seasonOf(preset, "autumn").symbolName)
        assertEquals("snow", seasonOf(preset, "winter").symbolId)
        assertEquals("冬雪", seasonOf(preset, "winter").symbolName)
    }

    /** 温度 min/max 解析。改坏温度字段名或类型判断会让它红。 */
    @Test
    fun temperatureParsed() {
        val spring = seasonOf(parse(fullJson), "spring")
        assertEquals(6.0, spring.tempMinC, 1e-9)
        assertEquals(22.0, spring.tempMaxC, 1e-9)
    }

    /** 雾曲线六字段解析（fog_start / fog_end / fog_color / 初始雾 / 中间时长 / 最大时长）。 */
    @Test
    fun fogCurveParsed() {
        val winter = seasonOf(parse(fullJson), "winter")
        assertEquals(10.0, winter.fog.fogStart, 1e-9)
        assertEquals(55.0, winter.fog.fogEnd, 1e-9)
        assertEquals("#E4ECF2", winter.fog.fogColor)
        assertEquals(0.45, winter.fog.initialFog, 1e-9)
        assertEquals(6.0, winter.fog.midDuration, 1e-9)
        assertEquals(16.0, winter.fog.maxDuration, 1e-9)
    }

    /** 平台映射两档齐全：GL3 全开高 Bloom，GL2 关阴影/体积雾/点光源/反射、中 Bloom。 */
    @Test
    fun platformMap_keysAndTiersParsed() {
        val preset = parse(fullJson)
        val gl3 = preset.platformRender.getValue("android_gl3")
        val gl2 = preset.platformRender.getValue("android_gl2")
        assertTrue(gl3.shadows); assertTrue(gl3.volumetricFog); assertTrue(gl3.pointLights); assertTrue(gl3.reflection)
        assertEquals("high", gl3.bloom)
        assertFalse(gl2.shadows); assertFalse(gl2.volumetricFog); assertFalse(gl2.pointLights); assertFalse(gl2.reflection)
        assertEquals("medium", gl2.bloom)
    }

    /** 天空盒 / IBL / 水面材质解析。 */
    @Test
    fun skyboxIblWaterParsed() {
        val summer = seasonOf(parse(fullJson), "summer")
        assertEquals(62.0, summer.skybox.sunElevationDeg, 1e-9)
        assertEquals(180.0, summer.skybox.sunAzimuthDeg, 1e-9)
        assertEquals(1.00, summer.ibl.intensity, 1e-9)
        assertEquals(0.08, summer.water.roughness, 1e-9)
        assertEquals(0.75, summer.water.reflectance, 1e-9)
    }

    /** 缺顶层场景名称：回落默认名并留痕，其余字段照常解析。 */
    @Test
    fun missingSceneName_fallsBackAndRecords() {
        val json = """{"scene_id": "daguanyuan", "seasons": []}"""
        val preset = parse(json)
        assertEquals(GardenClimateDefaults.FALLBACK_SCENE_NAME, preset.sceneName)
        assertTrue(preset.fellBack)
        assertTrue(preset.fallbackFields.contains("scene_name"))
    }

    /** 季节内缺字段：各子项回落内置默认，回落路径进清单。 */
    @Test
    fun missingSeasonFields_fallBackToDefaults() {
        val json = """{"seasons": [{"season": "spring"}]}"""
        val preset = parse(json)
        val spring = seasonOf(preset, "spring")
        assertEquals(6.0, spring.tempMinC, 1e-9)
        assertEquals(0.0, spring.snowDepthCm, 1e-9)
        assertTrue(preset.fellBack)
        assertTrue(preset.fallbackFields.contains("seasons[0].temperature.min_c"))
        assertTrue(preset.fallbackFields.contains("seasons[0].fog.fog_start"))
    }

    /** 坏 JSON：整体回落内置四季，不抛异常。改坏兜底闸会让它红。 */
    @Test
    fun malformedJson_wholeDefault_noThrow() {
        val preset = parse("{not-a-json")
        assertTrue(preset.fellBack)
        assertEquals(4, preset.seasons.size)
        assertEquals(GardenClimateDefaults.FALLBACK_SCENE_ID, preset.sceneId)
    }

    /** 未知降水档：回落该季默认档并留痕。 */
    @Test
    fun unknownPrecipitationLevel_fallsBack() {
        val json = """{"seasons": [{"season": "spring", "precipitation": {"level": "typhoon", "mm": 18.0}}]}"""
        val preset = parse(json)
        assertEquals("light_rain", seasonOf(preset, "spring").precipitationLevel)
        assertTrue(preset.fallbackFields.contains("seasons[0].precipitation.level"))
    }

    /** 未知 Bloom 档：回落 medium 并留痕。 */
    @Test
    fun unknownBloomTier_fallsBack() {
        val json = """{"platform_render": {"android_gl3": {"bloom": "ultra"}}}"""
        val preset = parse(json)
        // 未知 Bloom 档：回落该平台默认档（android_gl3 默认 high）并留痕。
        assertEquals("high", preset.platformRender.getValue("android_gl3").bloom)
        assertTrue(preset.fallbackFields.contains("platform_render.android_gl3.bloom"))
    }

    /** 越界温度：夹紧到区间端点并留痕，不抛。 */
    @Test
    fun outOfRangeTemp_clampedToBoundary() {
        val json = """{"seasons": [{"season": "winter", "temperature": {"min_c": -999.0, "max_c": 999.0}}]}"""
        val winter = seasonOf(parse(json), "winter")
        assertEquals(GardenClimateDefaults.TEMP_MIN, winter.tempMinC, 1e-9)
        assertEquals(GardenClimateDefaults.TEMP_MAX, winter.tempMaxC, 1e-9)
        assertTrue(parse(json).fallbackFields.contains("seasons[0].temperature.max_c"))
    }

    /** 负积雪深度：夹紧到 0 并留痕。 */
    @Test
    fun negativeSnowDepth_clampedZero() {
        val json = """{"seasons": [{"season": "winter", "snow_cover": {"enabled": true, "depth_cm": -5.0}}]}"""
        val winter = seasonOf(parse(json), "winter")
        assertEquals(0.0, winter.snowDepthCm, 1e-9)
        assertTrue(parse(json).fallbackFields.contains("seasons[0].snow_cover.depth_cm"))
    }

    /** 空季节列表：整体回落内置默认四季。 */
    @Test
    fun emptySeasons_fallBackToDefaultFour() {
        val preset = parse("""{"seasons": []}""")
        assertEquals(4, preset.seasons.size)
        assertTrue(preset.fellBack)
        assertTrue(preset.fallbackFields.contains("seasons"))
    }

    /** 内置默认值本身合法：四季齐全、两平台档齐全、雾 end > start、比例字段在 0..1。 */
    @Test
    fun defaultPreset_isLegal() {
        val def = GardenClimateDefaults.preset()
        assertEquals(4, def.seasons.size)
        assertTrue(def.platformRender.containsKey("android_gl3"))
        assertTrue(def.platformRender.containsKey("android_gl2"))
        def.seasons.forEach {
            assertTrue(it.fog.fogEnd > it.fog.fogStart)
            assertTrue(it.ibl.intensity in 0.0..2.0)
            assertTrue(it.water.roughness in 0.0..1.0)
            assertTrue(it.water.reflectance in 0.0..1.0)
        }
    }

    /** 同入参两次解析结果逐字段一致（确定性）。 */
    @Test
    fun determinism_sameInputTwiceEqual() {
        val a = parse(fullJson)
        val b = parse(fullJson)
        assertEquals(a.sceneId, b.sceneId)
        assertEquals(a.seasons.size, b.seasons.size)
        assertEquals(a.platformRender.keys, b.platformRender.keys)
        assertEquals(a.fallbackFields, b.fallbackFields)
    }

    /** 未知季节键：回落春默认季并留痕。 */
    @Test
    fun unknownSeasonKey_fallsBackToSpring() {
        val json = """{"seasons": [{"season": "monsoon"}]}"""
        val preset = parse(json)
        assertEquals("spring", preset.seasons.first().season)
        assertTrue(preset.fallbackFields.contains("seasons[0].season"))
    }

    /** 空串 / null 入参：返回合法默认预设，不抛。 */
    @Test
    fun blankOrNullInput_returnsDefault() {
        assertTrue(parse("").fellBack)
        assertTrue(parse(null).fellBack)
        assertEquals(4, parse("").seasons.size)
    }

    /** 非对象根（数组）：整体回落默认。 */
    @Test
    fun nonObjectRoot_fallsBack() {
        val preset = parse("[1, 2, 3]")
        assertTrue(preset.fellBack)
        assertEquals(4, preset.seasons.size)
    }

    /** 缺平台档：缺失档填默认并留痕，已有档保留。 */
    @Test
    fun missingPlatformKey_fillsDefault() {
        val json = """{"platform_render": {"android_gl3": {"shadows": true, "bloom": "high"}}}"""
        val preset = parse(json)
        assertTrue(preset.platformRender.getValue("android_gl3").shadows)
        assertEquals("medium", preset.platformRender.getValue("android_gl2").bloom)
        assertTrue(preset.fallbackFields.contains("platform_render.android_gl2"))
    }
}
