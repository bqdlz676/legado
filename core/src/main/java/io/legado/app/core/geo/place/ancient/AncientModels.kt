package io.legado.app.core.geo.place.ancient

/**
 * 古地名今地映射（ancient）子包纯数据模型：候选、记录与封闭查询结论。
 *
 * 为什么单列模型件：候选排序 / 表册装配 / 门面分件后，单测可直接构造模型断言
 * 置信度序与兜底留痕。本包类型 FQN 落在 `core.geo.place.ancient` 下，与既有
 * `core.data.parse.AncientCoords.AncientPlace`、`core.globe.PlaceNameHistory.PlaceCandidate` 隔离。
 */

/**
 * 一条今地候选：古名对应的今名 + 考订置信度 + 口径注记。
 *
 * @param modernName 今地名（规范化展示名）。
 * @param confidence 置信度，闭区间 [0, 1]；越大越可信，排序主键。
 * @param note 考订口径 / 辖区范围注记，便于回源核对。
 */
data class AncientCandidate(
    val modernName: String,
    val confidence: Double,
    val note: String,
)

/**
 * 古名映射记录：一个古名对应一组今地候选（一名多地）。
 *
 * @param ancientName 古地名原文（表册键，精确匹配用）。
 * @param candidates 今地候选列表；解析层按置信度降序重排后返回。
 */
data class AncientRecord(
    val ancientName: String,
    val candidates: List<AncientCandidate>,
)

/**
 * 古地名封闭查询结论：命中出排序候选 / 查无保留原样，两态互斥，禁 null 兜底。
 */
sealed interface AncientResult {

    /**
     * 命中：[record] 为原始记录快照，[ranked] 为按置信度降序（平局按今名升序）排列的候选，
     * [top] 即 ranked 首条，供调用方直接取最可信今地。
     */
    data class Found(
        val record: AncientRecord,
        val ranked: List<AncientCandidate>,
        val top: AncientCandidate,
    ) : AncientResult

    /**
     * 查无：表册未收录该古名；[ancientName] 原样保留，[trace] 为留痕说明，
     * 上层展示时回退显示原名，不凭空补今地。
     */
    data class Missed(val ancientName: String, val trace: String) : AncientResult
}
