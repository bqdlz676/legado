package io.legado.app.ui.map.season

import io.legado.app.core.world.Season

/**
 * 内置四季天气资产表（kill switch 基线）。
 *
 * 为什么内置一份：预设资产在首启可能缺失或被截断，混合器拿不到某季预设时必须显式回落
 * 到内置默认季，而不是留空帧。本表数值回源自 BASE 四季季节预设，装配侧接入资产源后
 * 可把解析出的预设覆盖进混合器；本表只兜底，不参与资产解析。
 */
object BuiltinSeasonAssets {

    /** 四季帧表：季节单一来源，键与 [Season.wire] 一一对应。 */
    val frames: Map<Season, WeatherFrame> = mapOf(
        Season.SPRING to WeatherFrame(
            skyboxKey = "skybox_spring",
            skyTintArgb = SeasonFogTransition.parseArgb("#DCE8D8", SeasonFogTransition.DEFAULT_FOG_COLOR_ARGB),
            sunAngleDeg = 58.0,
            fog = SeasonFogTransition(
                fogStart = 260.0,
                fogEnd = 900.0,
                fogColorArgb = SeasonFogTransition.parseArgb("#DCE8D8", SeasonFogTransition.DEFAULT_FOG_COLOR_ARGB),
                initialFog = 0.05,
                intermediateDurationMs = 400L,
                maxDurationMs = 1600L,
            ),
            waterMaterialKey = "water_spring",
        ),
        Season.SUMMER to WeatherFrame(
            skyboxKey = "skybox_summer",
            skyTintArgb = SeasonFogTransition.parseArgb("#D8EFE8", SeasonFogTransition.DEFAULT_FOG_COLOR_ARGB),
            sunAngleDeg = 72.0,
            fog = SeasonFogTransition(
                fogStart = 280.0,
                fogEnd = 960.0,
                fogColorArgb = SeasonFogTransition.parseArgb("#D8EFE8", SeasonFogTransition.DEFAULT_FOG_COLOR_ARGB),
                initialFog = 0.0,
                intermediateDurationMs = 300L,
                maxDurationMs = 1400L,
            ),
            waterMaterialKey = "water_summer",
        ),
        Season.AUTUMN to WeatherFrame(
            skyboxKey = "skybox_autumn",
            skyTintArgb = SeasonFogTransition.parseArgb("#EADFC6", SeasonFogTransition.DEFAULT_FOG_COLOR_ARGB),
            sunAngleDeg = 48.0,
            fog = SeasonFogTransition(
                fogStart = 240.0,
                fogEnd = 820.0,
                fogColorArgb = SeasonFogTransition.parseArgb("#EADFC6", SeasonFogTransition.DEFAULT_FOG_COLOR_ARGB),
                initialFog = 0.1,
                intermediateDurationMs = 500L,
                maxDurationMs = 1800L,
            ),
            waterMaterialKey = "water_autumn",
        ),
        Season.WINTER to WeatherFrame(
            skyboxKey = "skybox_winter",
            skyTintArgb = SeasonFogTransition.parseArgb("#E7ECF3", SeasonFogTransition.DEFAULT_FOG_COLOR_ARGB),
            sunAngleDeg = 35.0,
            fog = SeasonFogTransition(
                fogStart = 200.0,
                fogEnd = 700.0,
                fogColorArgb = SeasonFogTransition.parseArgb("#E7ECF3", SeasonFogTransition.DEFAULT_FOG_COLOR_ARGB),
                initialFog = 0.18,
                intermediateDurationMs = 600L,
                maxDurationMs = 2000L,
            ),
            waterMaterialKey = "water_winter",
        ),
    )

    /** 取某季内置帧；认不出的季节回落春季内置帧（内置默认季口径）。 */
    fun frameOf(season: Season): WeatherFrame = frames[season] ?: frames.getValue(Season.SPRING)
}
