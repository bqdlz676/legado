package io.legado.app.core.world

import io.legado.app.core.data.source.AssetSource
import io.legado.app.core.data.source.FileAssetSource
import io.legado.app.core.data.source.MapAssetSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.charset.StandardCharsets

/**
 * MAP-SEASON-01 内核单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖收窄范围（不接通行 / 知识卡 / 回放 / 冰面同源，归 P0STATE）：
 * 1. 二十四节气 ↔ 季节 ↔ 大观园物象（春桃夏荷秋菊冬雪）全要素联动；
 * 2. biome JSON 预设解析 + 缺件 / 坏 JSON 回落内置默认；
 * 3. 分层天气字段 + 雾过渡曲线（初始雾 / 中间持续时间 / 最大时间）边界与单调性；
 * 4. platform_configuration.json 平台档位映射 + 未知档位回落默认；
 * 5. 颜色 / 时长非法值诊断回落，不崩、不留空白态。
 */
class WorldSeasonKernelTest {

    /** 按路径装配内存资产源；null 表示缺件，回落内置默认。 */
    private fun sourceWith(assets: Map<String, String?>): AssetSource =
        MapAssetSource { path -> assets[path]?.toByteArray(StandardCharsets.UTF_8) }

    private fun seasonJson(extra: String): String {
        val extraPart = if (extra.isEmpty()) "" else ", $extra"
        return """
            {"season": "spring", "fog_start": 260.0, "fog_end": 900.0,
             "fog_color": "#DCE8D8"$extraPart,
             "flora_tokens": [{"token": "peach_blossom", "label": "春桃"}],
             "surface_material": "grass_spring"}
        """.trimIndent()
    }

    // ── 节气 ↔ 季节 ↔ 物象联动 ──────────────────────────────

    @Test
    fun `二十四节气 每季六节 归属季节正确`() {
        assertEquals(6, SolarTerm.termsFor(Season.SPRING).size)
        assertEquals(6, SolarTerm.termsFor(Season.SUMMER).size)
        assertEquals(6, SolarTerm.termsFor(Season.AUTUMN).size)
        assertEquals(6, SolarTerm.termsFor(Season.WINTER).size)

        val springLabels = SolarTerm.termsFor(Season.SPRING).map { it.label }
        assertTrue(springLabels.contains("立春"))
        assertTrue(springLabels.contains("春分"))
        assertTrue(springLabels.contains("谷雨"))

        val winterLabels = SolarTerm.termsFor(Season.WINTER).map { it.label }
        assertTrue(winterLabels.contains("冬至"))
        assertTrue(winterLabels.contains("小寒"))
        assertTrue(winterLabels.contains("大寒"))
    }

    @Test
    fun `节气wire解析 大小写空白不敏感 未知回落null`() {
        assertEquals(SolarTerm.LICHUN, SolarTerm.fromWire("lichun"))
        assertEquals(SolarTerm.DONGZHI, SolarTerm.fromWire("  DongZhi "))
        assertNull(SolarTerm.fromWire("not-a-term"))
        assertNull(SolarTerm.fromWire(null))
    }

    @Test
    fun `季节节气物象联动 春桃夏荷秋菊冬雪`() {
        val source = sourceWith(
            mapOf(
                "${SeasonPreset.PRESET_DIR}/spring.json" to seasonJson(""),
                "${SeasonPreset.PRESET_DIR}/summer.json" to """
                    {"season": "summer", "flora_tokens": [{"token": "lotus", "label": "夏荷"}],
                     "surface_material": "grass_summer"}
                """.trimIndent(),
                "${SeasonPreset.PRESET_DIR}/autumn.json" to """
                    {"season": "autumn", "flora_tokens": [{"token": "chrysanthemum", "label": "秋菊"}],
                     "surface_material": "soil_autumn"}
                """.trimIndent(),
                "${SeasonPreset.PRESET_DIR}/winter.json" to """
                    {"season": "winter", "flora_tokens": [{"token": "snowflake", "label": "冬雪"}],
                     "surface_material": "snow_winter"}
                """.trimIndent(),
            ),
        )
        val service = WorldStateService(source)

        val expected = mapOf(
            Season.SPRING to "春桃",
            Season.SUMMER to "夏荷",
            Season.AUTUMN to "秋菊",
            Season.WINTER to "冬雪",
        )
        expected.forEach { (season, label) ->
            // 该季全部节气都归属同一季节，物象组与季节一一对应。
            service.termsFor(season).forEach { term -> assertEquals(season, term.season) }
            assertEquals(label, service.presetFor(season).floraTokens.firstOrNull()?.label)
        }
    }

    // ── biome 地域气候预设 ──────────────────────────────────

    @Test
    fun `Biome预设 逐字段落进快照`() {
        val source = sourceWith(
            mapOf(
                "${BiomePreset.PRESET_DIR}/garden.json" to """
                    {"id": "garden", "temperature": 16.5, "rainfall": 0.4, "snow_cover": 0.2,
                     "surface_material": "grass_mixed", "generation_rule": "rule_garden",
                     "weather": {"skybox": "sky_mild", "sun_angle_deg": 52.0, "fog_key": "fog_low",
                                 "ibl": "ibl_mild", "water_material": "water_pond", "intensity": 0.55}}
                """.trimIndent(),
            ),
        )
        val biome = WorldStateService(source).biomeFor("garden")

        assertEquals("garden", biome.id)
        assertEquals(16.5, biome.temperature, 1e-9)
        assertEquals(0.4, biome.rainfall, 1e-9)
        assertEquals(0.2, biome.snowCover, 1e-9)
        assertEquals("grass_mixed", biome.surfaceMaterial)
        assertEquals("rule_garden", biome.generationRule)
        assertEquals("sky_mild", biome.weather.skyboxKey)
        assertEquals(52.0, biome.weather.sunAngleDeg, 1e-9)
        assertEquals("fog_low", biome.weather.fogKey)
        assertEquals("ibl_mild", biome.weather.iblKey)
        assertEquals("water_pond", biome.weather.waterMaterialKey)
        assertEquals(0.55, biome.weather.intensity, 1e-9)
    }

    @Test
    fun `Biome缺件 回落内置兜底不抛`() {
        val biome = WorldStateService(MapAssetSource { null }).biomeFor("missing")
        assertEquals(BiomePreset.FALLBACK, biome)
    }

    @Test
    fun `Biome坏JSON 回落兜底不崩`() {
        val source = sourceWith(
            mapOf("${BiomePreset.PRESET_DIR}/broken.json" to "{ broken ,, json"),
        )
        val biome = WorldStateService(source).biomeFor("broken")
        assertEquals(BiomePreset.FALLBACK, biome)
    }

    @Test
    fun `Biome缺字段 逐字段回落默认不连坐`() {
        val source = sourceWith(
            mapOf("${BiomePreset.PRESET_DIR}/partial.json" to """{"temperature": 10.0}"""),
        )
        val biome = WorldStateService(source).biomeFor("partial")

        assertEquals(10.0, biome.temperature, 1e-9)
        assertEquals(BiomePreset.DEFAULT_RAINFALL, biome.rainfall, 1e-9)
        assertEquals(BiomePreset.DEFAULT_SNOW_COVER, biome.snowCover, 1e-9)
        assertEquals(BiomePreset.DEFAULT_SURFACE_MATERIAL, biome.surfaceMaterial)
        assertEquals(BiomePreset.DEFAULT_GENERATION_RULE, biome.generationRule)
        assertEquals(WeatherLayer.FALLBACK, biome.weather)
    }

    // ── 平台渲染配置映射 ────────────────────────────────────

    @Test
    fun `平台映射 已知档位解析 未知档位回落默认`() {
        val source = sourceWith(mapOf(PlatformConfiguration.PRESET_PATH to """
            {"default_tier": "balanced",
             "tiers": {
               "low": {"render_backend": "gles", "material_bundle": "bundle_low",
                        "shadow": false, "volumetric_fog": false, "bloom": false,
                        "point_lights": false, "reflections": false},
               "balanced": {"render_backend": "gles", "material_bundle": "bundle_balanced",
                        "shadow": true, "volumetric_fog": true, "bloom": false,
                        "point_lights": true, "reflections": false},
               "high": {"render_backend": "vulkan", "material_bundle": "bundle_high",
                        "shadow": true, "volumetric_fog": true, "bloom": true,
                        "point_lights": true, "reflections": true}
             }}
        """.trimIndent()))
        val service = WorldStateService(source)

        val high = service.platformFor("high")
        assertEquals("vulkan", high.renderBackend)
        assertEquals("bundle_high", high.materialBundleKey)
        assertTrue(high.reflections)
        assertTrue(high.bloom)

        // 未知档位与 null 都回落到默认档位 balanced。
        val unknown = service.platformFor("nope")
        assertEquals("balanced", unknown.tier)
        assertEquals("bundle_balanced", unknown.materialBundleKey)
        assertEquals(unknown, service.platformFor(null))
    }

    @Test
    fun `平台配置缺件 回落内置兜底`() {
        val config = PlatformConfiguration.load(MapAssetSource { null })
        assertEquals(PlatformConfiguration.FALLBACK_CONFIG, config)
        assertEquals(PlatformTierConfig.FALLBACK, config.resolve("any-tier"))
    }

    @Test
    fun `平台坏JSON 回落兜底不崩`() {
        val source = sourceWith(mapOf(PlatformConfiguration.PRESET_PATH to "@@@ not json"))
        assertEquals(PlatformConfiguration.FALLBACK_CONFIG, PlatformConfiguration.load(source))
    }

    // ── 雾过渡曲线 ─────────────────────────────────────────

    @Test
    fun `fogCurve 边界点 平台段保持 满雾饱和`() {
        val transition = FogTransition(initialFog = 0.2, midDurationMs = 300L, maxTimeMs = 1000L)

        assertEquals(0.2, FogTransition.fogCurve(0L, transition), 1e-9)
        assertEquals(0.2, FogTransition.fogCurve(-50L, transition), 1e-9)
        assertEquals(0.2, FogTransition.fogCurve(300L, transition), 1e-9)
        assertEquals(1.0, FogTransition.fogCurve(1000L, transition), 1e-9)
        assertEquals(1.0, FogTransition.fogCurve(1500L, transition), 1e-9)
    }

    @Test
    fun `fogCurve 中段 smoothstep 单调递增且钳在01`() {
        val transition = FogTransition(initialFog = 0.2, midDurationMs = 300L, maxTimeMs = 1000L)
        val samples = listOf(400L, 500L, 600L, 700L, 800L, 900L)
            .map { FogTransition.fogCurve(it, transition) }

        samples.forEach { v -> assertTrue("浓度必须在 0..1", v in 0.0..1.0) }
        for (i in 1 until samples.size) {
            assertTrue("中段必须单调递增", samples[i] > samples[i - 1])
        }
        assertTrue("中段起点高于初始雾", samples.first() > 0.2)
        assertTrue("中段终点未到满雾", samples.last() < 1.0)
    }

    @Test
    fun `FogTransition 非法时长 回落默认`() {
        val invalid = FogTransition.parse(
            mapOf("initial_fog" to 0.3, "mid_duration_ms" to 800.0, "max_time_ms" to 400.0),
        )
        assertEquals(FogTransition.FALLBACK, invalid)

        val missing = FogTransition.parse(null)
        assertEquals(FogTransition.FALLBACK, missing)
    }

    // ── 天气层 / 颜色诊断回落 ──────────────────────────────

    @Test
    fun `WeatherLayer缺字段 逐字段回落默认`() {
        assertEquals(WeatherLayer.FALLBACK, WeatherLayer.parse(emptyMap()))

        val partial = WeatherLayer.parse(mapOf("skybox" to "sky_x", "intensity" to 0.4))
        assertEquals("sky_x", partial.skyboxKey)
        assertEquals(0.4, partial.intensity, 1e-9)
        assertEquals(WeatherLayer.DEFAULT_SUN_ANGLE, partial.sunAngleDeg, 1e-9)
        assertEquals(WeatherLayer.DEFAULT_IBL, partial.iblKey)
        assertEquals(WeatherLayer.DEFAULT_WATER, partial.waterMaterialKey)
        assertNull(partial.fogKey)
    }

    @Test
    fun `季节预设 雾过渡与天气层解析落位`() {
        val source = sourceWith(
            mapOf(
                "${SeasonPreset.PRESET_DIR}/spring.json" to seasonJson(
                    """
                    "fog_transition": {"initial_fog": 0.25, "mid_duration_ms": 500, "max_time_ms": 1500},
                    "weather": {"skybox": "sky_spring", "sun_angle_deg": 60.0, "ibl": "ibl_spring",
                                "water_material": "water_spring", "intensity": 0.6}
                    """.trimIndent(),
                ),
            ),
        )
        val preset = WorldStateService(source).presetFor(Season.SPRING)

        assertEquals(0.25, preset.fogTransition.initialFog, 1e-9)
        assertEquals(500L, preset.fogTransition.midDurationMs)
        assertEquals(1500L, preset.fogTransition.maxTimeMs)
        assertEquals("sky_spring", preset.weather.skyboxKey)
        assertEquals(60.0, preset.weather.sunAngleDeg, 1e-9)
    }

    @Test
    fun `雾色非法hex 回落默认雾色`() {
        val source = sourceWith(
            mapOf("${SeasonPreset.PRESET_DIR}/spring.json" to """{"fog_color": "red"}"""),
        )
        val preset = WorldStateService(source).presetFor(Season.SPRING)
        assertEquals(SeasonPreset.DEFAULT_FOG_COLOR, preset.fogColor)
    }

    // ── 仓内真实资产回源 ────────────────────────────────────

    @Test
    fun `仓内真实资产 四季与biome平台配置可解析`() {
        val assetsDir = locateAssetsDir()
        assumeTrue("仓内 assets 目录未定位到，跳过真实资产回源核对", assetsDir != null)
        val service = WorldStateService(FileAssetSource(assetsDir!!))

        val expectedFlora = mapOf(
            Season.SPRING to "春桃",
            Season.SUMMER to "夏荷",
            Season.AUTUMN to "秋菊",
            Season.WINTER to "冬雪",
        )
        expectedFlora.forEach { (season, label) ->
            val preset = service.presetFor(season)
            assertTrue("${season.wire} 雾曲线必须合法", preset.fogEnd > preset.fogStart)
            assertEquals("${season.wire} 物象名", label, preset.floraTokens.firstOrNull()?.label)
            assertTrue("${season.wire} 雾过渡时长必须合法", preset.fogTransition.maxTimeMs > preset.fogTransition.midDurationMs)
            assertFalse("${season.wire} 天气层不应为空键", preset.weather.skyboxKey.isEmpty())
        }

        val biome = service.biomeFor("grand_view_garden")
        assertEquals("grand_view_garden", biome.id)
        assertTrue(biome.temperature.isFinite())

        val high = service.platformFor("high")
        assertEquals("vulkan", high.renderBackend)
        assertEquals("bundle_high", high.materialBundleKey)
        val balanced = service.platformFor("missing-tier")
        assertEquals("balanced", balanced.tier)
    }

    /** 沿 user.dir 向上最多六级找仓内 assets 根；找不到返回 null（测试侧跳过）。 */
    private fun locateAssetsDir(): File? {
        var dir = File(System.getProperty("user.dir"))
        repeat(6) {
            val candidate = File(dir, "app/src/main/assets")
            if (candidate.isDirectory) return candidate
            dir = dir.parentFile ?: return null
        }
        return null
    }
}
