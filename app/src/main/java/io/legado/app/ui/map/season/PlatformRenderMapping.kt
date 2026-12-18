package io.legado.app.ui.map.season

import com.google.gson.Gson
import com.google.gson.JsonParser

/**
 * 平台渲染配置映射（UI 装配层纯 JVM，Gson 解析）。
 *
 * 口径（规格 MAP-SEASON-01「阴影、体积雾、Bloom、点光源、反射按平台绑定」）：
 * 本层只把平台档位 JSON 映射成渲染特效开关绑定，不接 GL 管线、不删减功能；
 * 五項特效为阴影 shadow、体积雾 volumetric_fog、Bloom bloom、点光源 point_lights、反射 reflections。
 *
 * 边界：坏 JSON、根节点非对象、档位表缺失或为空 → 整体回落内置默认配置；
 * 单档位字段缺失只丢该字段（特效缺省关闭，保守画质），不连坐其余档位。回落原因留痕在 [parseReason]。
 */
data class PlatformRenderBinding(
    /** 档位键：low / balanced / high / default。 */
    val tier: String,
    /** 渲染后端键（gles / vulkan）。 */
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
    /** 五项特效开关按固定顺序输出：阴影、体积雾、Bloom、点光源、反射。 */
    val effects: List<Boolean>
        get() = listOf(shadow, volumetricFog, bloom, pointLights, reflections)

    companion object {
        /** 内置兜底后端：兼容基线后端。 */
        const val DEFAULT_BACKEND: String = "gles"

        /** 内置兜底材质包：通用包。 */
        const val DEFAULT_BUNDLE: String = "bundle_default"

        /** 内置兜底绑定：五项特效全关，保守回落。 */
        val FALLBACK: PlatformRenderBinding = PlatformRenderBinding(
            tier = "default",
            renderBackend = DEFAULT_BACKEND,
            materialBundleKey = DEFAULT_BUNDLE,
            shadow = false,
            volumetricFog = false,
            bloom = false,
            pointLights = false,
            reflections = false,
        )
    }
}

/**
 * 平台渲染配置全集：档位键 → 单档位绑定。
 *
 * @param defaultTier 缺档位时回落到的默认档位键。
 * @param tiers 已解析档位表；键与 [PlatformRenderBinding.tier] 一致。
 * @param parseReason 解析回落原因留痕；正常解析为 "ok"。
 */
data class PlatformRenderMapping(
    val defaultTier: String,
    val tiers: Map<String, PlatformRenderBinding>,
    val parseReason: String,
) {
    /**
     * 解析档位：给定档位缺失 → 默认档位 → 内置兜底绑定；null / 空白按缺档位处理。
     */
    fun resolve(tier: String?): PlatformRenderBinding {
        val key = tier?.trim().orEmpty()
        return tiers[key] ?: tiers[defaultTier] ?: PlatformRenderBinding.FALLBACK
    }

    companion object {
        /** 内置默认档位键。 */
        const val DEFAULT_TIER: String = "default"

        /** Gson 实例复用：纯解析无状态，单次装配共享即可。 */
        private val gson = Gson()

        /** 内置兜底全集：单档位兜底挂在默认档位下。 */
        val FALLBACK: PlatformRenderMapping = PlatformRenderMapping(
            defaultTier = DEFAULT_TIER,
            tiers = mapOf(DEFAULT_TIER to PlatformRenderBinding.FALLBACK),
            parseReason = "fallback",
        )

        /** 解析用 DTO：字段名与平台配置 JSON 键逐字对齐；Gson 绕过构造器，缺省保持 null。 */
        private data class TierDto(
            val render_backend: String? = null,
            val material_bundle: String? = null,
            val shadow: Boolean? = null,
            val volumetric_fog: Boolean? = null,
            val bloom: Boolean? = null,
            val point_lights: Boolean? = null,
            val reflections: Boolean? = null,
        )

        private data class PlatformDto(
            val default_tier: String? = null,
            val tiers: Map<String, TierDto>? = null,
        )

        /**
         * 解析平台配置 JSON 字符串。
         *
         * 回落次序：空白文本 → 兜底（reason empty）；坏 JSON / 根节点非对象 → 兜底（reason invalid）；
         * 档位表空 → 兜底（reason no-tiers）；字段类型错位按缺省处理。任何路径都不抛穿透。
         */
        fun parse(json: String?): PlatformRenderMapping {
            if (json.isNullOrBlank()) return FALLBACK.copy(parseReason = "empty")
            val root = runCatching {
                JsonParser.parseString(json).takeIf { it.isJsonObject }?.asJsonObject
            }.getOrNull() ?: return FALLBACK.copy(parseReason = "invalid")

            val dto = runCatching { gson.fromJson(root, PlatformDto::class.java) }.getOrNull()
                ?: return FALLBACK.copy(parseReason = "invalid")

            val defaultTier = dto.default_tier?.trim().orEmpty().ifEmpty { DEFAULT_TIER }
            val tierEntries = dto.tiers.orEmpty().mapNotNull { (key, value) ->
                val tierKey = key.trim().ifEmpty { return@mapNotNull null }
                tierKey to value.toBinding(tierKey)
            }
            if (tierEntries.isEmpty()) return FALLBACK.copy(parseReason = "no-tiers")
            val tiers = tierEntries.toMap()
            if (tiers[defaultTier] == null) return FALLBACK.copy(parseReason = "no-default-tier")
            return PlatformRenderMapping(defaultTier = defaultTier, tiers = tiers, parseReason = "ok")
        }

        private fun TierDto?.toBinding(tier: String): PlatformRenderBinding {
            val dto = this ?: return PlatformRenderBinding.FALLBACK.copy(tier = tier)
            return PlatformRenderBinding(
                tier = tier,
                renderBackend = dto.render_backend?.trim().orEmpty().ifEmpty { PlatformRenderBinding.DEFAULT_BACKEND },
                materialBundleKey = dto.material_bundle?.trim().orEmpty().ifEmpty { PlatformRenderBinding.DEFAULT_BUNDLE },
                shadow = dto.shadow ?: false,
                volumetricFog = dto.volumetric_fog ?: false,
                bloom = dto.bloom ?: false,
                pointLights = dto.point_lights ?: false,
                reflections = dto.reflections ?: false,
            )
        }

        private fun PlatformRenderBinding.copy(tier: String) = PlatformRenderBinding(
            tier = tier,
            renderBackend = renderBackend,
            materialBundleKey = materialBundleKey,
            shadow = shadow,
            volumetricFog = volumetricFog,
            bloom = bloom,
            pointLights = pointLights,
            reflections = reflections,
        )
    }
}
