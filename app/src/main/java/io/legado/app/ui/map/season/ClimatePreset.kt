package io.legado.app.ui.map.season

/**
 * MAP-SEASON-01 · 气候 / 雾 / 平台渲染配置预设（纯 JVM，平台无关）。
 *
 * 〔口径〕地域 / 气候预设携带温度、降水、积雪、地表材质、雾段与平台渲染绑定；
 * 雾过渡字段 fog_start / fog_end / fog_color；平台配置按阴影 / 体积雾 / Bloom / 点光源 / 反射绑定。
 * 预设缺失回落内置默认季节（见 [WorldSeasonService]），不空白、不崩。
 */
data class FogParams(
    /** 雾起始距离（归一化 0..1）。 */
    val start: Float,
    /** 雾结束距离（归一化 0..1）。 */
    val end: Float,
    /** 雾色键（由渲染层映射到配色，预设不写裸 hex）。 */
    val color: String,
) {
    init {
        require(start in 0f..1f) { "fog_start 必须在 0..1" }
        require(end in 0f..1f) { "fog_end 必须在 0..1" }
        require(end >= start) { "fog_end 不得早于 fog_start" }
    }
}

/** 平台渲染配置绑定：按图形平台开 / 关非核心特效，核心功能不降级。 */
data class PlatformRenderConfig(
    val shadow: Boolean,
    val volumetricFog: Boolean,
    val bloom: Boolean,
    val pointLights: Boolean,
    val reflections: Boolean,
)

/**
 * 一套季节气候预设。
 *
 * @param season 季节键（spring / summer / autumn / winter）
 * @param temperatureC 平均气温（摄氏度）
 * @param precipitationMm 月降水（毫米）
 * @param snow 是否积雪
 * @param surfaceMaterial 地表材质键
 * @param fog 雾段参数
 * @param platform 平台渲染绑定
 * @param hou 当期物候标签（与二十四节气物候对应，如「桃始华」）
 */
data class ClimatePreset(
    val season: String,
    val temperatureC: Double,
    val precipitationMm: Double,
    val snow: Boolean,
    val surfaceMaterial: String,
    val fog: FogParams,
    val platform: PlatformRenderConfig,
    val hou: String,
)
