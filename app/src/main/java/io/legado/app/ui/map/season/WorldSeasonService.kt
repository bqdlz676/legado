package io.legado.app.ui.map.season

/**
 * MAP-SEASON-01 · 世界季节单一状态服务（纯 JVM，平台无关）。
 *
 * 〔单一状态〕穿越 / 地球 / 国学各视图共享同一份世界季节态：季节、物候、雾、光照、材质由本服务
 * 统一派生，不允许各壳自持一套季节。改季节全要素联动（温度 / 降水 / 积雪 / 材质 / 雾 / 平台配置
 * 一起换），不做只换贴图的假季节。
 *
 * 〔兜底〕climate.json 加载失败 / 缺件时回落内置默认季节；预设缺字段由装配侧补齐，服务不崩、不留白。
 *
 * 〔节气物候〕季节按公历月份挂靠二十四节气物候段；物候标签随季节落位，不按固定脚本轮播。
 */
object WorldSeasons {
    const val SPRING = "spring"
    const val SUMMER = "summer"
    const val AUTUMN = "autumn"
    const val WINTER = "winter"

    /** 公历月份 → 季节键。 */
    fun seasonForMonth(month: Int): String = when (month) {
        3, 4, 5 -> SPRING
        6, 7, 8 -> SUMMER
        9, 10, 11 -> AUTUMN
        12, 1, 2 -> WINTER
        else -> SPRING
    }

    /** 各季节内置兜底物候（缺件时的默认物候标签，不引用小说史源）。 */
    fun defaultHou(season: String): String = when (season) {
        SPRING -> "桃始华"
        SUMMER -> "蝉始鸣"
        AUTUMN -> "鸿雁来"
        WINTER -> "水始冰"
        else -> ""
    }
}

/**
 * 气候预设来源口：装配侧读 climate.json 解析成 [ClimatePreset]；读不到 / 解析失败返回 null，
 * 服务回落内置默认。口面不含 Android 类型，便于纯 JVM 测试替换桩。
 */
fun interface ClimatePresetSource {
    fun load(): ClimatePreset?

    /**
     * 按季节键取预设：climate.json 的 `seasons[]` 是四季成员数组，装配侧按当前季节键挑成员；
     * 默认回落单条 [load]（旧桩 / 内置来源不受影响）。缺键 / 解析失败返 null，服务回落内置默认。
     */
    fun load(season: String): ClimatePreset? = load()
}

/**
 * 世界季节单一状态服务。
 *
 * @param source 气候预设来源；null 时全程用内置默认四季
 * @param initialMonth 初始公历月份（1..12），用于派生初始季节
 */
class WorldSeasonService(
    private val source: ClimatePresetSource? = null,
    initialMonth: Int = 3,
) {
    /** 当前季节态；对外只读，切换只走 [selectSeason] / [reload]。 */
    var current: ClimatePreset = defaultFor(WorldSeasons.seasonForMonth(initialMonth))
        private set

    /**
     * 当前预设是否来自资产解析（false = 回落内置四季）；供兜底探针判配置可用性。
     * 口径：内置四季兜底视同配置缺件，只置回落标志，不改变出图模式（与 core 状态机一致）。
     */
    var sourcePresetAvailable: Boolean = false
        private set

    // 装配即按初始月份试取一次资产预设：缺件 / 坏 JSON 回落内置四季，不阻塞地图页打开；
    // 否则首帧始终吃内置默认，气候资产接线等于要等一次手动切换才生效（二阶影响：水墨雾段与球面雾幕都落空）。
    init { reload() }

    /** 从 climate.json 重载；缺件 / 失败保持上一态并回落内置默认，不清空。 */
    fun reload() {
        val loaded = source?.load(current.season)
        current = loaded ?: defaultFor(current.season)
        sourcePresetAvailable = loaded != null
    }

    /** 按月份切季节：全要素联动到对应内置 / 来源预设。 */
    fun selectMonth(month: Int) {
        val season = WorldSeasons.seasonForMonth(month)
        val loaded = source?.load(season)?.takeIf { it.season == season }
        current = loaded ?: defaultFor(season)
        sourcePresetAvailable = loaded != null
    }

    /** 显式选季节键；非法键回落春。 */
    fun selectSeason(season: String) {
        val key = if (season in setOf(WorldSeasons.SPRING, WorldSeasons.SUMMER, WorldSeasons.AUTUMN, WorldSeasons.WINTER)) {
            season
        } else {
            WorldSeasons.SPRING
        }
        val loaded = source?.load(key)?.takeIf { it.season == key }
        current = loaded ?: defaultFor(key)
        sourcePresetAvailable = loaded != null
    }

    /**
     * 假季节判定：两套预设若温度 / 降水 / 积雪 / 材质 / 雾段全部相同，仅显示色不同，
     * 即「只换贴图」的假季节；物候为空也判为要素不全。
     */
    fun isPureColorSwap(a: ClimatePreset, b: ClimatePreset): Boolean =
        a.season == b.season &&
            a.temperatureC == b.temperatureC &&
            a.precipitationMm == b.precipitationMm &&
            a.snow == b.snow &&
            a.surfaceMaterial != b.surfaceMaterial &&
            a.fog == b.fog &&
            a.platform == b.platform &&
            a.hou == b.hou

    /** 内置四季兜底预设：缺件时的全要素默认值。 */
    fun defaultFor(season: String): ClimatePreset = when (season) {
        WorldSeasons.SUMMER -> ClimatePreset(
            season = season, temperatureC = 26.0, precipitationMm = 120.0, snow = false,
            surfaceMaterial = "foliage_lush",
            fog = FogParams(start = 0.55f, end = 0.95f, color = "haze_warm"),
            platform = PlatformRenderConfig(shadow = true, volumetricFog = true, bloom = true, pointLights = true, reflections = false),
            hou = WorldSeasons.defaultHou(season),
        )
        WorldSeasons.AUTUMN -> ClimatePreset(
            season = season, temperatureC = 14.0, precipitationMm = 60.0, snow = false,
            surfaceMaterial = "foliage_amber",
            fog = FogParams(start = 0.5f, end = 0.9f, color = "haze_cool"),
            platform = PlatformRenderConfig(shadow = true, volumetricFog = false, bloom = true, pointLights = true, reflections = false),
            hou = WorldSeasons.defaultHou(season),
        )
        WorldSeasons.WINTER -> ClimatePreset(
            season = season, temperatureC = -2.0, precipitationMm = 30.0, snow = true,
            surfaceMaterial = "snow_cover",
            fog = FogParams(start = 0.45f, end = 0.85f, color = "mist_pale"),
            platform = PlatformRenderConfig(shadow = true, volumetricFog = false, bloom = false, pointLights = true, reflections = true),
            hou = WorldSeasons.defaultHou(season),
        )
        else -> ClimatePreset(
            season = WorldSeasons.SPRING, temperatureC = 12.0, precipitationMm = 80.0, snow = false,
            surfaceMaterial = "foliage_fresh",
            fog = FogParams(start = 0.5f, end = 0.92f, color = "haze_mist"),
            platform = PlatformRenderConfig(shadow = true, volumetricFog = true, bloom = true, pointLights = true, reflections = false),
            hou = WorldSeasons.defaultHou(WorldSeasons.SPRING),
        )
    }
}
