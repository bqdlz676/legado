package io.legado.app.ui.map.season

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * [PlatformRenderMapping] 单测：三档五项与 BASE 平台配置 JSON 一致；坏 JSON / 缺字段回落默认。
 */
class PlatformRenderMappingTest {

    /** 回源自 BASE 的 platform_configuration.json，键名逐字对齐。 */
    private val baseJson = """
        {
          "schema_version": 1,
          "default_tier": "balanced",
          "tiers": {
            "low": {
              "render_backend": "gles",
              "material_bundle": "bundle_low",
              "shadow": false,
              "volumetric_fog": false,
              "bloom": false,
              "point_lights": false,
              "reflections": false
            },
            "balanced": {
              "render_backend": "gles",
              "material_bundle": "bundle_balanced",
              "shadow": true,
              "volumetric_fog": true,
              "bloom": false,
              "point_lights": true,
              "reflections": false
            },
            "high": {
              "render_backend": "vulkan",
              "material_bundle": "bundle_high",
              "shadow": true,
              "volumetric_fog": true,
              "bloom": true,
              "point_lights": true,
              "reflections": true
            }
          }
        }
    """.trimIndent()

    @Test
    fun `three tiers five effects match base json`() {
        val mapping = PlatformRenderMapping.parse(baseJson)
        assertEquals("ok", mapping.parseReason)
        assertEquals("balanced", mapping.defaultTier)

        assertEquals(
            listOf(false, false, false, false, false),
            mapping.resolve("low").effects,
        )
        assertEquals(
            listOf(true, true, false, true, false),
            mapping.resolve("balanced").effects,
        )
        assertEquals(
            listOf(true, true, true, true, true),
            mapping.resolve("high").effects,
        )
        assertEquals("gles", mapping.resolve("low").renderBackend)
        assertEquals("vulkan", mapping.resolve("high").renderBackend)
        assertEquals("bundle_high", mapping.resolve("high").materialBundleKey)
    }

    @Test
    fun `unknown tier falls back to default tier`() {
        val mapping = PlatformRenderMapping.parse(baseJson)
        assertEquals(
            mapping.resolve("balanced").effects,
            mapping.resolve("nope").effects,
        )
    }

    @Test
    fun `bad json and blank fall back with reason`() {
        assertEquals("empty", PlatformRenderMapping.parse("").parseReason)
        assertEquals("empty", PlatformRenderMapping.parse(null).parseReason)
        assertEquals("invalid", PlatformRenderMapping.parse("not-a-json").parseReason)
        assertEquals("no-tiers", PlatformRenderMapping.parse("""{"tiers":{}}""").parseReason)
    }

    @Test
    fun `missing effect fields default to closed`() {
        val json = """
            {
              "default_tier": "low",
              "tiers": {
                "low": { "render_backend": "gles" }
              }
            }
        """.trimIndent()
        val binding = PlatformRenderMapping.parse(json).resolve("low")
        assertFalse(binding.shadow)
        assertFalse(binding.volumetricFog)
        assertFalse(binding.bloom)
        assertFalse(binding.pointLights)
        assertFalse(binding.reflections)
        assertEquals("gles", binding.renderBackend)
    }
}
