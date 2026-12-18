package io.legado.app.core.climate

import io.legado.app.core.worldstate.Season
import io.legado.app.core.worldstate.WorldStateSnapshot

/**
 * 季节 → 气候预设全要素桥接（纯函数、零平台依赖，可在纯 JVM 下单测）。
 *
 * 为什么归 core：渲染层、通行规则、知识卡片都读同一份 [WorldStateSnapshot]；本件只做快照季节到
 * 气候预设季节键的映射，取出该季全部要素（物象 / 地表材质 / 雾 / 天空盒 / IBL / 水面 / 温度 / 降水 /
 * 积雪），调用方传 snapshot + climate 即可，不允许另算一套季节规则。
 *
 * 〔联动口径〕改季节全要素随快照季节切换：映射键 SPRING→spring、SUMMER→summer、AUTUMN→autumn、
 * WINTER→winter；预设缺该季时回落 [GardenClimateDefaults.defaultSeason]，并在
 * [SeasonElementView.fellBackToDefault] 留可观测标记（kill switch：预设缺失回内置默认季节）。
 *
 * 〔同源口径〕冰面渲染与通行判定仍由 [WorldStateSnapshot.terrain] 同源派生，本桥接不重复判地表。
 */

/**
 * 快照季节 → 气候预设季节键。键名冻结对齐 [GardenClimateDefaults.SEASONS]，接线层解析配置时复用同一套。
 */
fun Season.climateKey(): String = when (this) {
    Season.SPRING -> "spring"
    Season.SUMMER -> "summer"
    Season.AUTUMN -> "autumn"
    Season.WINTER -> "winter"
}

/**
 * 单季要素视图：命中（或回落得到）的季预设 + 回落标记；字段经只读访问器透出，供渲染层 / 卡片直接读。
 *
 * @param preset 该季气候预设（命中或内置默认回落）。
 * @param fellBackToDefault 为真表示气候预设缺该季，已回落内置默认季；渲染 / 统计可据此留痕。
 */
data class SeasonElementView(
    val preset: SeasonPreset,
    val fellBackToDefault: Boolean,
) {
    /** 季节键（spring / summer / autumn / winter）。 */
    val seasonKey: String get() = preset.season

    /** 季节名（春 / 夏 / 秋 / 冬）。 */
    val seasonName: String get() = preset.seasonName

    /** 物象 id。 */
    val symbolId: String get() = preset.symbolId

    /** 物象名。 */
    val symbolName: String get() = preset.symbolName

    /** 物象描述。 */
    val symbolDescription: String get() = preset.symbolDescription

    /** 温度下限（摄氏度）。 */
    val tempMinC: Double get() = preset.tempMinC

    /** 温度上限（摄氏度）。 */
    val tempMaxC: Double get() = preset.tempMaxC

    /** 降水档（none / light_rain / moderate_rain / heavy_rain / snow）。 */
    val precipitationLevel: String get() = preset.precipitationLevel

    /** 降水量（mm）。 */
    val precipitationMm: Double get() = preset.precipitationMm

    /** 是否启用积雪。 */
    val snowEnabled: Boolean get() = preset.snowEnabled

    /** 积雪深度（cm）。 */
    val snowDepthCm: Double get() = preset.snowDepthCm

    /** 地表材质 id。 */
    val surfaceMaterialId: String get() = preset.surfaceMaterialId

    /** 物象生成规则文案。 */
    val generationRule: String get() = preset.generationRule

    /** 雾曲线预设。 */
    val fog: FogPreset get() = preset.fog

    /** 天空盒预设。 */
    val skybox: SkyboxPreset get() = preset.skybox

    /** IBL 预设。 */
    val ibl: IblPreset get() = preset.ibl

    /** 水面材质预设。 */
    val water: WaterPreset get() = preset.water
}

/**
 * 由快照与气候预设推导完整季要素视图。
 *
 * 〔不抛口径〕气候预设季节列表为空、缺该季等边界全部走内置默认季回落，函数不抛异常、不读全局状态；
 * 同入参两次结果逐字段一致（确定性）。
 *
 * @param snapshot 世界状态快照（季节为唯一季节事实来源）。
 * @param climate 解析后的气候预设。
 * @return 该季要素视图；[SeasonElementView.fellBackToDefault] 标识是否回落过内置默认。
 */
fun seasonElementOf(snapshot: WorldStateSnapshot, climate: GardenClimatePreset): SeasonElementView {
    val key = snapshot.season.climateKey()
    val hit = climate.seasons.firstOrNull { it.season == key }
    return if (hit != null) {
        SeasonElementView(hit, fellBackToDefault = false)
    } else {
        SeasonElementView(GardenClimateDefaults.defaultSeason(key), fellBackToDefault = true)
    }
}
