package io.legado.app.core.text.layout.hitarea

/**
 * 热区一趟使用的计数回放：目标数、各状态次数、重叠对数、平均热区面积、最大扩张倍数。
 *
 * 〔口径〕只计数不裁决；快照与喂入序列逐项对账，验收层可独立复算核对。
 * 计数器由调用方喂值：纯算法件自身不持有统计句柄，保持内核可纯 JVM 复用。
 */
class HitStats {

    private var targetCount: Int = 0
    private var invalidCount: Int = 0
    private var disabledCount: Int = 0
    private var cappedCount: Int = 0
    private var alreadyCount: Int = 0
    private var clippedCount: Int = 0
    private var vanishedCount: Int = 0
    private var singleCount: Int = 0
    private var smallerCount: Int = 0
    private var missCount: Int = 0

    /** 最终保留（未丢弃）的热区矩形，供重叠对与平均面积复算。 */
    private val retained: MutableList<HitRect> = mutableListOf()
    private var areaSum: Float = 0f
    private var maxExpansionRatio: Float = 0f

    /** 累加进入本趟流程的目标总数。 */
    fun recordTarget(target: Target) {
        targetCount += 1
    }

    /** 回放扩张结果：按状态计数，并记实际扩张倍数峰值。 */
    fun recordExpand(result: Expand.Result) {
        when (result.status) {
            HitStatus.INVALID -> invalidCount += 1
            HitStatus.DISABLED -> disabledCount += 1
            HitStatus.CAPPED -> cappedCount += 1
            HitStatus.ALREADY -> alreadyCount += 1
            else -> Unit
        }
        if (result.ratio > maxExpansionRatio) {
            maxExpansionRatio = result.ratio
        }
    }

    /** 回放收束结果：CLIPPED / VANISHED 计数；VALID 不另计。 */
    fun recordClamp(result: Clamp.Result) {
        when (result.status) {
            HitStatus.CLIPPED -> clippedCount += 1
            HitStatus.VANISHED -> vanishedCount += 1
            else -> Unit
        }
    }

    /** 登记一条最终保留的热区；VANISHED 不得调用本方法。 */
    fun retain(rect: HitRect) {
        retained.add(rect)
        areaSum += rect.area
    }

    /** 回放仲裁结果：SINGLE / SMALLER / MISS 计数。 */
    fun recordArbitration(result: Arbitrate.Result) {
        when (result.status) {
            HitStatus.SINGLE -> singleCount += 1
            HitStatus.SMALLER -> smallerCount += 1
            HitStatus.MISS -> missCount += 1
            else -> Unit
        }
    }

    /** 取当前计数快照；返回值与内部计数脱钩，后续累加不回改快照。 */
    fun snapshot(): Snapshot = Snapshot(
        targetCount = targetCount,
        invalidCount = invalidCount,
        disabledCount = disabledCount,
        cappedCount = cappedCount,
        alreadyCount = alreadyCount,
        clippedCount = clippedCount,
        vanishedCount = vanishedCount,
        singleCount = singleCount,
        smallerCount = smallerCount,
        missCount = missCount,
        overlapPairs = countOverlapPairs(),
        averageArea = if (retained.isEmpty()) 0f else areaSum / retained.size,
        maxExpansionRatio = maxExpansionRatio,
    )

    /** 两两统计正面积重叠对；O(n²)，单页热区数量级为百级，不构成热点。 */
    private fun countOverlapPairs(): Int {
        var pairs = 0
        for (i in retained.indices) {
            for (j in i + 1 until retained.size) {
                if (retained[i].intersects(retained[j])) {
                    pairs += 1
                }
            }
        }
        return pairs
    }

    /** 计数快照：十三口径与喂入序列一一对应。 */
    data class Snapshot(
        val targetCount: Int,
        val invalidCount: Int,
        val disabledCount: Int,
        val cappedCount: Int,
        val alreadyCount: Int,
        val clippedCount: Int,
        val vanishedCount: Int,
        val singleCount: Int,
        val smallerCount: Int,
        val missCount: Int,
        val overlapPairs: Int,
        val averageArea: Float,
        val maxExpansionRatio: Float,
    )
}
