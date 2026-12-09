package io.legado.app.core.host.shelfmeniscus7

import kotlin.math.round

/** 桶数量：类体属性初始化要用它，必须顶层 const（类体内 const val 非法、实例属性前向引用非法）。 */
private const val BUCKET_COUNT: Int = 6
private const val SPAN_MIN: Int = 0
private const val SPAN_MAX: Int = 20
private const val BUCKET_DIVISOR: Int = 4
private const val MAX_BUCKET_INDEX: Int = 5

/**
 * 跨距桶直方图宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * 累积口径：每次 Push 把 span 整除映射到桶下标（span / 4，0..5 共 6 桶），
 * 该桶计数 +1（永久累积、不滑动）；totalCount 为全部计数之和；
 * scoreMilli = round(10000.0 * Σ(i * count_i) / (5 * totalCount))，totalCount=0 时取 0；
 * modeBucket 取计数最大的桶，并列取下标最小者，全空取 0。
 */
class SpanBucketHistogramHost {

    private var model: SpanBucketHistogramModel = SpanBucketHistogramModel()
    private val stats: SpanBucketHistogramStats = SpanBucketHistogramStats()
    private val bucketCounts: IntArray = IntArray(BUCKET_COUNT)

    /** 对外只读快照；键序为六个桶计数、总数、众数桶、得分。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "bucket0Count" to bucketCounts[0],
        "bucket1Count" to bucketCounts[1],
        "bucket2Count" to bucketCounts[2],
        "bucket3Count" to bucketCounts[3],
        "bucket4Count" to bucketCounts[4],
        "bucket5Count" to bucketCounts[5],
        "totalCount" to totalCount(),
        "modeBucket" to modeBucket(),
        "scoreMilli" to scoreMilli(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "spanClampCount" to stats.spanClampCount,
        "successCount" to stats.successCount,
    )

    /** 当前不可变状态。 */
    fun state(): SpanBucketHistogramModel = model

    /** 投递一个事件；eventTotal 先记，Push 路径落桶，Reset 路径清桶。 */
    fun dispatch(event: SpanBucketHistogramEvent) {
        stats.eventTotal++
        when (event) {
            is SpanBucketHistogramEvent.Push -> onPush(event.span)
            SpanBucketHistogramEvent.Reset -> onReset()
        }
    }

    private fun onPush(raw: Int) {
        val clamped = raw.coerceIn(SPAN_MIN, SPAN_MAX)
        if (clamped != raw) {
            stats.spanClampCount++
        }
        // 守卫：一律按钳制后的域内值整除落桶，原始越界值绝不进桶。
        val bucket = clamped / BUCKET_DIVISOR
        bucketCounts[bucket]++
        stats.successCount++
        model = SpanBucketHistogramModel(clamped)
    }

    private fun onReset() {
        bucketCounts.fill(0)
        model = SpanBucketHistogramModel()
    }

    private fun totalCount(): Int {
        var sum = 0
        for (count in bucketCounts) {
            sum += count
        }
        return sum
    }

    private fun scoreMilli(): Int {
        val total = totalCount()
        if (total == 0) {
            return 0
        }
        var weighted = 0
        for (index in bucketCounts.indices) {
            weighted += index * bucketCounts[index]
        }
        val rawScore = 10000.0 * weighted.toDouble() /
            (MAX_BUCKET_INDEX.toDouble() * total.toDouble())
        return round(rawScore).toInt()
    }

    private fun modeBucket(): Int {
        var bestIndex = 0
        var bestCount = -1
        for (index in bucketCounts.indices) {
            // 并列只在严格更大时改写，故并列保留先遍历到的最小下标。
            if (bucketCounts[index] > bestCount) {
                bestCount = bucketCounts[index]
                bestIndex = index
            }
        }
        if (bestCount <= 0) {
            return 0
        }
        return bestIndex
    }

    companion object {
        /** 空基线宿主。 */
        val Empty = SpanBucketHistogramHost()
    }
}
