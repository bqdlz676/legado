package io.legado.app.core.world

import io.legado.app.core.data.source.AssetSource
import java.nio.charset.StandardCharsets

/**
 * 单季节预设的只读快照：雾过渡曲线 + 物象键 + 地表材质键 + 天气层。
 *
 * 口径冻结（总纲 §三 / GAP-P0-20261218-05 小单 1）：
 * - [fogStart] / [fogEnd]：雾起 / 雾满的距离单位，沿用既有 SandboxConfig 同口径单位；
 * - [fogColor]：雾色 hex `#RRGGBB`；
 * - [floraTokens]：该季物象素材键列表（春桃 / 夏荷 / 秋菊 / 冬雪…）；
 * - [surfaceMaterial]：地表材质键；biome 地域气候规则属另单，本件只携键、不取规则；
 * - [weather]：分层天气参数（天空盒 / 太阳角度 / IBL / 水面材质）；缺段回落兜底；
 * - [fogTransition]：雾时间曲线（初始雾 / 中间持续时间 / 最大时间）；缺段回落兜底。
 *
 * 边界：本件不接渲染管线，只承载数据与回落默认；着色 / 光照由后续装配层从快照取数。
 * 不可变：字段全 `val`，物象列表在构造侧复制为只读副本。
 */
data class SeasonPreset(
    val fogStart: Double,
    val fogEnd: Double,
    val fogColor: String,
    val floraTokens: List<FloraToken>,
    val surfaceMaterial: String,
    val weather: WeatherLayer = WeatherLayer.FALLBACK,
    val fogTransition: FogTransition = FogTransition.FALLBACK,
) {
    companion object {
        /** 预设资产目录（相对 assets 根）；与打包链发布台账口径一致。 */
        const val PRESET_DIR: String = "presets/season"

        /** 默认雾起始距离：沿用既有 SandboxConfig 260 单位口径；拦住 0 / 负距离。 */
        const val DEFAULT_FOG_START: Double = 260.0

        /** 默认雾满距离：必须 > fogStart，900 单位为兜底基线。 */
        const val DEFAULT_FOG_END: Double = 900.0

        /** 默认雾色：中性灰白；四季未指明时不偏任何季节色调。 */
        const val DEFAULT_FOG_COLOR: String = "#E8ECEF"

        /** 默认地表材质键：裸土基线；缺材质键时不指向未注册的季节材质。 */
        const val DEFAULT_SURFACE_MATERIAL: String = "bare_ground"

        /** 合法雾色 hex `#RRGGBB`；越界 / 非六位十六进制回落默认雾色，不把坏色带进快照。 */
        private val HEX_COLOR = Regex("^#[0-9A-Fa-f]{6}$")

        /**
         * 内置兜底预设：整份文件缺失 / 畸形时整体回落这一份；
         * 单字段缺失再逐字段回落上方默认值，不抛穿透、不留空白态。
         */
        val FALLBACK: SeasonPreset = SeasonPreset(
            fogStart = DEFAULT_FOG_START,
            fogEnd = DEFAULT_FOG_END,
            fogColor = DEFAULT_FOG_COLOR,
            floraTokens = emptyList(),
            surfaceMaterial = DEFAULT_SURFACE_MATERIAL,
        )

        /**
         * 从资产源读季节预设。
         *
         * 回落次序：文件缺失 / 读失败 / 根节点非对象 → [FALLBACK]；
         * 字段类型错 / 越界 / 空白 → 该字段回落内置默认，不连坐整份预设。
         *
         * @param source 资产接缝；core 不绑定 Android AssetManager，由装配侧注入。
         * @param season 目标季节；文件名按 [Season.wire] 落位。
         */
        fun load(source: AssetSource, season: Season): SeasonPreset {
            val text = runCatching {
                source.open("$PRESET_DIR/${season.wire}.json")?.use {
                    it.readBytes().toString(StandardCharsets.UTF_8)
                }
            }.getOrNull() ?: return FALLBACK

            val root = WorldJson.parse(text) as? Map<String, Any?> ?: return FALLBACK
            return parse(root)
        }

        /**
         * 按字段解析对象表；缺字段 / 畸形值逐字段回落内置默认。
         * 抽出为 internal 纯函数：单测可直接钉住缺字段回落口径，不必走资产源。
         */
        internal fun parse(root: Map<String, Any?>): SeasonPreset {
            val fogStart = WorldJson.num(root["fog_start"])
                ?.takeIf { it > 0.0 } ?: DEFAULT_FOG_START
            // 不变量 fog_end > fog_start：给定终点 ≤ 起点时终点回落默认，不把非法曲线带进快照。
            val fogEnd = WorldJson.num(root["fog_end"])
                ?.takeIf { it > fogStart } ?: DEFAULT_FOG_END
            val fogColor = WorldJson.str(root["fog_color"])
                ?.takeIf { HEX_COLOR.matches(it.trim()) } ?: DEFAULT_FOG_COLOR
            val flora = WorldJson.arr(root["flora_tokens"]).mapNotNull { entry ->
                val obj = entry as? Map<String, Any?> ?: return@mapNotNull null
                val token = WorldJson.str(obj["token"])?.trim().orEmpty()
                if (token.isEmpty()) return@mapNotNull null
                val label = WorldJson.str(obj["label"])?.trim().orEmpty()
                FloraToken(token, label.ifEmpty { token })
            }
            val surface = WorldJson.str(root["surface_material"])
                ?.trim().orEmpty().ifEmpty { DEFAULT_SURFACE_MATERIAL }
            val weather = WeatherLayer.parse(WorldJson.obj(root["weather"]))
            val fogTransition = FogTransition.parse(WorldJson.obj(root["fog_transition"]))
            return SeasonPreset(
                fogStart = fogStart,
                fogEnd = fogEnd,
                fogColor = fogColor,
                floraTokens = flora,
                surfaceMaterial = surface,
                weather = weather,
                fogTransition = fogTransition,
            )
        }
    }
}
