package io.legado.app.ui.map.lod

/**
 * MAP-LOD-01 · 四级缩放场景分层与标签 LOD 规则表（纯 JVM，平台无关）。
 *
 * 〔四级〕长安（城坊近景）→ 中国（疆域中景）→ 地球（全球远景）→ 星空（天球最远）；
 * 每级独立显隐一组图层，统一缩放尺度；标签按级收紧密度，避免炸屏重叠。
 *
 * 〔兜底 kill switch〕LOD 计算失败（未知档位 / 规则缺项）时全量显示，但标签仍限 1 张 atlas，
 * 与规格「LOD 计算失败全量显示但限 1 张 atlas」对齐。
 */
enum class MapTier(val label: String) {
    /** 长安：城坊近景，最近一级。 */
    CHANGAN("长安"),

    /** 中国：疆域中景。 */
    CHINA("中国"),

    /** 地球：全球远景。 */
    GLOBE("地球"),

    /** 星空：天球，最远一级。 */
    SKY("星空"),
}

/** 可分层显隐的地图图层。 */
enum class MapLayer {
    /** 州 / 县界。 */
    BOUNDARY,

    /** 都城光针。 */
    CAPITAL,

    /** 郡邑城标。 */
    COUNTY,

    /** 关隘 / 渡口脉冲点。 */
    PASS,

    /** 主地名标签。 */
    MAJOR_LABEL,

    /** 次要地名标签。 */
    MINOR_LABEL,

    /** 行军 / 路线。 */
    ROUTE,

    /** 河流。 */
    RIVER,

    /** 事件 / 标记点。 */
    MARKER,
}

/** 标签密度档。 */
enum class LabelDensity {
    /** 主 + 次标签全显。 */
    ALL,

    /** 仅主地名标签。 */
    MAJOR_ONLY,

    /** 不显示地名标签（星空层）。 */
    NONE,
}

object MapLodTable {

    /** 各层在四级下的显隐表；顺序即 [MapTier] 声明顺序。 */
    private val visibility: Map<MapTier, Set<MapLayer>> = mapOf(
        MapTier.CHANGAN to setOf(
            MapLayer.BOUNDARY, MapLayer.CAPITAL, MapLayer.COUNTY, MapLayer.PASS,
            MapLayer.MAJOR_LABEL, MapLayer.MINOR_LABEL, MapLayer.ROUTE, MapLayer.RIVER, MapLayer.MARKER,
        ),
        MapTier.CHINA to setOf(
            MapLayer.BOUNDARY, MapLayer.CAPITAL, MapLayer.COUNTY, MapLayer.PASS,
            MapLayer.MAJOR_LABEL, MapLayer.ROUTE, MapLayer.RIVER, MapLayer.MARKER,
        ),
        MapTier.GLOBE to setOf(
            MapLayer.CAPITAL, MapLayer.MAJOR_LABEL, MapLayer.ROUTE, MapLayer.RIVER, MapLayer.MARKER,
        ),
        MapTier.SKY to setOf(MapLayer.MARKER),
    )

    /** 各级标签密度。 */
    private val labelDensity: Map<MapTier, LabelDensity> = mapOf(
        MapTier.CHANGAN to LabelDensity.ALL,
        MapTier.CHINA to LabelDensity.MAJOR_ONLY,
        MapTier.GLOBE to LabelDensity.MAJOR_ONLY,
        MapTier.SKY to LabelDensity.NONE,
    )

    /** 该级可见图层集合；未知 tier 走兜底全量（见 [fallbackAllVisible]）。 */
    fun visibleLayers(tier: MapTier): Set<MapLayer> =
        visibility[tier] ?: fallbackAllVisible()

    /** 单图层在某级是否可见。 */
    fun layerVisible(layer: MapLayer, tier: MapTier): Boolean = layer in visibleLayers(tier)

    /** 该级标签密度；未知 tier 回落 MAJOR_ONLY（不露全部次标签炸屏）。 */
    fun labelDensity(tier: MapTier): LabelDensity =
        labelDensity[tier] ?: LabelDensity.MAJOR_ONLY

    /** 次要标签在该级是否允许出现。 */
    fun minorLabelsVisible(tier: MapTier): Boolean = labelDensity(tier) == LabelDensity.ALL

    /**
     * LOD 计算失败兜底：全图层显示；标签 atlas 仍限 1 张（口径由渲染层按 [ATLAS_LIMIT] 收口）。
     */
    fun fallbackAllVisible(): Set<MapLayer> = MapLayer.entries.toSet()

    /** 兜底 / 正常口径下标签 atlas 张数上限：恒 1。 */
    const val ATLAS_LIMIT: Int = 1
}
