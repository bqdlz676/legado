package io.legado.app.core.world

import io.legado.app.core.data.source.AssetSource
import io.legado.app.core.data.source.FileAssetSource
import io.legado.app.core.data.source.MapAssetSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.charset.StandardCharsets

/**
 * GAP-P0-20261218-05 小单 2：biome 地域气候预设内核单测（纯 JVM，仅 org.junit 与 java.io）。
 *
 * 覆盖口径：
 * 1. 正常解析：全字段 JSON 逐字段落进只读快照；
 * 2. 缺件回落：文件缺失整体回落内置兜底，不抛穿透；
 * 3. 畸形回落：坏 JSON / 根节点非对象整体回落兜底，不崩；
 * 4. 缺字段回落：单字段缺失逐字段回落默认，不连坐整份预设；
 * 5. 不变量夹取：降水 / 积雪 / 天气强度越界归 0..1，太阳角度归 0..180，温度类型错回落默认；
 * 6. 真实资产回源：仓内三份地域气候预设与既有大观园预设经真实读取口均可解析。
 *
 * 边界：本件不接渲染管线，不引 android / androidx / ui 包。
 */
class BiomePresetKernelTest {

    /** 按路径装配内存资产源；null 表示缺件，回落内置默认。 */
    private fun sourceWith(assets: Map<String, String?>): AssetSource =
        MapAssetSource { path -> assets[path]?.toByteArray(StandardCharsets.UTF_8) }

    // ── 正常解析 ──────────────────────────────────────────

    @Test
    fun `Biome预设 全字段落进快照`() {
        val source = sourceWith(
            mapOf(
                "${BiomePreset.PRESET_DIR}/temperate.json" to """
                    {"id": "temperate", "temperature": 12.0, "rainfall": 0.45, "snow_cover": 0.05,
                     "surface_material": "grass_temperate", "generation_rule": "rule_temperate",
                     "weather": {"skybox": "skybox_temperate", "sun_angle_deg": 55.0, "fog_key": null,
                                 "ibl": "ibl_temperate", "water_material": "water_stream", "intensity": 0.5}}
                """.trimIndent(),
            ),
        )
        val biome = BiomePreset.load(source, "temperate")

        assertEquals("temperate", biome.id)
        assertEquals(12.0, biome.temperature, 1e-9)
        assertEquals(0.45, biome.rainfall, 1e-9)
        assertEquals(0.05, biome.snowCover, 1e-9)
        assertEquals("grass_temperate", biome.surfaceMaterial)
        assertEquals("rule_temperate", biome.generationRule)
        assertEquals("skybox_temperate", biome.weather.skyboxKey)
        assertEquals(55.0, biome.weather.sunAngleDeg, 1e-9)
        assertEquals("ibl_temperate", biome.weather.iblKey)
        assertEquals("water_stream", biome.weather.waterMaterialKey)
        assertEquals(0.5, biome.weather.intensity, 1e-9)
    }

    // ── 缺件回落 ─────────────────────────────────────────

    @Test
    fun `Biome缺件 整体回落内置兜底不抛`() {
        val biome = BiomePreset.load(MapAssetSource { null }, "missing")
        assertEquals(BiomePreset.FALLBACK, biome)
    }

    // ── 畸形回落 ──────────────────────────────────────────

    @Test
    fun `Biome坏JSON 与非对象根节点 回落兜底不崩`() {
        val broken = BiomePreset.load(
            sourceWith(mapOf("${BiomePreset.PRESET_DIR}/broken.json" to "{ broken ,, json")),
            "broken",
        )
        assertEquals(BiomePreset.FALLBACK, broken)

        val arrayRoot = BiomePreset.load(
            sourceWith(mapOf("${BiomePreset.PRESET_DIR}/array.json" to "[1, 2, 3]")),
            "array",
        )
        assertEquals(BiomePreset.FALLBACK, arrayRoot)
    }

    // ── 缺字段回落 ────────────────────────────────────────

    @Test
    fun `Biome缺字段 逐字段回落默认不连坐`() {
        val source = sourceWith(
            mapOf("${BiomePreset.PRESET_DIR}/partial.json" to """{"temperature": 10.0}"""),
        )
        val biome = BiomePreset.load(source, "partial")

        assertEquals("partial", biome.id)
        assertEquals(10.0, biome.temperature, 1e-9)
        assertEquals(BiomePreset.DEFAULT_RAINFALL, biome.rainfall, 1e-9)
        assertEquals(BiomePreset.DEFAULT_SNOW_COVER, biome.snowCover, 1e-9)
        assertEquals(BiomePreset.DEFAULT_SURFACE_MATERIAL, biome.surfaceMaterial)
        assertEquals(BiomePreset.DEFAULT_GENERATION_RULE, biome.generationRule)
        assertEquals(WeatherLayer.FALLBACK, biome.weather)
    }

    // ── 不变量夹取 ───────────────────────────────────────

    @Test
    fun `不变量夹取 越界归合法区间 温度类型错回落默认`() {
        val source = sourceWith(
            mapOf(
                "${BiomePreset.PRESET_DIR}/clamp.json" to """
                    {"id": "clamp", "temperature": "warm", "rainfall": 1.7, "snow_cover": -0.3,
                     "surface_material": "  ", "generation_rule": "",
                     "weather": {"skybox": "sky_x", "sun_angle_deg": 240.0, "intensity": 1.9}}
                """.trimIndent(),
            ),
        )
        val biome = BiomePreset.load(source, "clamp")

        assertEquals(BiomePreset.DEFAULT_TEMPERATURE, biome.temperature, 1e-9)
        assertEquals(1.0, biome.rainfall, 1e-9)
        assertEquals(0.0, biome.snowCover, 1e-9)
        assertEquals(BiomePreset.DEFAULT_SURFACE_MATERIAL, biome.surfaceMaterial)
        assertEquals(BiomePreset.DEFAULT_GENERATION_RULE, biome.generationRule)
        assertEquals(WeatherLayer.MAX_SUN_ANGLE, biome.weather.sunAngleDeg, 1e-9)
        assertEquals(1.0, biome.weather.intensity, 1e-9)
    }

    // ── 仓内真实资产回源 ──────────────────────────────────

    @Test
    fun `仓内真实资产 三地域气候预设与既有园林预设可解析`() {
        val source = FileAssetSource(locateAssetsDir())
        val expected = mapOf(
            "temperate" to "grass_temperate",
            "subtropical" to "grass_subtropical",
            "snow" to "snow_tundra",
            "grand_view_garden" to "grass_mixed",
        )
        expected.forEach { (id, material) ->
            val biome = BiomePreset.load(source, id)
            assertEquals(id, biome.id)
            assertTrue("温度必须为有限值", biome.temperature.isFinite())
            assertTrue("降水必须在 0..1", biome.rainfall in 0.0..1.0)
            assertTrue("积雪必须在 0..1", biome.snowCover in 0.0..1.0)
            assertEquals(material, biome.surfaceMaterial)
            assertFalse("地表材质键不应为空", biome.surfaceMaterial.isEmpty())
            assertFalse("生成规则键不应为空", biome.generationRule.isEmpty())
            assertFalse("天空盒键不应为空", biome.weather.skyboxKey.isEmpty())
            assertFalse("IBL 键不应为空", biome.weather.iblKey.isEmpty())
            assertFalse("水面材质键不应为空", biome.weather.waterMaterialKey.isEmpty())
            assertTrue("天气强度必须在 0..1", biome.weather.intensity in 0.0..1.0)
        }
    }

    /**
     * 定位仓内 assets 根：先以测试类编译产物代码源为锚点向上找 `app/src/main/assets`；
     * 代码源不可用时退回 JVM 默认工作目录向上查找。全程只认稳定相对路径，
     * 不读系统环境变量；锚点失效直接报错，不静默跳过。
     */
    private fun locateAssetsDir(): File {
        val anchors = mutableListOf<File>()
        BiomePresetKernelTest::class.java.protectionDomain.codeSource?.location
            ?.takeIf { it.protocol == "file" }
            ?.let { runCatching { File(it.toURI()) }.getOrNull() }
            ?.let { anchors.add(it) }
        anchors.add(File(""))

        anchors.forEach { start ->
            var dir: File? = start
            repeat(8) {
                val candidate = File(dir, "app/src/main/assets")
                if (candidate.isDirectory) return candidate
                dir = dir?.parentFile ?: return@forEach
            }
        }
        error("未定位仓内 app/src/main/assets，回源核对锚点失效")
    }
}
