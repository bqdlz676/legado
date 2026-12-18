package io.legado.app.core.worldstate

/**
 * 地表 / 水面状态枚举（渲染材质与通行规则共用同一套取值，禁止两侧各维护一套映射）。
 */
enum class SurfaceState {

    /** 开阔水面：不可步行通过。 */
    WATER,

    /** 冻结冰面：冬季雪 / 雨冻结而成，可步行通过。 */
    ICE,

    /** 积雪覆盖：非冬季降雪后的地表，可步行通过。 */
    SNOW_COVER,

    /** 苍翠地表：常规可通行陆地。 */
    GREEN,
}

/**
 * 由单一中间判定 [TerrainKind] 派生的双视图结果：渲染材质 [surface] 与通行判定 [passable]
 * 必须来自同一个派生结果，两套规则不得各算一套（冰面渲染与通行判定同源不变量）。
 *
 * @param surface 渲染应取的地表材质。
 * @param passable 该地表是否可步行通行。
 */
data class TerrainView(
    val surface: SurfaceState,
    val passable: Boolean,
)

/**
 * 内部中间判定（单一事实来源）：渲染材质与通行性只允许从这里映射，
 * 不允许两个视图各自再判一次季节与天气。
 */
private enum class TerrainKind {

    /** 冻结：冬季 + 降雪 / 降雨 / 强扰动，水面结硬冰。 */
    FROZEN,

    /** 积水：非冬季降雨，地表为开阔水面。 */
    WET_WATER,

    /** 积雪：非冬季降雪覆盖。 */
    SNOWY,

    /** 苍翠：常规陆地。 */
    VERDANT,
}

/**
 * 纯函数派生地表视图（无副作用、无全局状态，可在纯 JVM 下单测）。
 *
 * 〔冻结口径〕仅冬季进入冻结判定；非冬季的雪 / 雨按湿地表处理——季节是长期气候背景，
 * 天气是短期扰动，跨季节强行冻结违背世界常识。强度 ≥0.7 视为强扰动，
 * 冬季强雾 / 强云也按冻结兜底（边界天气不给空白态）。
 *
 * 〔通行口径〕通行性只随 [TerrainKind] 映射：冰面 / 积雪 / 陆地可通行，水面不可通行；
 * 渲染材质 [TerrainView.surface] 与通行性 [TerrainView.passable] 共用同一中间结果，
 * 同一份 [WorldStateSnapshot] 下渲染层、通行规则、知识卡片读到的地表必然一致。
 *
 * @param season 季节。
 * @param weather 天气。
 * @param intensity 天气强度 0..1；越界在函数内夹取。
 * @return 同源双视图。
 */
fun deriveTerrain(season: Season, weather: Weather, intensity: Double): TerrainView {
    val normalizedIntensity = intensity.coerceIn(0.0, 1.0)
    val kind = when {
        season == Season.WINTER &&
            (weather == Weather.SNOW || weather == Weather.RAIN || normalizedIntensity >= 0.7) ->
            TerrainKind.FROZEN
        weather == Weather.RAIN -> TerrainKind.WET_WATER
        weather == Weather.SNOW -> TerrainKind.SNOWY
        season == Season.WINTER -> TerrainKind.SNOWY
        else -> TerrainKind.VERDANT
    }
    return when (kind) {
        TerrainKind.FROZEN -> TerrainView(SurfaceState.ICE, passable = true)
        TerrainKind.WET_WATER -> TerrainView(SurfaceState.WATER, passable = false)
        TerrainKind.SNOWY -> TerrainView(SurfaceState.SNOW_COVER, passable = true)
        TerrainKind.VERDANT -> TerrainView(SurfaceState.GREEN, passable = true)
    }
}
