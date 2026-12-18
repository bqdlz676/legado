package io.legado.app.core.world

import io.legado.app.core.data.source.AssetSource
import java.nio.charset.StandardCharsets
import java.util.LinkedHashMap

/**
 * 单档位平台渲染配置：渲染后端 / 材质包键 / 特效开关。
 *
 * 口径（总纲 §三「平台渲染配置映射：阴影、体积雾、Bloom、点光源、反射按平台绑定」）：
 * 本件只携档位键与开关布尔，不接 GL 管线；装配侧按本机档位取本件绑定后端与材质包。
 *
 * 不可变：字段全 `val`；开关缺省回落关闭（保守画质，不默认开重特效）。
 */
data class PlatformTierConfig(
    /** 档位键：low / balanced / high / default…。 */
    val tier: String,
    /** 渲染后端键（gles / vulkan…）。 */
    val renderBackend: String,
    /** 材质包键。 */
    val materialBundleKey: String,
    /** 阴影开关。 */
    val shadow: Boolean,
    /** 体积雾开关。 */
    val volumetricFog: Boolean,
    /** Bloom 开关。 */
    val bloom: Boolean,
    /** 点光源开关。 */
    val pointLights: Boolean,
    /** 屏幕反射开关。 */
    val reflections: Boolean,
) {
    companion object {
        /** 默认后端键：兼容基线后端。 */
        const val DEFAULT_BACKEND: String = "gles"

        /** 默认材质包键：通用包。 */
        const val DEFAULT_BUNDLE: String = "bundle_default"

        /** 内置兜底档位：整份平台配置缺失 / 畸形时整体回落。 */
        val FALLBACK: PlatformTierConfig = PlatformTierConfig(
            tier = "default",
            renderBackend = DEFAULT_BACKEND,
            materialBundleKey = DEFAULT_BUNDLE,
            shadow = false,
            volumetricFog = false,
            bloom = false,
            pointLights = false,
            reflections = false,
        )

        /** 布尔取值：非布尔回落 [default]；JSON true/false 由 WorldJson 解析为 Boolean。 */
        private fun bool(value: Any?, default: Boolean): Boolean =
            (value as? Boolean) ?: default

        /** 按字段解析单档位对象表；缺字段逐字段回落默认。 */
        internal fun parse(tier: String, root: Map<String, Any?>): PlatformTierConfig {
            val backend = WorldJson.str(root["render_backend"])
                ?.trim().orEmpty().ifEmpty { DEFAULT_BACKEND }
            val bundle = WorldJson.str(root["material_bundle"])
                ?.trim().orEmpty().ifEmpty { DEFAULT_BUNDLE }
            return PlatformTierConfig(
                tier = tier,
                renderBackend = backend,
                materialBundleKey = bundle,
                shadow = bool(root["shadow"], false),
                volumetricFog = bool(root["volumetric_fog"], false),
                bloom = bool(root["bloom"], false),
                pointLights = bool(root["point_lights"], false),
                reflections = bool(root["reflections"], false),
            )
        }
    }
}

/**
 * 平台渲染配置全集：档位键 → 单档位配置；缺档位回落默认档位，再缺回落内置兜底。
 *
 * 边界：文件缺失 / 坏 JSON → [FALLBACK_CONFIG]；某个档位对象畸形只丢掉该档位，
 * 不连坐其余已解析档位。
 */
data class PlatformConfiguration(
    /** 缺档位时回落到的默认档位键。 */
    val defaultTier: String,
    /** 已解析档位表；键与档位 [PlatformTierConfig.tier] 一致。 */
    val tiers: Map<String, PlatformTierConfig>,
) {
    /**
     * 解析档位：给定档位缺失 → 默认档位 → 内置兜底；null / 空白按缺档位处理。
     */
    fun resolve(tier: String?): PlatformTierConfig {
        val key = tier?.trim().orEmpty()
        return tiers[key]
            ?: tiers[defaultTier]
            ?: PlatformTierConfig.FALLBACK
    }

    companion object {
        /** 平台配置资产路径（相对 assets 根）。 */
        const val PRESET_PATH: String = "presets/platform/platform_configuration.json"

        /** 内置默认档位键。 */
        const val DEFAULT_TIER: String = "default"

        /** 内置兜底全集：单档位兜底挂在默认档位下。 */
        val FALLBACK_CONFIG: PlatformConfiguration = PlatformConfiguration(
            defaultTier = DEFAULT_TIER,
            tiers = mapOf(DEFAULT_TIER to PlatformTierConfig.FALLBACK),
        )

        /** 从资产源读平台配置；缺件 / 坏 JSON 整体回落 [FALLBACK_CONFIG]。 */
        fun load(source: AssetSource): PlatformConfiguration {
            val text = runCatching {
                source.open(PRESET_PATH)?.use {
                    it.readBytes().toString(StandardCharsets.UTF_8)
                }
            }.getOrNull() ?: return FALLBACK_CONFIG

            val root = WorldJson.parse(text) as? Map<String, Any?> ?: return FALLBACK_CONFIG
            return parse(root)
        }

        /** 解析全集对象表；抽出为 internal 纯函数，供单测钉住回落口径。 */
        internal fun parse(root: Map<String, Any?>): PlatformConfiguration {
            val defaultTier = WorldJson.str(root["default_tier"])
                ?.trim().orEmpty().ifEmpty { DEFAULT_TIER }
            val tierRoot = WorldJson.obj(root["tiers"])
            val tiers = LinkedHashMap<String, PlatformTierConfig>()
            tierRoot.forEach { (key, value) ->
                val obj = value as? Map<String, Any?> ?: return@forEach
                val tierKey = key.trim().ifEmpty { return@forEach }
                tiers[tierKey] = PlatformTierConfig.parse(tierKey, obj)
            }
            if (tiers.isEmpty()) return FALLBACK_CONFIG
            if (tiers[defaultTier] == null) return FALLBACK_CONFIG
            return PlatformConfiguration(defaultTier = defaultTier, tiers = tiers)
        }
    }
}
