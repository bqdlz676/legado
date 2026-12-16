package io.legado.app.core.text.layout.prefetch

/**
 * 取消裁决只读回执。
 *
 * @property cancelled 被取消的未开始任务键；保留集合内的未开始任务不取消。
 * @property startedKept 已开始且未被取消的任务数；已开始任务一律保留，不进取消清单。
 */
data class CancelResult(
    val cancelled: List<PrefetchKey>,
    val startedKept: Int,
)

/**
 * 排队任务取消裁决：只收未开始且不在保留集合内的任务，已开始的一律不动。
 *
 * 为什么分两态：已开始的取页中途打断会留下半成品页缓存；未开始的取消成本为零。快速滑动时
 * 方向反转，旧方向的排队任务若不清会在队列里堆积，吃满预取名额；保留集合由上层指定
 * （如当前页即将续取的邻居），空集合表示没有需要保下的未开始任务。
 */
object CancelQueue {

    /**
     * 裁决可取消任务。
     *
     * @param queued 尚未开始的排队任务键。
     * @param started 已开始任务键；不计入取消清单，只计数保留。
     * @param keepKeys 需保下的未开始任务；空集合表示全部未开始均可取消。
     */
    fun cancel(
        queued: List<PrefetchKey>,
        started: Set<PrefetchKey>,
        keepKeys: Set<PrefetchKey>,
    ): CancelResult {
        val cancelled = queued
            .distinctBy { it.stableString() }
            .filterNot { it.invalid }
            .filterNot { keepKeys.contains(it) }

        return CancelResult(
            cancelled = cancelled,
            startedKept = started.size,
        )
    }
}
