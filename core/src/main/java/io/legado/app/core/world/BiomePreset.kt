package io.legado.app.core.world

import io.legado.app.core.data.source.AssetSource
import java.nio.charset.StandardCharsets

/**
 * 地域气候（biome）预设只读快照：温度 / 降水 / 积雪 / 地表材质 / 生成规则 / 天气层。
 *
 * 口径（总纲 §三「JSON 地域/气候预设：温度、降水、积雪、地表材质、生成规则」）：
 * 本件只携气候字段与素材键，不接地形生成管线；规则键供装配侧挂生成规则表。
 *
 * 边界：缺文件 / 坏 JSON 整体回落 [FALLBACK]；单字段畸形逐字段回落默认，不连坐整份预设。
 * 不可变：字段全 `val`。
 */
data class BiomePreset(
    /** 地域气候键；与资产文件名一致。 */
    val id: String,
    /** 基准温度（摄氏度）；非有限值回落默认。 */
    val temperature: Double,
    /** 降水强度 0..1；越界钳制。 */
    val rainfall: Double,
    /** 积雪覆盖度 0..1；越界钳制。 */
    val snowCover: Double,
    /** 地表材质键；空键回落裸土基线。 */
    val surfaceMaterial: String,
    /** 生成规则键；空键回落默认规则。 */
    val generationRule: String,
    /** 该地域天气层参数；缺段回落 [WeatherLayer.FALLBACK]。 */
    val weather: WeatherLayer,
) {
    companion object {
        /** 预设资产目录（相对 assets 根）。 */
        const val PRESET_DIR: String = "presets/biome"

        /** 默认温度：温和基线 15℃。 */
        const val DEFAULT_TEMPERATURE: Double = 15.0

        /** 默认降水：无降水。 */
        const val DEFAULT_RAINFALL: Double = 0.0

        /** 默认积雪：无积雪。 */
        const val DEFAULT_SNOW_COVER: Double = 0.0

        /** 默认地表材质键：裸土基线；与季节预设同口径。 */
        const val DEFAULT_SURFACE_MATERIAL: String = SeasonPreset.DEFAULT_SURFACE_MATERIAL

        /** 默认生成规则键：通用规则。 */
        const val DEFAULT_GENERATION_RULE: String = "rule_default"

        /** 内置兜底 biome：整份文件缺失 / 畸形时整体回落。 */
        val FALLBACK: BiomePreset = BiomePreset(
            id = "default",
            temperature = DEFAULT_TEMPERATURE,
            rainfall = DEFAULT_RAINFALL,
            snowCover = DEFAULT_SNOW_COVER,
            surfaceMaterial = DEFAULT_SURFACE_MATERIAL,
            generationRule = DEFAULT_GENERATION_RULE,
            weather = WeatherLayer.FALLBACK,
        )

        /**
         * 从资产源读 biome 预设。
         *
         * 回落次序：文件缺失 / 读失败 / 根节点非对象 → [FALLBACK]；
         * 字段类型错 / 越界 / 空白 → 该字段回落内置默认，不连坐整份预设。
         */
        fun load(source: AssetSource, id: String): BiomePreset {
            val safeId = id.trim().ifEmpty { FALLBACK.id }
            val text = runCatching {
                source.open("$PRESET_DIR/$safeId.json")?.use {
                    it.readBytes().toString(StandardCharsets.UTF_8)
                }
            }.getOrNull() ?: return FALLBACK

            val root = WorldJson.parse(text) as? Map<String, Any?> ?: return FALLBACK
            return parse(root, safeId)
        }

        /**
         * 按字段解析对象表；抽出为 internal 纯函数，单测可直接钉住缺字段回落口径。
         */
        internal fun parse(root: Map<String, Any?>, fallbackId: String): BiomePreset {
            val id = WorldJson.str(root["id"])?.trim().orEmpty().ifEmpty { fallbackId }
            val temperature = WorldJson.num(root["temperature"])
                ?.takeIf { it.isFinite() } ?: DEFAULT_TEMPERATURE
            val rainfall = WorldJson.num(root["rainfall"])
                ?.takeIf { it.isFinite() }?.coerceIn(0.0, 1.0) ?: DEFAULT_RAINFALL
            val snowCover = WorldJson.num(root["snow_cover"])
                ?.takeIf { it.isFinite() }?.coerceIn(0.0, 1.0) ?: DEFAULT_SNOW_COVER
            val surface = WorldJson.str(root["surface_material"])
                ?.trim().orEmpty().ifEmpty { DEFAULT_SURFACE_MATERIAL }
            val rule = WorldJson.str(root["generation_rule"])
                ?.trim().orEmpty().ifEmpty { DEFAULT_GENERATION_RULE }
            val weather = WeatherLayer.parse(WorldJson.obj(root["weather"]))
            return BiomePreset(
                id = id,
                temperature = temperature,
                rainfall = rainfall,
                snowCover = snowCover,
                surfaceMaterial = surface,
                generationRule = rule,
                weather = weather,
            )
        }
    }
}
