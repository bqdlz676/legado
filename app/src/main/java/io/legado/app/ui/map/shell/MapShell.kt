package io.legado.app.ui.map.shell

import io.legado.app.help.place.PlaceLayers

/**
 * D17 地图壳 · 域枚举与目录常量（纯 JVM，不引用 Android / Compose 类型）。
 *
 * 规格依据：`docs/问题清单.md` D17 段（行 150）——一个 [io.legado.app.ui.main.PlaceMapActivity]
 * 统一壳：中国模式（2D 地图 + 3D 沙盘）共用 18 朝代图层；世界模式（2D 世界地图 + 3D 地球仪）
 * 挂 5 时段滑条；本单不含星空天象层与国学宇宙观层两个扩项（后续单独派单）。
 *
 * 本文件只收口枚举、目录与默认值；状态流转与入口路由见 [MapShellState] / [MapEntryRoute]。
 */

/** 地图地域：中国模式 / 世界模式（右上角 🌐 切换）。 */
enum class MapRegion(val label: String) {
    CHINA("中国"),
    WORLD("世界"),
}

/**
 * 壳内三视图位（四视图 = 中国 2D、中国沙盘、世界 2D、世界地球仪；位按地域分属）。
 *
 * 归档能力复用：3D 沙盘复用 `ui/map/sandbox`（TerrainElevation / DEM 解码回落 Flat），
 * 3D 地球仪复用 `ui/map/globe`；壳层不新建第三个渲染引擎。
 */
enum class MapViewMode(val label: String) {
    MAP_2D("二维地图"),
    SANDBOX_3D("三维沙盘"),
    GLOBE_3D("三维地球仪"),
}

/**
 * 图层开关项（D17 ③④⑦）。
 *
 * @property regionScope 图层归属地域：[LayerScope.SHARED] 两地均可用，
 *   [LayerScope.CHINA_ONLY] 仅中国模式，[LayerScope.WORLD_ONLY] 仅世界模式。
 */
enum class MapLayer(val label: String, val regionScope: LayerScope) {
    /** 疆域多边形（中国朝代图层 / 世界势力图层分别挂在 [BOUNDARY] 与 [POWER]）。 */
    BOUNDARY("疆域", LayerScope.CHINA_ONLY),
    CITY("城池", LayerScope.CHINA_ONLY),
    RIVER("河流", LayerScope.CHINA_ONLY),
    ROUTE("行军路线", LayerScope.CHINA_ONLY),
    CONTOUR("等高线", LayerScope.CHINA_ONLY),
    SATELLITE("卫星底图", LayerScope.SHARED),
    /** 世界 12 套势力多边形（罗马 / 波斯 / 蒙古…）。 */
    POWER("势力图层", LayerScope.WORLD_ONLY),
    PLACE_LABEL("地名标签", LayerScope.SHARED),
    /** 湖泊图层：半透明蓝面 + 湖岸线 + 古湖泊虚线轮廓，随朝代滑条显隐。 */
    LAKE("湖泊", LayerScope.CHINA_ONLY),
}

/** 图层地域归属范围。 */
enum class LayerScope { SHARED, CHINA_ONLY, WORLD_ONLY }

/** 入口分组：六主 / 二附 / 专题联动（D17 ② 2026-11-24 订正口径）。 */
enum class MapEntryGroup { SIX_MAIN, TWO_AUX, TOPIC }

/**
 * 九类入口（六主 + 二附 + 专题联动）。
 *
 * - 六主：阅读页地名气泡、发现页「地图」标签、「世界」标签、马克思卡、党史卡、战役卡；
 * - 二附：人物 Sheet「一生行迹」、书架长按「本书地理」；
 * - 专题联动：阅读页底栏 🗺️ 地图图标（弹当前页全部地名）。
 */
enum class MapEntrySource(val group: MapEntryGroup, val label: String) {
    PLACE_BUBBLE(MapEntryGroup.SIX_MAIN, "阅读页地名气泡"),
    DISCOVER_MAP(MapEntryGroup.SIX_MAIN, "发现页「地图」标签"),
    DISCOVER_WORLD(MapEntryGroup.SIX_MAIN, "「世界」标签"),
    MARX_CARD(MapEntryGroup.SIX_MAIN, "马克思卡片"),
    PARTY_CARD(MapEntryGroup.SIX_MAIN, "党史卡片"),
    BATTLE_CARD(MapEntryGroup.SIX_MAIN, "战役卡片"),
    PERSON_TRACE(MapEntryGroup.TWO_AUX, "人物 Sheet 一生行迹"),
    BOOK_GEOGRAPHY(MapEntryGroup.TWO_AUX, "书架长按本书地理"),
    TOPIC_MAP_ICON(MapEntryGroup.TOPIC, "阅读页底栏地图图标"),
}

/** 壳目录与默认值单源；调口径只改这里，界面层与单测都从这里取数。 */
object MapShellCatalog {

    /** 现代基线占位下标：滑条回到「今」时不取任何古代朝代 / 时段图层。 */
    const val MODERN_BASELINE: Int = -1

    /** 中国 18 朝代滑条目录；名单单源在 `help.place.PlaceLayers`（切片-05 18 套图层），不另立副本。 */
    val CHINA_DYNASTIES: List<String> get() = PlaceLayers.ALL.map { it.era }

    /** 世界 5 时段滑条目录（D17 ④：古典 / 中世纪 / 近代 / 二战 / 现代）。 */
    val WORLD_PERIODS: List<String> = listOf("古典", "中世纪", "近代", "二战", "现代")

    /** 地域 → 可选视图位。中国无地球仪、世界无沙盘，壳层切换时按此表回落。 */
    fun allowedViews(region: MapRegion): List<MapViewMode> = when (region) {
        MapRegion.CHINA -> listOf(MapViewMode.MAP_2D, MapViewMode.SANDBOX_3D)
        MapRegion.WORLD -> listOf(MapViewMode.MAP_2D, MapViewMode.GLOBE_3D)
    }

    /** 地域 → 默认开启图层（D17 ③：中国默认开 疆域 + 城池 + 河流 F-12）。 */
    fun defaultLayers(region: MapRegion): Set<MapLayer> = when (region) {
        MapRegion.CHINA -> setOf(MapLayer.BOUNDARY, MapLayer.CITY, MapLayer.RIVER)
        MapRegion.WORLD -> setOf(MapLayer.POWER, MapLayer.PLACE_LABEL)
    }

    /** 滑条目录：中国 18 朝代 / 世界 5 时段。 */
    fun eras(region: MapRegion): List<String> = when (region) {
        MapRegion.CHINA -> CHINA_DYNASTIES
        MapRegion.WORLD -> WORLD_PERIODS
    }

    /** 图层在给定地域是否可用；不可用图层不进开关面板，也不允许被打开。 */
    fun isApplicable(layer: MapLayer, region: MapRegion): Boolean = when (layer.regionScope) {
        LayerScope.SHARED -> true
        LayerScope.CHINA_ONLY -> region == MapRegion.CHINA
        LayerScope.WORLD_ONLY -> region == MapRegion.WORLD
    }
}
