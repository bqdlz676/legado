package io.legado.app.core.importer.queue

/**
 * 导入计数统计（可相加的计数 monoid）。
 *
 * 结合律：`(a merge b) merge c` 与 `a merge (b merge c)` 逐位分量相加结果相同——
 * 计数只做加法、不保留顺序语义，因此大批次可以任意分片统计、再逐层合并，合并顺序
 * 不影响终值。零值 [ZERO] 与任何统计 merge 都等于对方。
 *
 * @param enqueued 已入队数。
 * @param done 完成数。
 * @param failed 失败数。
 * @param skipped 跳过数。
 */
data class ImportStats(
    val enqueued: Int = 0,
    val done: Int = 0,
    val failed: Int = 0,
    val skipped: Int = 0,
) {

    /** 计数口径枚举：与四个分量一一对应，避免调用方传错位置。 */
    enum class Metric { Enqueued, Done, Failed, Skipped }

    /** 对应计数 +1，返回新实例（不可变，不就地改写）。 */
    fun bump(metric: Metric): ImportStats = when (metric) {
        Metric.Enqueued -> copy(enqueued = enqueued + 1)
        Metric.Done -> copy(done = done + 1)
        Metric.Failed -> copy(failed = failed + 1)
        Metric.Skipped -> copy(skipped = skipped + 1)
    }

    /** 快照：复制一份当前计数，供接线层留存历史时点。 */
    fun snapshot(): ImportStats = copy()

    /** 合并两份统计：分量逐位相加（结合律见类 KDoc）。 */
    fun merge(other: ImportStats): ImportStats = ImportStats(
        enqueued = enqueued + other.enqueued,
        done = done + other.done,
        failed = failed + other.failed,
        skipped = skipped + other.skipped,
    )

    companion object {
        /** 计数零值：与任何统计 merge 都等于对方。 */
        val ZERO: ImportStats = ImportStats()
    }
}
