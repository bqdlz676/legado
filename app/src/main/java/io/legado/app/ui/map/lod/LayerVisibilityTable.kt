package io.legado.app.ui.map.lod

/**
 * 战术信息要素类别（MAP-LOD-01）：州界、地名、标记、路线四类。
 */
enum class MapElement {
    /** 州界 / 行政边界线。 */
    BOUNDARY,

    /** 地名 / 星官名标签。 */
    PLACE_NAME,

    /** 标记：都城光柱、关隘、事件点位等。 */
    MARKER,

    /** 路线：行军线、河道、古道等折线。 */
    ROUTE,
}

/**
 * 某一层在某一时刻的要素显隐结果（MAP-LOD-01）。
 *
 * @param visible 各要素是否可见，键为要素类别
 * @param atlasLimit 标签 atlas 张数上限，供渲染侧挂载
 * @param fallback 是否处于 LOD 计算失败的降级态
 */
data class LayerVisibility(
    val visible: Map<MapElement, Boolean>,
    val atlasLimit: Int,
    val fallback: Boolean,
)

/**
 * 四层乘四要素显隐表（MAP-LOD-01 纯 JVM 单源）。
 *
 * 表内容与下方 [TABLE] 常量同源；KDoc 在这里逐格钉死，改表必须同时改口径：
 *
 *  - 长安 CHANGAN：州界可见，地名可见，标记可见，路线可见（近景全量细节）
 *  - 中国 CHINA：州界可见，地名可见，标记可见，路线可见（版图骨架全开）
 *  - 地球 EARTH：州界隐藏，地名可见，标记隐藏，路线隐藏（只剩海陆与主要地名）
 *  - 星空 SKY：州界隐藏，地名可见，标记隐藏，路线隐藏（星官名；天体本身属天体层）
 *
 * 为什么长安与中国同表：两层都属地面战术层，差异在场景包与镜头尺度，不在要素显隐；
 * 缩到地球尺度后，州界、标记、路线失去承载对象，一并收起，只保留地名标签贯穿四层。
 *
 * kill switch：LOD 计算失败时走 [fallback]，要素全量显示，但 atlasLimit 钉死为 1，
 * 供渲染侧只挂一张标签 atlas，避免标签炸屏。
 * 纯 JVM：不引用 Android / Compose 类型，JVM 单测可直接断言。
 */
object LayerVisibilityTable {

    /** 正常态 atlas 张数上限：对齐 MAP-EXIST-01 标签 1 张 atlas 红线。 */
    const val NORMAL_ATLAS_LIMIT: Int = 1

    /** 降级态 atlas 张数上限：kill switch 同样只允许 1 张。 */
    const val FALLBACK_ATLAS_LIMIT: Int = 1

    private val TABLE: Map<MapSceneLayer, Map<MapElement, Boolean>> = mapOf(
        MapSceneLayer.CHANGAN to mapOf(
            MapElement.BOUNDARY to true,
            MapElement.PLACE_NAME to true,
            MapElement.MARKER to true,
            MapElement.ROUTE to true,
        ),
        MapSceneLayer.CHINA to mapOf(
            MapElement.BOUNDARY to true,
            MapElement.PLACE_NAME to true,
            MapElement.MARKER to true,
            MapElement.ROUTE to true,
        ),
        MapSceneLayer.EARTH to mapOf(
            MapElement.BOUNDARY to false,
            MapElement.PLACE_NAME to true,
            MapElement.MARKER to false,
            MapElement.ROUTE to false,
        ),
        MapSceneLayer.SKY to mapOf(
            MapElement.BOUNDARY to false,
            MapElement.PLACE_NAME to true,
            MapElement.MARKER to false,
            MapElement.ROUTE to false,
        ),
    )

    /** 查询某层某要素是否可见。 */
    fun visible(layer: MapSceneLayer, element: MapElement): Boolean =
        TABLE.getValue(layer).getValue(element)

    /** 查询某层的完整显隐结果（正常态）。 */
    fun lookup(layer: MapSceneLayer): LayerVisibility =
        LayerVisibility(
            visible = TABLE.getValue(layer),
            atlasLimit = NORMAL_ATLAS_LIMIT,
            fallback = false,
        )

    /**
     * kill switch：LOD 计算失败降级。
     * 要素全量可见，atlasLimit 钉死 [FALLBACK_ATLAS_LIMIT]，fallback 标记为 true。
     */
    fun fallback(): LayerVisibility = LayerVisibility(
        visible = MapElement.values().associateWith { true },
        atlasLimit = FALLBACK_ATLAS_LIMIT,
        fallback = true,
    )
}
