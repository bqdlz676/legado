package io.legado.app.core.world

/**
 * 分层天气参数（纯 JVM 内核，只携键与强度，不接渲染管线）。
 *
 * 口径（总纲 §三「分层天气参数：天空盒、太阳角度、雾、IBL、水面材质按预设混合」）：
 * 天空盒 / IBL / 水面材质登记素材键；太阳角度为光照朝向角；雾键挂到季节雾曲线；
 * 强度 ∈ [0,1] 表该天气层在混合权重中的占比。
 *
 * 不可变：字段全 `val`；缺字段逐字段回落内置默认，不连坐整层天气。
 */
data class WeatherLayer(
    /** 天空盒素材键；空键回落默认天空盒。 */
    val skyboxKey: String,
    /** 太阳角度（度）；越界在解析侧夹取到 [DEFAULT_SUN_ANGLE] 附近合法区间。 */
    val sunAngleDeg: Double,
    /** 雾素材键；可空表示沿用季节预设雾曲线，不另挂天气雾。 */
    val fogKey: String?,
    /** IBL（环境光照）素材键。 */
    val iblKey: String,
    /** 水面材质键。 */
    val waterMaterialKey: String,
    /** 天气层强度 0..1；越界钳制。 */
    val intensity: Double,
) {
    companion object {
        /** 默认天空盒：中性基线，不偏任何季节色调。 */
        const val DEFAULT_SKYBOX: String = "skybox_default"

        /** 默认太阳角度：日间高位；缺角度时不压成逆光。 */
        const val DEFAULT_SUN_ANGLE: Double = 55.0

        /** 默认 IBL 键：中性环境光。 */
        const val DEFAULT_IBL: String = "ibl_default"

        /** 默认水面材质键：静水基线。 */
        const val DEFAULT_WATER: String = "water_default"

        /** 默认强度：0 表示该天气层不参与混合。 */
        const val DEFAULT_INTENSITY: Double = 0.0

        /** 太阳角度合法下限（度）。 */
        const val MIN_SUN_ANGLE: Double = 0.0

        /** 太阳角度合法上限（度）。 */
        const val MAX_SUN_ANGLE: Double = 180.0

        /** 内置兜底天气层：整段 weather 对象缺失 / 畸形时整体回落。 */
        val FALLBACK: WeatherLayer = WeatherLayer(
            skyboxKey = DEFAULT_SKYBOX,
            sunAngleDeg = DEFAULT_SUN_ANGLE,
            fogKey = null,
            iblKey = DEFAULT_IBL,
            waterMaterialKey = DEFAULT_WATER,
            intensity = DEFAULT_INTENSITY,
        )

        /**
         * 按字段解析对象表；缺字段 / 畸形值逐字段回落内置默认。
         * 抽出为 internal 纯函数：单测可直接钉住缺字段回落口径，不必走资产源。
         */
        internal fun parse(root: Map<String, Any?>?): WeatherLayer {
            if (root == null) return FALLBACK
            val skybox = WorldJson.str(root["skybox"])
                ?.trim().orEmpty().ifEmpty { DEFAULT_SKYBOX }
            val sunAngle = WorldJson.num(root["sun_angle_deg"])
                ?.takeIf { it.isFinite() }
                ?.coerceIn(MIN_SUN_ANGLE, MAX_SUN_ANGLE)
                ?: DEFAULT_SUN_ANGLE
            val fogKey = WorldJson.str(root["fog_key"])?.trim().orEmpty().ifEmpty { null }
            val ibl = WorldJson.str(root["ibl"])
                ?.trim().orEmpty().ifEmpty { DEFAULT_IBL }
            val water = WorldJson.str(root["water_material"])
                ?.trim().orEmpty().ifEmpty { DEFAULT_WATER }
            val intensity = WorldJson.num(root["intensity"])
                ?.takeIf { it.isFinite() }
                ?.coerceIn(0.0, 1.0)
                ?: DEFAULT_INTENSITY
            return WeatherLayer(
                skyboxKey = skybox,
                sunAngleDeg = sunAngle,
                fogKey = fogKey,
                iblKey = ibl,
                waterMaterialKey = water,
                intensity = intensity,
            )
        }
    }
}
