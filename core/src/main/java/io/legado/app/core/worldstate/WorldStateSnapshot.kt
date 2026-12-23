package io.legado.app.core.worldstate

/**
 * 季节（四季枚举；取值封闭，字符串解析归接线层，本件不做反序列化兜底）。
 */
enum class Season {
    SPRING, SUMMER, AUTUMN, WINTER
}

/**
 * 天气（短期扰动；强度由 [WorldStateSnapshot.weatherIntensity] 携带，归一到 0..1）。
 */
enum class Weather {
    /** 晴。 */
    CLEAR,

    /** 多云。 */
    CLOUDY,

    /** 雨。 */
    RAIN,

    /** 雪。 */
    SNOW,

    /** 雾。 */
    FOG,
}

/**
 * 沙盘缩放层级（线性无档缩放的四档锚点；本件只存档位，不做档位间插值）。
 *
 * 〔层级口径〕L0=长安（城级近景）→ L1=中国（国土级）→ L2=地球（行星级）→ L3=星空（天球级），
 * 与 3D 沙盘从城到星的线性缩放一一对应；渲染层按本档位取对应比例尺的地图与星图素材。
 */
enum class ZoomLevel {
    /** L0 长安（城级近景）。 */
    L0_CHANGAN,

    /** L1 中国（国土级）。 */
    L1_CHINA,

    /** L2 地球（行星级）。 */
    L2_GLOBE,

    /** L3 星空（天球级）。 */
    L3_STAR_SKY,
}

/**
 * 单一世界状态只读快照（不可变）：季节、天气、时刻、缩放层级、选中对象、节气名一份事实，
 * 渲染层、通行规则、知识卡片、事件回放全部读取同一份快照，不各自缓存副本。
 *
 * 〔归一兜底口径〕构造即归一：时刻夹到 0..23 点；天气强度夹到 0..1；空白字符串归一为 null；
 * 任何边界输入都不抛异常、不因 null 崩溃。
 *
 * 〔时刻口径〕用一天内的小时数 [hour]（0..23），不存 epoch 毫秒：本件只服务场景光照与
 * 时段规则，绝对时间归调度 / 回放层；后续如需毫秒再扩展字段，不改动本快照既有语义。
 *
 * @param season 季节（长期气候背景）。
 * @param weather 天气（短期扰动）。
 * @param hour 一天内小时数；越界夹取到 0..23。
 * @param zoomLevel 当前缩放层级。
 * @param selectedObjectId 选中对象 id；空白归一为 null，表示当前无选中。
 * @param solarTerm 节气名（可空，不接历法；历法推算归接线层）。
 * @param weatherIntensity 天气强度 0..1；越界夹取。
 */
class WorldStateSnapshot(
    season: Season,
    weather: Weather,
    hour: Int,
    zoomLevel: ZoomLevel,
    selectedObjectId: String?,
    solarTerm: String?,
    weatherIntensity: Double,
) {

    val season: Season = season

    val weather: Weather = weather

    /** 归一后的小时数（0..23）。 */
    val hour: Int = hour.coerceIn(0, 23)

    val zoomLevel: ZoomLevel = zoomLevel

    /** 归一后的选中对象 id；空白为 null。 */
    val selectedObjectId: String? = selectedObjectId?.trim()?.ifBlank { null }

    /** 归一后的节气名；空白为 null。 */
    val solarTerm: String? = solarTerm?.trim()?.ifBlank { null }

    /** 归一后的天气强度（0..1）。 */
    val weatherIntensity: Double = weatherIntensity.coerceIn(0.0, 1.0)

    /**
     * 由本快照派生的地表双视图（同源：渲染材质与通行判定共用同一个 [TerrainView]，
     * 不允许调用方另算一套）。
     */
    val terrain: TerrainView
        get() = deriveTerrain(season, weather, weatherIntensity)

    /** 替换季节：返回新快照，旧实例字段不变。 */
    fun withSeason(season: Season): WorldStateSnapshot =
        WorldStateSnapshot(season, weather, hour, zoomLevel, selectedObjectId, solarTerm, weatherIntensity)

    /** 替换天气；强度不传则沿用原强度。 */
    fun withWeather(weather: Weather, intensity: Double = this.weatherIntensity): WorldStateSnapshot =
        WorldStateSnapshot(season, weather, hour, zoomLevel, selectedObjectId, solarTerm, intensity)

    /** 替换缩放层级。 */
    fun withZoom(zoomLevel: ZoomLevel): WorldStateSnapshot =
        WorldStateSnapshot(season, weather, hour, zoomLevel, selectedObjectId, solarTerm, weatherIntensity)

    /** 替换选中对象 id；空白归一为 null。 */
    fun withSelectedObject(selectedObjectId: String?): WorldStateSnapshot =
        WorldStateSnapshot(season, weather, hour, zoomLevel, selectedObjectId, solarTerm, weatherIntensity)

    /** 清空选中对象。 */
    fun clearSelected(): WorldStateSnapshot =
        WorldStateSnapshot(season, weather, hour, zoomLevel, null, solarTerm, weatherIntensity)

    companion object {

        /**
         * 缺省快照：春、晴、正午、长安层级、无选中对象、无节气。
         * 空数据 / 启动未加载完时兜底使用，不崩溃、不抛异常。
         */
        fun default(): WorldStateSnapshot = WorldStateSnapshot(
            season = Season.SPRING,
            weather = Weather.CLEAR,
            hour = 12,
            zoomLevel = ZoomLevel.L0_CHANGAN,
            selectedObjectId = null,
            solarTerm = null,
            weatherIntensity = 0.0,
        )
    }
}

/**
 * 世界状态只读视图接口：后续渲染 / 知识卡片 / 回放只持有本接口，读同一份 [WorldStateSnapshot]，
 * 不接线、不引用任何 UI；实现方可以是沙盘、卡片模型或回放状态机。
 */
interface WorldStateReader {

    /** 当前世界状态快照（实现方返回同一份只读实例，不得每次生成新副本）。 */
    val snapshot: WorldStateSnapshot
}
