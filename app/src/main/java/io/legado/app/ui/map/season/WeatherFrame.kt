package io.legado.app.ui.map.season

/**
 * 分层天气一帧：天空盒、天空色调、太阳角度、雾过渡、水面材质。
 *
 * 口径（规格 MAP-SEASON-01「分层天气参数：天空盒、太阳角度、雾、水面材质按预设混合」）：
 * 本件只携键与数值，不接 GL 管线；渲染装配层从帧内取数上屏。
 *
 * 不可变：字段全 val；缺键由构造侧回落到内置兜底帧，不留空白态。
 */
data class WeatherFrame(
    /** 天空盒素材键；空键回落默认天空盒。 */
    val skyboxKey: String,
    /** 天空色调 ARGB；用于两季之间的色调过渡。 */
    val skyTintArgb: Int,
    /** 太阳角度（度）。 */
    val sunAngleDeg: Double,
    /** 本季雾过渡曲线。 */
    val fog: SeasonFogTransition,
    /** 水面材质键。 */
    val waterMaterialKey: String,
) {
    companion object {
        /** 默认天空盒：中性基线。 */
        const val DEFAULT_SKYBOX: String = "skybox_default"

        /** 默认太阳角度：日间高位，缺角度时不压成逆光。 */
        const val DEFAULT_SUN_ANGLE: Double = 55.0

        /** 默认水面材质键：静水基线。 */
        const val DEFAULT_WATER: String = "water_default"

        /** 内置兜底帧：整份天气预设缺失或畸形时整体回落。 */
        val FALLBACK: WeatherFrame = WeatherFrame(
            skyboxKey = DEFAULT_SKYBOX,
            skyTintArgb = SeasonFogTransition.DEFAULT_FOG_COLOR_ARGB,
            sunAngleDeg = DEFAULT_SUN_ANGLE,
            fog = SeasonFogTransition.FALLBACK,
            waterMaterialKey = DEFAULT_WATER,
        )
    }
}
