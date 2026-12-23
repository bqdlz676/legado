package io.legado.app.ui.map.season

import io.legado.app.ui.map.fallback.MapProbeSnapshot
import io.legado.app.ui.map.fallback.MapRenderProbe
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * climate.json 加载器纯 JVM 测试：seasons[] 按键选取 / 缺键回落 / 坏 JSON 与缺件整体回落内置默认。
 *
 * 〔口径〕解析侧只认字段齐全且雾段合法的成员；任一字段缺失或雾段非法，该季返 null，
 * 由 [WorldSeasonService] 回落内置四季，不挂半套预设。
 */
class AssetClimatePresetSourceTest {

    private val sampleJson = """
        {
          "seasons": [
            {
              "season": "spring",
              "temperatureC": 16.5,
              "precipitationMm": 42.0,
              "snow": false,
              "surfaceMaterial": "grass",
              "fog": { "start": 0.5, "end": 0.92, "color": "haze_mist" },
              "platform": { "shadow": true, "volumetricFog": true, "bloom": true, "pointLights": true, "reflections": false },
              "hou": "桃花"
            },
            {
              "season": "winter",
              "temperatureC": -2.4,
              "precipitationMm": 8.0,
              "snow": true,
              "surfaceMaterial": "snow",
              "fog": { "start": 0.6, "end": 0.88, "color": "snow_mist" },
              "platform": { "shadow": true, "volumetricFog": false, "bloom": false, "pointLights": false, "reflections": false },
              "hou": "寒梅"
            }
          ]
        }
    """.trimIndent()

    private fun source(text: String?): AssetClimatePresetSource = AssetClimatePresetSource { text }

    @Test
    fun `按季节键命中成员并映射全要素`() {
        val preset = source(sampleJson).load(WorldSeasons.SPRING)
        requireNotNull(preset)
        assertEquals(WorldSeasons.SPRING, preset.season)
        assertEquals(16.5, preset.temperatureC, 0.001)
        assertEquals(42.0, preset.precipitationMm, 0.001)
        assertFalse(preset.snow)
        assertEquals("grass", preset.surfaceMaterial)
        assertEquals("桃花", preset.hou)
        assertEquals(0.5f, preset.fog.start, 0.001f)
        assertEquals(0.92f, preset.fog.end, 0.001f)
        assertTrue(preset.platform.shadow)
        assertFalse(preset.platform.reflections)
    }

    @Test
    fun `冬季成员雪旗与雾段映射一致`() {
        val preset = source(sampleJson).load(WorldSeasons.WINTER)
        requireNotNull(preset)
        assertTrue(preset.snow)
        assertEquals("snow", preset.surfaceMaterial)
        assertFalse(preset.platform.volumetricFog)
    }

    @Test
    fun `未知季节键返 null 回落内置默认`() {
        assertNull(source(sampleJson).load(WorldSeasons.SUMMER))
    }

    @Test
    fun `空白文本返 null`() {
        assertNull(source(null).load(WorldSeasons.SPRING))
        assertNull(source("").load(WorldSeasons.SPRING))
    }

    @Test
    fun `坏 JSON 返 null 不抛`() {
        assertNull(source("{not-json").load(WorldSeasons.SPRING))
    }

    @Test
    fun `缺必填字段返 null 不挂半套预设`() {
        val broken = """
            { "seasons": [ { "season": "spring", "temperatureC": 16.5 } ] }
        """.trimIndent()
        assertNull(source(broken).load(WorldSeasons.SPRING))
    }

    @Test
    fun `雾段非法返 null`() {
        val badFog = """
            { "seasons": [ {
              "season": "spring", "temperatureC": 16.5, "precipitationMm": 42.0, "snow": false,
              "surfaceMaterial": "grass",
              "fog": { "start": 0.92, "end": 0.5, "color": "haze_mist" },
              "platform": { "shadow": true, "volumetricFog": true, "bloom": true, "pointLights": true, "reflections": false }
            } ] }
        """.trimIndent()
        assertNull(source(badFog).load(WorldSeasons.SPRING))
    }

    @Test
    fun `旧口面 load 不挑成员返 null`() {
        assertNull(source(sampleJson).load())
    }

    @Test
    fun `服务注入来源后按季节取用预设`() {
        val service = WorldSeasonService(source = source(sampleJson), initialMonth = 3)
        assertEquals(WorldSeasons.SPRING, service.current.season)
        service.selectMonth(12)
        assertEquals(WorldSeasons.WINTER, service.current.season)
        service.selectSeason(WorldSeasons.SUMMER)
        // 来源无夏季成员：回落内置夏季，不沿用冬季预设。
        assertEquals(WorldSeasons.SUMMER, service.current.season)
    }

    @Test
    fun `装配即取资产预设并标记配置就位，空来源回落内置且标记缺件`() {
        val service = WorldSeasonService(source = source(sampleJson), initialMonth = 3)
        assertTrue(service.sourcePresetAvailable)
        assertEquals(WorldSeasons.SPRING, service.current.season)
        val empty = WorldSeasonService(source = null, initialMonth = 3)
        assertFalse(empty.sourcePresetAvailable)
    }

    @Test
    fun `探针快照按预设与配置标志收口，缺件判配置不可用`() {
        // 生产 GL 判定读系统 PackageManager（Android 侧）；这里只验探针口契约：配置可用位 = 预设非空且来源标志就位。
        val probe = MapRenderProbe { preset, config ->
            MapProbeSnapshot(glAvailable = true, configAvailable = preset != null && config)
        }
        val preset = requireNotNull(source(sampleJson).load(WorldSeasons.SPRING))
        assertTrue(probe.probe(preset, true).configAvailable)
        assertFalse(probe.probe(preset, false).configAvailable)
        assertFalse(probe.probe(null, true).configAvailable)
    }
}
