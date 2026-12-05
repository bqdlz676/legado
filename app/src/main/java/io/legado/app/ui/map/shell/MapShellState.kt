package io.legado.app.ui.map.shell

/**
 * D17 地图壳 · 壳状态与纯流转函数（纯 JVM，可直接表驱动单测）。
 *
 * 所有流转都是「旧状态 → 新状态」的纯函数：不碰 Activity / WebView / Compose 状态，
 * 界面层只把这些函数的结果绑到 UI 上。规则口径：
 *
 * - 地域与视图位绑定：中国只出 2D / 沙盘，世界只出 2D / 地球仪，越界视图回落 2D；
 * - 图层按地域适用范围过滤，不可用图层不允许被打开；
 * - 朝代 / 时段滑条下标夹紧到当前地域目录；[MapShellCatalog.MODERN_BASELINE] 为「今」基线；
 * - 古湖泊图层只在历史朝代档显示，现代基线不挂古湖泊轮廓（D17 ⑦，湖泊数据归 D16）。
 */
data class MapShellState(
    val region: MapRegion = MapRegion.CHINA,
    val view: MapViewMode = MapViewMode.MAP_2D,
    /** 滑条下标；[MapShellCatalog.MODERN_BASELINE] 表示回到现代基线（不挂古代图层）。 */
    val eraIndex: Int = MapShellCatalog.MODERN_BASELINE,
    val layers: Set<MapLayer> = emptySet(),
    /** 党史模式：党史卡片入口置位，挂根据地多边形 / 长征箭头 / 朱砂事件钉（数据归 D19）。 */
    val partyMode: Boolean = false,
    val placeName: String? = null,
    val campaignId: String? = null,
) {

    /** 当前地域可选视图；壳层只允许在这组位之间切换。 */
    val allowedViews: List<MapViewMode> get() = MapShellCatalog.allowedViews(region)

    /** 当前滑条目录标签；现代基线返回 null（界面回退「今」）。 */
    val eraLabel: String?
        get() = MapShellCatalog.eras(region).getOrNull(eraIndex)

    /**
     * 图层是否激活：须被打开、当前地域适用；湖泊额外要求不在现代基线。
     * 未激活的图层不进渲染 pass，界面开关面板按此态回显。
     */
    fun isLayerActive(layer: MapLayer): Boolean {
        if (layer !in layers) return false
        if (!MapShellCatalog.isApplicable(layer, region)) return false
        if (layer == MapLayer.LAKE && eraIndex == MapShellCatalog.MODERN_BASELINE) return false
        return true
    }

    companion object {
        /** 进入某地域的初始壳态：视图落 2D、图层取该地域默认集、现代基线。 */
        fun initial(region: MapRegion): MapShellState = MapShellState(
            region = region,
            view = MapViewMode.MAP_2D,
            eraIndex = MapShellCatalog.MODERN_BASELINE,
            layers = MapShellCatalog.defaultLayers(region),
        )
    }
}

/** 下标夹紧：允许基线占位 [-1]，其余落在目录区间内；越界回落到最近端。 */
private fun clampEraIndex(index: Int, region: MapRegion): Int {
    val size = MapShellCatalog.eras(region).size
    if (index == MapShellCatalog.MODERN_BASELINE) return index
    return index.coerceIn(0, (size - 1).coerceAtLeast(0))
}

/** 切换地域：视图回落为目标地域首个可选位；图层剔除不适用项，目录切换保留基线占位。 */
fun switchRegion(state: MapShellState, region: MapRegion): MapShellState {
    val views = MapShellCatalog.allowedViews(region)
    val view = if (state.view in views) state.view else views.first()
    val kept = state.layers.filter { MapShellCatalog.isApplicable(it, region) }.toSet()
    val layers = if (kept.isEmpty()) MapShellCatalog.defaultLayers(region) else kept
    return state.copy(
        region = region,
        view = view,
        eraIndex = clampEraIndex(state.eraIndex, region),
        layers = layers,
    )
}

/** 切换视图位：目标位在当前地域可选集内才生效，否则保持原位（非法请求不静默跳转）。 */
fun switchView(state: MapShellState, view: MapViewMode): MapShellState {
    if (view !in state.allowedViews) return state
    return state.copy(view = view)
}

/** 拨动朝代 / 时段滑条；下标夹紧到当前目录，基线占位合法。 */
fun setEra(state: MapShellState, index: Int): MapShellState =
    state.copy(eraIndex = clampEraIndex(index, state.region))

/** 「今」按钮：回到现代基线，不挂任何古代朝代 / 时段图层。 */
fun resetToModern(state: MapShellState): MapShellState =
    state.copy(eraIndex = MapShellCatalog.MODERN_BASELINE)

/** 开关图层：不适用图层忽略不变；适用图层在集合内翻折。 */
fun toggleLayer(state: MapShellState, layer: MapLayer): MapShellState {
    if (!MapShellCatalog.isApplicable(layer, state.region)) return state
    val next = if (layer in state.layers) state.layers - layer else state.layers + layer
    return state.copy(layers = next)
}

/** 写入聚焦目标（地名 / 战役）；入口路由装配后由壳层覆盖。 */
fun focusOn(state: MapShellState, placeName: String? = state.placeName, campaignId: String? = state.campaignId): MapShellState =
    state.copy(placeName = placeName, campaignId = campaignId)
