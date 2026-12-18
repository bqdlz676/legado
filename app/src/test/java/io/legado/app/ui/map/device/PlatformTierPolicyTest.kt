package io.legado.app.ui.map.device

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 设备档位表运行期策略单测（纯 JVM，不依赖 Android Context）。
 *
 * 覆盖口径：三档解析、缺件回落 balanced、缺字段逐字段回落、畸形不崩、
 * 材质包 ogles3 / ogles2 分套、非法档位回落默认档；兜底画像不静默削核心画质。
 */
class PlatformTierPolicyTest {

    /** 与 assets 内置档位表逐字对齐的全量原文，供三档解析用例钉住键值。 */
    private val fullTable: String = """
        {
          "schema_version": 1,
          "default_tier": "balanced",
          "tiers": {
            "low": {
              "render_backend": "gles",
              "material_bundle": "bundle_low",
              "material_bundles": {
                "ogles3": "bundle_low_ogles3",
                "ogles2": "bundle_low_ogles2"
              },
              "preload": "lazy",
              "shadow": false,
              "volumetric_fog": false,
              "bloom": false,
              "point_lights": false,
              "reflections": false
            },
            "balanced": {
              "render_backend": "gles",
              "material_bundle": "bundle_balanced",
              "material_bundles": {
                "ogles3": "bundle_balanced_ogles3",
                "ogles2": "bundle_balanced_ogles2"
              },
              "preload": "balanced",
              "shadow": true,
              "volumetric_fog": true,
              "bloom": false,
              "point_lights": true,
              "reflections": false
            },
            "high": {
              "render_backend": "vulkan",
              "material_bundle": "bundle_high",
              "material_bundles": {
                "ogles3": "bundle_high_ogles3",
                "ogles2": "bundle_high_ogles2"
              },
              "preload": "aggressive",
              "shadow": true,
              "volumetric_fog": true,
              "bloom": true,
              "point_lights": true,
              "reflections": true
            }
          }
        }
    """

    @Test
    fun `三档解析出后端材质预加载与特效`() {
        val low = PlatformTierPolicy.resolve(fullTable, "low")
        assertEquals("gles", low.renderBackend)
        assertEquals("bundle_low_ogles3", low.materialBundle)
        assertEquals(PreloadPolicy.LAZY, low.preload)
        assertFalse(low.effects.shadow)
        assertFalse(low.effects.volumetricFog)
        assertFalse(low.effects.bloom)
        assertFalse(low.effects.pointLights)
        assertFalse(low.effects.reflections)

        val balanced = PlatformTierPolicy.resolve(fullTable, "balanced")
        assertEquals("gles", balanced.renderBackend)
        assertEquals("bundle_balanced_ogles3", balanced.materialBundle)
        assertEquals(PreloadPolicy.BALANCED, balanced.preload)
        assertTrue(balanced.effects.shadow)
        assertTrue(balanced.effects.volumetricFog)
        assertFalse(balanced.effects.bloom)
        assertTrue(balanced.effects.pointLights)
        assertFalse(balanced.effects.reflections)

        val high = PlatformTierPolicy.resolve(fullTable, "high")
        assertEquals("vulkan", high.renderBackend)
        assertEquals("bundle_high_ogles3", high.materialBundle)
        assertEquals(PreloadPolicy.AGGRESSIVE, high.preload)
        assertTrue(high.effects.shadow)
        assertTrue(high.effects.volumetricFog)
        assertTrue(high.effects.bloom)
        assertTrue(high.effects.pointLights)
        assertTrue(high.effects.reflections)
    }

    @Test
    fun `缺件回落全量 balanced 兜底不崩`() {
        assertSame(PlatformTierPolicy.FALLBACK, PlatformTierPolicy.resolve(null))
        assertSame(PlatformTierPolicy.FALLBACK, PlatformTierPolicy.resolve(""))
        assertSame(PlatformTierPolicy.FALLBACK, PlatformTierPolicy.resolve("   "))
        // 兜底画像保 balanced 重特效，不静默削核心画质。
        assertTrue(PlatformTierPolicy.FALLBACK.effects.shadow)
        assertTrue(PlatformTierPolicy.FALLBACK.effects.volumetricFog)
        assertTrue(PlatformTierPolicy.FALLBACK.effects.pointLights)
        assertEquals(PreloadPolicy.BALANCED, PlatformTierPolicy.FALLBACK.preload)
    }

    @Test
    fun `档位对象缺字段逐字段回落默认`() {
        val partial = """
            {
              "default_tier": "balanced",
              "tiers": {
                "balanced": { "render_backend": "gles" }
              }
            }
        """
        val strategy = PlatformTierPolicy.resolve(partial, "balanced")
        assertEquals("gles", strategy.renderBackend)
        assertEquals(PlatformTierPolicy.FALLBACK_BUNDLE, strategy.materialBundle)
        assertEquals(PreloadPolicy.BALANCED, strategy.preload)
        assertEquals(PlatformTierPolicy.FALLBACK.effects, strategy.effects)
    }

    @Test
    fun `畸形 JSON 整体回落兜底不抛异常`() {
        val broken = """
            { "tiers": { "balanced": { "render_backend":
        """
        assertSame(PlatformTierPolicy.FALLBACK, PlatformTierPolicy.resolve(broken))
        assertSame(PlatformTierPolicy.FALLBACK, PlatformTierPolicy.resolve("not a json at all"))
        assertSame(PlatformTierPolicy.FALLBACK, PlatformTierPolicy.resolve("[1, 2, 3]"))
    }

    @Test
    fun `材质包按图形接口 ogles3 与 ogles2 分套`() {
        val low3 = PlatformTierPolicy.resolve(fullTable, "low", GraphicsApi.OGLES3)
        val low2 = PlatformTierPolicy.resolve(fullTable, "low", GraphicsApi.OGLES2)
        assertEquals("bundle_low_ogles3", low3.materialBundle)
        assertEquals("bundle_low_ogles2", low2.materialBundle)

        // 接口套位缺失时回落旧键 material_bundle。
        val legacyOnly = """
            {
              "default_tier": "balanced",
              "tiers": {
                "balanced": {
                  "render_backend": "gles",
                  "material_bundle": "bundle_legacy"
                }
              }
            }
        """
        val legacy3 = PlatformTierPolicy.resolve(legacyOnly, "balanced", GraphicsApi.OGLES3)
        val legacy2 = PlatformTierPolicy.resolve(legacyOnly, "balanced", GraphicsApi.OGLES2)
        assertEquals("bundle_legacy", legacy3.materialBundle)
        assertEquals("bundle_legacy", legacy2.materialBundle)
    }

    @Test
    fun `非法档位回落默认档未知预加载回落均衡`() {
        val unknown = PlatformTierPolicy.resolve(fullTable, "no_such_tier")
        assertEquals("balanced", unknown.tier)
        assertEquals("bundle_balanced_ogles3", unknown.materialBundle)
        assertEquals(PreloadPolicy.BALANCED, unknown.preload)

        val weirdPreload = """
            {
              "default_tier": "balanced",
              "tiers": {
                "balanced": {
                  "render_backend": "gles",
                  "material_bundle": "bundle_balanced",
                  "preload": "hyperspace"
                }
              }
            }
        """
        val strategy = PlatformTierPolicy.resolve(weirdPreload, "balanced")
        assertEquals(PreloadPolicy.BALANCED, strategy.preload)
    }

    @Test
    fun `根对象缺 tiers 表整体回落兜底画像`() {
        val noTiers = """
            {
              "schema_version": 1,
              "default_tier": "balanced"
            }
        """
        val strategy = PlatformTierPolicy.resolve(noTiers, "balanced")
        // 守卫行 152：根为对象但无 tiers 表，整体回落 FALLBACK 兜底画像，逐字段钉住。
        assertEquals("balanced", strategy.tier)
        assertEquals("gles", strategy.renderBackend)
        assertEquals(PlatformTierPolicy.FALLBACK_BUNDLE, strategy.materialBundle)
        assertEquals(PreloadPolicy.BALANCED, strategy.preload)
        assertTrue(strategy.effects.shadow)
        assertTrue(strategy.effects.volumetricFog)
        assertTrue(strategy.effects.pointLights)
        assertFalse(strategy.effects.bloom)
        assertFalse(strategy.effects.reflections)
    }
}
