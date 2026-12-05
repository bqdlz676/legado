package io.legado.app.core.a2.rescope2

/**
 * rescope2 辅助件：左闭右开区间、三态标记、空洞与归并回执。
 *
 * 本包自声明三态，不跨包引用；与既有 text/layout/range、dirtyrange 及 compute 下的区间实现
 * 并存作对照，命名带 2 后缀区分，不判废、不删除既有件。
 *
 * 区间口径：左闭右开 [start, end)，长度 = end - start；start == end 为零长区间。
 */

/**
 * 三态标记（包内自声明）：
 * - [PLAIN] 合法非零长区间，无推定合并、无钳制、无非法。
 * - [ASSUMED] 推定态：端点相接（[a,b) 与 [b,c)）被推定并入同一覆盖段。
 * - [CLAMPED] 钳制态：存在零长区间，按空段收口剔除，不参与归并。
 * - [INVALID] 非法态：存在 end < start 的反向区间；空输入亦归此态以区分未入账。
 */
enum class Rescope2Probe2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 左闭右开区间 [start, end)。
 *
 * @param start 左端点（含）
 * @param end 右端点（不含）
 */
data class Rescope2Interval2(val start: Int, val end: Int) {

    /** 区间长度；反向区间为负长度。 */
    val length: Int get() = end - start

    /** 是否零长（start == end）。 */
    val isZero: Boolean get() = end == start

    /** 是否合法端点序（end >= start）。 */
    val isValid: Boolean get() = end >= start
}

/**
 * 覆盖空洞回执：在给定域内未被任何区间覆盖的左闭右开段。
 *
 * @param start 空洞起点（含）
 * @param end 空洞终点（不含）
 */
data class Rescope2Gap2(val start: Int, val end: Int) {
    val length: Int get() = end - start
}

/**
 * 归并与校验结果回执。
 *
 * @param merged 归并后的覆盖段（合法非零长、按起点升序、互不相交）
 * @param gaps 原始合法非零长区间两两之间未覆盖的缝（无外域口径）
 * @param invalid 端点反向的非法区间（原样留存，不归并）
 * @param zeroCount 被钳制剔除的零长区间数
 * @param assumedCount 因端点相接被推定并入前一段的区间数
 * @param mark 整份结果三态标记
 */
data class Rescope2Result2(
    val merged: List<Rescope2Interval2>,
    val gaps: List<Rescope2Gap2>,
    val invalid: List<Rescope2Interval2>,
    val zeroCount: Int,
    val assumedCount: Int,
    val mark: Rescope2Probe2,
)
