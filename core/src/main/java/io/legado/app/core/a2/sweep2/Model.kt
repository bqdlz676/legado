package io.legado.app.core.a2.sweep2

/**
 * sweep2 扫描线内核辅助件：事件点、峰值记录、着色结果与整份回执。
 *
 * 本包自声明三态，不跨包引用；与既有 text/layout/columnsweep、stats/EffectiveReadingAttributor
 * 下的扫描实现并存作对照，命名带 2 后缀区分，不判废、不删除既有件。
 *
 * 区间口径：左闭右开 [start, end)；同一点先处理 END（出）再处理 START（入），相接区间不重复计数。
 */

/**
 * 三态标记（包内自声明）：
 * - [PLAIN] 全部合法非零长，峰值唯一时刻、无钳制、无非法。
 * - [ASSUMED] 推定态：峰值在多个时刻并列达到，回执取最早时刻为代表。
 * - [CLAMPED] 钳制态：存在零长区间，按空段收口，不进入并发计数。
 * - [INVALID] 非法态：存在 end < start 的反向区间；空输入亦归此态。
 */
enum class Sweep2Probe2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/** 事件类型：START 区间进入（+1），END 区间离开（-1）。 */
enum class Sweep2EventKind2 { END, START }

/** 左闭右开区间 [start, end)。 */
data class Sweep2Interval2(val start: Int, val end: Int) {
    val length: Int get() = end - start
    val isZero: Boolean get() = end == start
    val isValid: Boolean get() = end >= start
}

/**
 * 扫描线事件。
 *
 * @param point 事件点坐标
 * @param kind 进入 / 离开
 * @param intervalIndex 来源区间在原始序列中的下标
 */
data class Sweep2Event2(
    val point: Int,
    val kind: Sweep2EventKind2,
    val intervalIndex: Int,
)

/**
 * 峰值记录：最大并发深度与达到该深度的时刻集合（升序）。
 *
 * @param depth 峰值并发数
 * @param atPoints 达到峰值的全部事件点（升序；并列时最早者在首位）
 */
data class Sweep2Peak2(val depth: Int, val atPoints: List<Int>)

/**
 * 区间着色结果：贪心分配的颜色（按原区间下标）与最少颜色数。
 *
 * @param colors 每个原区间分配到的颜色编号（从 1 起）
 * @param minColors 最少颜色数（等于最大并发深度）
 */
data class Sweep2Color2(val colors: List<Int>, val minColors: Int)

/**
 * 整份扫描结果回执。
 *
 * @param events 排序去重后的事件序列
 * @param distinctPoints 排序去重后的事件点升序列表
 * @param peak 并发峰值记录
 * @param coloring 贪心着色结果
 * @param zeroCount 被钳制剔除的零长区间数
 * @param invalid 反向非法区间（原样留存）
 * @param mark 整份结果三态标记
 */
data class Sweep2Result2(
    val events: List<Sweep2Event2>,
    val distinctPoints: List<Int>,
    val peak: Sweep2Peak2,
    val coloring: Sweep2Color2,
    val zeroCount: Int,
    val invalid: List<Sweep2Interval2>,
    val mark: Sweep2Probe2,
)
