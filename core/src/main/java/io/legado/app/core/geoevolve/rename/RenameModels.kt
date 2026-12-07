package io.legado.app.core.geoevolve.rename

/**
 * 地名沿革映射（rename）子包纯数据模型：映射链环节、今名候选、封闭查询结论。
 *
 * 为什么单列模型件：链回溯 / 多候选排序 / 门面分件后，单测可直接构造模型断言
 * 链径与兜底留痕。本包类型 FQN 落在 `core.geoevolve.rename` 下，与
 * `core.geo.place.ancient.AncientRecord`、`core.globe.PlaceNameHistory.PlaceCandidate`
 * 隔离，互不引用。
 */

/**
 * 映射链一环：古名经中间名（可空）到今名的一条单向沿革链。
 *
 * @param ancient 古地名原文（表册键，精确匹配用）。
 * @param intermediate 沿革中间名；null 表示古名直连今名，无中间环节。
 * @param modern 考订今地名（规范化展示名）。
 * @param confidence 考订置信度，闭区间 [0,1]；越大越可信，排序主键。
 */
data class RenameLink(
    val ancient: String,
    val intermediate: String?,
    val modern: String,
    val confidence: Double,
)

/**
 * 今名候选：链末端今名 + 置信度 + 完整链径（古名 → 中间名 → 今名）。
 *
 * @param modern 今地名（规范化展示名）。
 * @param confidence 置信度，闭区间 [0,1]。
 * @param chain 沿革链径；首环为古名，末环为今名，中间名缺省时不入链。
 */
data class RenameCandidate(
    val modern: String,
    val confidence: Double,
    val chain: List<String>,
)

/**
 * 地名沿革封闭结论：唯一命中 / 一名多地对多候选 / 查无保留古名，三态互斥，禁 null 兜底。
 */
sealed interface RenameOutcome {

    /**
     * 唯一命中：[ranked] 为排序后的候选（此处仅一条），[top] 即首条，供调用方直接取。
     */
    data class Resolved(
        val ancient: String,
        val ranked: List<RenameCandidate>,
        val top: RenameCandidate,
    ) : RenameOutcome

    /**
     * 一名多地：同一古名对应多个今地候选；[ranked] 全量回交上层，本层不擅自择一。
     */
    data class Alternatives(val ancient: String, val ranked: List<RenameCandidate>) : RenameOutcome

    /**
     * 查无：表册未收录该古名；[ancient] 原样保留，[trace] 为留痕说明，
     * 上层展示回退原名，不凭空补今地。
     */
    data class Missed(val ancient: String, val trace: String) : RenameOutcome
}
