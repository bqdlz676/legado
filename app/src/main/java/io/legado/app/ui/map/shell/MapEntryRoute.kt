package io.legado.app.ui.map.shell

/**
 * D17 地图壳 · 入口集合路由（D17 ②：六主 + 二附 + 专题联动）。
 *
 * 每个入口源解析到一条初始壳态（地域 / 视图位 / 党史模式 / 聚焦目标）；纯函数，
 * 不读 Intent、不碰 Context。Activity 接线时把 Intent extras 装配成 [MapEntryRequest]，
 * 再用 [resolveEntry] 落初始态；数据归属边界：行迹线坐标归 D18，党史多边形 / phase 归 D19，
 * 战役档案归战役卡入口本身，本壳只提供入口到视图的路由。
 */
data class MapEntryRequest(
    val source: MapEntrySource,
    /** 聚焦地名（气泡 / 行迹 / 本书地理 / 底栏地名列表选中项）。 */
    val placeName: String? = null,
    /** 战役档案 id（战役卡片入口）。 */
    val campaignId: String? = null,
    /** 调用方判定的世界地名提示；未明示时按中国模式兜底。 */
    val world: Boolean = false,
)

/** 入口源 → 初始地域；卡片入口按自身归属固定，其余入口随 world 提示走。 */
private fun regionFor(source: MapEntrySource, world: Boolean): MapRegion = when (source) {
    MapEntrySource.DISCOVER_MAP -> MapRegion.CHINA
    MapEntrySource.DISCOVER_WORLD, MapEntrySource.MARX_CARD -> MapRegion.WORLD
    MapEntrySource.PARTY_CARD -> MapRegion.CHINA
    else -> if (world) MapRegion.WORLD else MapRegion.CHINA
}

/** 入口源 → 初始视图位；战役卡按地域进沙盘 / 地球仪回放，其余落 2D。 */
private fun viewFor(source: MapEntrySource, region: MapRegion): MapViewMode = when (source) {
    MapEntrySource.BATTLE_CARD -> when (region) {
        MapRegion.CHINA -> MapViewMode.SANDBOX_3D
        MapRegion.WORLD -> MapViewMode.GLOBE_3D
    }
    else -> MapViewMode.MAP_2D
}

/**
 * 入口请求 → 初始壳态。
 *
 * 路由铁律：入口固定归属优先于 world 提示（地图标签恒中国、世界标签 / 马克思卡恒世界、
 * 党史卡恒中国）；视图位必须落在地域可选集内，非法组合由 [MapShellState] 回落。
 */
fun resolveEntry(request: MapEntryRequest): MapShellState {
    val region = regionFor(request.source, request.world)
    val view = viewFor(request.source, region)
    val base = MapShellState.initial(region)
    return base.copy(
        view = if (view in base.allowedViews) view else MapViewMode.MAP_2D,
        partyMode = request.source == MapEntrySource.PARTY_CARD,
        placeName = request.placeName,
        campaignId = request.campaignId,
    )
}
