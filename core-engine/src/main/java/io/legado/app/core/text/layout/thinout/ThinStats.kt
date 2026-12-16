package io.legado.app.core.text.layout.thinout

import kotlin.math.hypot

/**
 * 抽稀链路运行统计：输入 / 输出条数、各阶段标记次数、被合并要素数、最大桶内要素数、
 * 存活要素平均最近邻间距。
 *
 * 〔记账口径〕计数与实现分离：分桶、打分、淘汰各自出结果，集中由本件收口，避免各模块
 * 自报口径漂移；对外只暴露只读快照，回执不得就地改计数。空输入给全零，不抛空指针。
 */
class ThinStats {

    private var _inputCount = 0
    private var _outputCount = 0
    private var _invalidCount = 0
    private var _clampedCount = 0
    private var _empty = false
    private var _outOfGridCount = 0
    private var _keptMinCount = 0
    private var _filledCount = 0
    private var _mergedGroupCount = 0
    private var _absorbedCount = 0
    private var _capRaisedCount = 0
    private var _maxBucketSize = 0
    private var _avgSpacing = 0.0

    /** 记原始输入：同时核 invalid / clamped 标记与空输入。 */
    fun recordInput(features: List<Feature>) {
        _inputCount = features.size
        _invalidCount = features.count { it.invalid }
        _clampedCount = features.count { it.clamped }
        _empty = features.isEmpty()
    }

    /** 记分桶结果：网格越界条数、最大桶内要素数；空桶态并入 [_empty]。 */
    fun recordBuckets(buckets: BucketResult) {
        _empty = _empty || buckets.empty
        _outOfGridCount = buckets.outOfGridCount
        _maxBucketSize = buckets.cells.maxOfOrNull { it.features.size } ?: 0
    }

    /** 记抽稀结果：存活条数、各标记次数、被合并要素数、容量抬升次数、平均间距。 */
    fun recordSelect(result: SelectResult) {
        _outputCount = result.kept.size
        _keptMinCount = result.keptMinCount
        _filledCount = result.filledCount
        _mergedGroupCount = result.mergedGroupCount
        _absorbedCount = result.mergedCount
        _capRaisedCount = if (result.capRaised) 1 else 0
        _avgSpacing = averageNearestSpacing(result.kept)
    }

    /** 只读快照，供回执 / 调试导出，各口径逐项对齐本类计数。 */
    fun snapshot(): ThinStatsSnapshot =
        ThinStatsSnapshot(
            inputCount = _inputCount,
            outputCount = _outputCount,
            invalidCount = _invalidCount,
            clampedCount = _clampedCount,
            empty = _empty,
            outOfGridCount = _outOfGridCount,
            keptMinCount = _keptMinCount,
            filledCount = _filledCount,
            mergedGroupCount = _mergedGroupCount,
            absorbedCount = _absorbedCount,
            capRaisedCount = _capRaisedCount,
            maxBucketSize = _maxBucketSize,
            avgSpacing = _avgSpacing,
        )

    /** 平均最近邻间距：每条存活要素到其余存活要素的最短距离取均值；0 / 1 条记 0。 */
    private fun averageNearestSpacing(kept: List<SelectedFeature>): Double {
        if (kept.size <= 1) return 0.0
        var total = 0.0
        for (i in kept.indices) {
            var nearest = Double.POSITIVE_INFINITY
            val a = kept[i].feature
            for (j in kept.indices) {
                if (i == j) continue
                val b = kept[j].feature
                val distance = hypot(a.x - b.x, a.y - b.y)
                if (distance < nearest) nearest = distance
            }
            total += nearest
        }
        return total / kept.size
    }
}

/**
 * 只读统计快照：口径与 [ThinStats] 一一对应。
 *
 * @property inputCount 原始输入条数。
 * @property outputCount 最终存活条数。
 * @property invalidCount 坐标非有限被判非法的条数。
 * @property clampedCount priority 越界被钳制的条数。
 * @property empty 输入为空（或有效要素全空）。
 * @property outOfGridCount 坐标越网格边界被钳到边缘桶的条数。
 * @property keptMinCount 核心保留条数。
 * @property filledCount 分数补足条数。
 * @property mergedGroupCount 发生过合并的存活者组数。
 * @property absorbedCount 被合并淘汰的要素总数。
 * @property capRaisedCount 容量被抬升的调用次数（0 / 1）。
 * @property maxBucketSize 最大桶内要素数。
 * @property avgSpacing 存活要素平均最近邻间距（px）。
 */
data class ThinStatsSnapshot(
    val inputCount: Int,
    val outputCount: Int,
    val invalidCount: Int,
    val clampedCount: Int,
    val empty: Boolean,
    val outOfGridCount: Int,
    val keptMinCount: Int,
    val filledCount: Int,
    val mergedGroupCount: Int,
    val absorbedCount: Int,
    val capRaisedCount: Int,
    val maxBucketSize: Int,
    val avgSpacing: Double,
)
