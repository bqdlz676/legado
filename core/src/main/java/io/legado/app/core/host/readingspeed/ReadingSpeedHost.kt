package io.legado.app.core.host.readingspeed

import io.legado.app.core.host.readingspeed.CPM_FACTOR
import io.legado.app.core.host.readingspeed.DEFAULT_WINDOW_MS
import io.legado.app.core.host.readingspeed.MAX_SAMPLES
import io.legado.app.core.host.readingspeed.ReadingSpeedEvent
import io.legado.app.core.host.readingspeed.ReadingSpeedMark
import io.legado.app.core.host.readingspeed.ReadingSpeedStage
import io.legado.app.core.host.readingspeed.ReadingSpeedStats
import io.legado.app.core.host.readingspeed.SpeedSample
import io.legado.app.core.host.readingspeed.SpeedState

/**
 * 阅读速度状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 只保留窗口内样本，窗口外剔除计 pruned（判据①）；
 * - chars ≤ 0 的样本丢弃计 dropped（判据②）；
 * - 速率 = 窗口内总字数 × 60_000 / 实际跨度 ms，跨度 0 取 0 计 zeroSpan（判据③）；
 * - 时间回退样本被拒计 rejected（判据④）；
 * - 样本超 [MAX_SAMPLES] 条丢最旧计 trimmed（判据⑤）；
 * - 宿主四态 Ready / Degraded / Empty / Failed（判据⑥）。
 *
 * 边界兜底：负时间戳进 Failed；窗口长度非正被拒；重算事件不新增样本；
 * 累计统计在 Reset 后不清零。
 */
class ReadingSpeedHost {

    /** 当前状态快照（不可变，外部只读）。 */
    var state: SpeedState = SpeedState.Empty
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingSpeedStage = ReadingSpeedStage.Empty
        private set

    /** Failed / Degraded 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingSpeedMark = ReadingSpeedMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingSpeedStats = ReadingSpeedStats.Empty
        private set

    private val samples: MutableList<SpeedSample> = mutableListOf()
    private var windowMs: Long = DEFAULT_WINDOW_MS
    private var lastCpm: Int = 0
    private var lastAtMs: Long? = null

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingSpeedEvent): SpeedState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        lastMark = ReadingSpeedMark.PLAIN
        val result = when (event) {
            is ReadingSpeedEvent.Sample -> onSample(event.atMs, event.chars)
            is ReadingSpeedEvent.SetWindow -> onSetWindow(event.ms)
            ReadingSpeedEvent.Reset -> onReset()
            is ReadingSpeedEvent.ComputeNow -> onComputeNow(event.atMs)
        }
        // 根因修复：dispatch 计算出快照后必须回写 state，否则外部读 h.state 永远是初值（.state.* 断言全红）。
        state = result
        return result
    }

    private fun onSample(atMs: Long, chars: Int): SpeedState {
        if (atMs < 0L) {
            stage = ReadingSpeedStage.Failed
            reason = "时间戳为负：$atMs"
            lastMark = ReadingSpeedMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return snapshot()
        }
        val prev = lastAtMs
        if (prev != null && atMs < prev) {
            lastMark = ReadingSpeedMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return snapshot()
        }
        if (chars <= 0) {
            lastMark = ReadingSpeedMark.DROPPED
            stats = stats.copy(droppedCount = stats.droppedCount + 1)
            return snapshot()
        }
        samples.add(SpeedSample(atMs = atMs, chars = chars))
        prune(atMs)
        trim()
        recompute(atMs)
        lastAtMs = atMs
        stats = stats.copy(successCount = stats.successCount + 1)
        stage = deriveStage()
        return snapshot()
    }

    private fun onSetWindow(ms: Long): SpeedState {
        if (ms <= 0L) {
            lastMark = ReadingSpeedMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return snapshot()
        }
        windowMs = ms
        val prev = lastAtMs
        if (prev != null) {
            prune(prev)
            recompute(prev)
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        stage = deriveStage()
        return snapshot()
    }

    private fun onReset(): SpeedState {
        samples.clear()
        windowMs = DEFAULT_WINDOW_MS
        lastCpm = 0
        lastAtMs = null
        stats = stats.copy(successCount = stats.successCount + 1)
        stage = deriveStage()
        return snapshot()
    }

    private fun onComputeNow(atMs: Long): SpeedState {
        prune(atMs)
        recompute(atMs)
        stats = stats.copy(successCount = stats.successCount + 1)
        stage = deriveStage()
        return snapshot()
    }

    /** 剔除早于窗口基准的样本；窗口边界 inclusive（nowMs - atMs ≤ windowMs 保留）。 */
    private fun prune(nowMs: Long) {
        val keep = mutableListOf<SpeedSample>()
        var pruned = 0
        for (sample in samples) {
            if (nowMs - sample.atMs <= windowMs) {
                keep.add(sample)
            } else {
                pruned += 1
            }
        }
        if (pruned > 0) {
            samples.clear()
            samples.addAll(keep)
            stats = stats.copy(prunedCount = stats.prunedCount + pruned)
        }
    }

    /** 超上限丢最旧；每丢一条计 trimmed。 */
    private fun trim() {
        while (samples.size > MAX_SAMPLES) {
            samples.removeAt(0)
            stats = stats.copy(trimmedCount = stats.trimmedCount + 1)
        }
    }

    /** 按保留样本算速率；跨度为 0 取 0 计 zeroSpan。 */
    private fun recompute(nowMs: Long) {
        if (samples.isEmpty()) {
            lastCpm = 0
            return
        }
        val totalChars = samples.sumOf { it.chars.toLong() }
        val minMs = samples.minOf { it.atMs }
        val maxMs = samples.maxOf { it.atMs }
        val span = maxMs - minMs
        if (span <= 0L) {
            lastCpm = 0
            stats = stats.copy(zeroSpanCount = stats.zeroSpanCount + 1)
            return
        }
        lastCpm = (totalChars * CPM_FACTOR / span).toInt()
    }

    private fun deriveStage(): ReadingSpeedStage {
        if (stage == ReadingSpeedStage.Failed) {
            return ReadingSpeedStage.Failed
        }
        if (samples.isEmpty()) {
            return ReadingSpeedStage.Empty
        }
        if (stats.prunedCount > 0 || stats.droppedCount > 0 ||
            stats.zeroSpanCount > 0 || stats.trimmedCount > 0
        ) {
            return ReadingSpeedStage.Degraded
        }
        return ReadingSpeedStage.Ready
    }

    private fun snapshot(): SpeedState = SpeedState(
        samples = samples.toList(),
        windowMs = windowMs,
        lastCpm = lastCpm,
    )
}
