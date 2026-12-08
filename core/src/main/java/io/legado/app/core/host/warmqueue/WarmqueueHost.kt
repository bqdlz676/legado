package io.legado.app.core.host.warmqueue

/**
 * 预热队列宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机、无浮点）。
 *
 * 调度口径：
 * - 已完成条目从待预热中剔除；待预热按出现顺序去重；
 * - 生效并发上限落在 [WARMQUEUE_MIN_CONCURRENCY, WARMQUEUE_MAX_CONCURRENCY] 区间；
 * - 下一批取待预热前 N 章；剩余 = 去重后待预热数 - 本批发起数；
 * - 并发上限低于下限按非法处理，进 Failed 态；
 * - 待预热为空落 Empty 态，idle 置真。
 */
class WarmqueueHost {

    /** 当前队列只读快照（不可变，外部只读）。 */
    var state: WarmqueueState = WarmqueueState(emptyList(), emptyList(), 0, emptyList(), 0, true, "")
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: WarmqueueStage = WarmqueueStage.Empty
        private set

    /** Failed / Degraded 携带的原因；常规态为空串。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: WarmqueueMark = WarmqueueMark.PLAIN
        private set

    /** 最近一次注入的时间戳；不读系统钟。 */
    var lastNowMs: Long = 0L
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: WarmqueueStats = WarmqueueStats.Empty
        private set

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: WarmqueueEvent): WarmqueueState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is WarmqueueEvent.Dispatch -> onDispatch(event.pending, event.completed, event.concurrency, event.nowMs)
            WarmqueueEvent.Reset -> onReset()
        }
    }

    private fun onDispatch(pending: List<Int>, completed: List<Int>, concurrency: Int, nowMs: Long): WarmqueueState {
        lastNowMs = nowMs
        if (concurrency < WARMQUEUE_MIN_CONCURRENCY) {
            stage = WarmqueueStage.Failed
            reason = "并发上限非法：concurrency=$concurrency"
            lastMark = WarmqueueMark.INVALID
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            state = WarmqueueState(emptyList(), completed, concurrency, emptyList(), 0, true, reason)
            return state
        }
        val clipped = concurrency > WARMQUEUE_MAX_CONCURRENCY
        val effConcurrency = concurrency.coerceAtMost(WARMQUEUE_MAX_CONCURRENCY)
        val done = completed.toSet()
        val filtered = pending.filterNot { it in done }
        val unique = mutableListOf<Int>()
        val seen = mutableSetOf<Int>()
        for (chapter in filtered) {
            if (seen.add(chapter)) {
                unique.add(chapter)
            }
        }
        val duplicates = filtered.size - unique.size
        val batch = unique.take(effConcurrency)
        val remaining = unique.size - batch.size
        val idle = unique.isEmpty()
        reason = when {
            clipped -> "并发上限超出硬上限已截短：raw=$concurrency"
            duplicates > 0 -> "待预热含重复条目已去重：丢弃 $duplicates 条"
            else -> ""
        }
        stage = when {
            idle -> WarmqueueStage.Empty
            clipped || duplicates > 0 -> WarmqueueStage.Degraded
            else -> WarmqueueStage.Ready
        }
        lastMark = when {
            idle -> WarmqueueMark.EMPTY
            clipped -> WarmqueueMark.CLIPPED
            duplicates > 0 -> WarmqueueMark.DEDUP
            else -> WarmqueueMark.PLAIN
        }
        stats = when {
            idle -> stats.copy(
                dispatchedCount = stats.dispatchedCount + 1,
                drainedCount = stats.drainedCount + 1,
                dedupCount = stats.dedupCount + duplicates,
            )
            else -> stats.copy(
                dispatchedCount = stats.dispatchedCount + 1,
                issuedCount = stats.issuedCount + batch.size,
                clippedCount = stats.clippedCount + if (clipped) 1 else 0,
                dedupCount = stats.dedupCount + duplicates,
            )
        }
        state = WarmqueueState(
            pending = unique.toList(),
            completed = completed.toList(),
            concurrency = effConcurrency,
            batch = batch.toList(),
            remaining = remaining,
            idle = idle,
            reason = reason,
        )
        return state
    }

    private fun onReset(): WarmqueueState {
        stage = WarmqueueStage.Empty
        reason = ""
        lastMark = WarmqueueMark.PLAIN
        lastNowMs = 0L
        state = WarmqueueState(emptyList(), emptyList(), 0, emptyList(), 0, true, "")
        return state
    }
}
