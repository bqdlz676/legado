package io.legado.app.core.a2.overlapx2

/**
 * overlapx2 辅助件：区间关系判定、重叠长度、连通簇与非法标注回执。
 *
 * 本包自声明三态，不跨包引用；与既有 text/layout/graph/OverlapShift、core/sky 的重叠枚举
 * 并存作对照，命名带 2 后缀区分，不判废、不删除既有件。
 *
 * 区间口径：左闭右开 [start, end)；重叠长度 = max(0, min(ea,eb) - max(sa,sb))。
 */

/**
 * 三态标记（包内自声明）：
 * - [PLAIN] 全部合法非零长，无相邻推定、无钳制、无非法。
 * - [ASSUMED] 推定态：存在端点相接的相邻对，被推定纳入同一连通簇。
 * - [CLAMPED] 钳制态：存在零长区间，按空段收口，不计真相交。
 * - [INVALID] 非法态：存在 end < start 的反向区间；空输入亦归此态。
 */
enum class OverlapX2Probe2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 两区间关系（左闭右开口径）。
 * - [DISJOINT] 相离：无重叠、端点不相接。
 * - [ADJACENT] 相邻：端点相接（ea == sb 或 eb == sa），重叠长度 0。
 * - [OVERLAP] 真相交：重叠长度 > 0，互不含纳。
 * - [CONTAINS] a 包含 b（b 严格落于 a 内）。
 * - [CONTAINED] a 被 b 包含。
 * - [EQUAL] 两端点完全相等。
 * - [INVALID] 任一端点反向，关系不可判定。
 */
enum class OverlapX2Relation2 { DISJOINT, ADJACENT, OVERLAP, CONTAINS, CONTAINED, EQUAL, INVALID }

/** 左闭右开区间 [start, end)。 */
data class OverlapX2Interval2(val start: Int, val end: Int) {
    val length: Int get() = end - start
    val isZero: Boolean get() = end == start
    val isValid: Boolean get() = end >= start
}

/**
 * 一对区间关系回执。
 *
 * @param indexA 前者在原始序列中的下标
 * @param indexB 后者在原始序列中的下标
 * @param relation 判定关系
 * @param overlapLen 重叠长度（非法 / 相邻 / 相离为 0）
 */
data class OverlapX2Pair2(
    val indexA: Int,
    val indexB: Int,
    val relation: OverlapX2Relation2,
    val overlapLen: Int,
)

/**
 * 连通簇回执：成员为原始下标，按升序排列。
 *
 * @param members 簇内区间下标
 */
data class OverlapX2Cluster2(val members: List<Int>)

/**
 * 整份分析结果回执。
 *
 * @param pairs 全部 i < j 区间对的关系回执
 * @param clusters 连通簇（相交 / 相邻 / 包含 / 相等均连通）
 * @param invalid 反向非法区间（原样留存）
 * @param zeroCount 被钳制剔除的零长区间数
 * @param adjacentCount 端点相接的相邻对数
 * @param mark 整份结果三态标记
 */
data class OverlapX2Result2(
    val pairs: List<OverlapX2Pair2>,
    val clusters: List<OverlapX2Cluster2>,
    val invalid: List<OverlapX2Interval2>,
    val zeroCount: Int,
    val adjacentCount: Int,
    val mark: OverlapX2Probe2,
)
