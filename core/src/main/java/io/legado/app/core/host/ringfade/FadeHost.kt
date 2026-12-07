package io.legado.app.core.host.ringfade

/**
 * 同心环压印 · 压深递减状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（主题：环序与压深 → 各环压深线性递减整数、末环是否不足、有效环数）：
 * - 递减步长 step = 首环压深 / 环数（整除，先判环数非零）；第 i 环压深 = 首压深 - i × step，负值钳到 0；
 * - 末环压深 < 2 判定不足；有效环数 = 压深 ≥ 2 的环数；
 * - 四态：Ready / Degraded / Empty / Failed；Reset 清空结果。
 */
class FadeHost {

    /** 当前压深快照（不可变，外部只读）。 */
    var state: FadeSnapshot = FadeSnapshot(0, 0, emptyList(), 0, false, 0)
        private set

    /** 宿主显式状态。 */
    var stage: FadeStage = FadeStage.Empty
        private set

    /** Failed 携带的原因；常规态为空字符串哨兵，不做 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FadeMark = FadeMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: FadeStats = FadeStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: FadeEvent): FadeSnapshot {
        stats = stats.copy(eventTotal = stats.eventTotal + 1, lastMs = stampOf(event))
        when (event) {
            is FadeEvent.Cast -> onCast(event.startDepth, event.ringCount, event.nowMs)
            is FadeEvent.Invalid -> onInvalid(event.reason, event.nowMs)
            FadeEvent.Reset -> onReset()
        }
        return state
    }

    private fun stampOf(event: FadeEvent): Long = when (event) {
        is FadeEvent.Cast -> event.nowMs
        is FadeEvent.Invalid -> event.nowMs
        FadeEvent.Reset -> 0L
    }

    private fun onCast(startDepth: Int, ringCount: Int, nowMs: Long) {
        if (startDepth < 0 || ringCount < 0) {
            stage = FadeStage.Failed
            reason = "startDepth 与 ringCount 不可为负"
            lastMark = FadeMark.INVALID
            publish(startDepth, ringCount, emptyList(), 0, false, 0)
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            return
        }
        if (startDepth == 0 || ringCount == 0) {
            stage = FadeStage.Empty
            reason = ""
            lastMark = FadeMark.EMPTY
            publish(startDepth, ringCount, emptyList(), 0, false, 0)
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            return
        }
        val step = startDepth / ringCount
        val depths = ArrayList<Int>(ringCount)
        for (index in 0 until ringCount) {
            val raw = startDepth - index * step
            depths.add(if (raw < 0) 0 else raw)
        }
        val lastDepth = depths[ringCount - 1]
        val lastInsufficient = lastDepth < 2
        val validRingCount = depths.count { it >= 2 }
        val degraded = lastInsufficient || validRingCount < ringCount || ringCount == 1
        stage = if (degraded) FadeStage.Degraded else FadeStage.Ready
        lastMark = when {
            degraded && lastInsufficient -> FadeMark.THIN
            degraded -> FadeMark.DEGRADED
            else -> FadeMark.PLAIN
        }
        reason = ""
        publish(startDepth, ringCount, depths, lastDepth, lastInsufficient, validRingCount)
        stats = stats.copy(
            castCount = stats.castCount + 1,
            thinCount = stats.thinCount + if (lastInsufficient) 1 else 0,
            degradedCount = stats.degradedCount + if (degraded) 1 else 0,
            depthSum = stats.depthSum + startDepth,
            ringSum = stats.ringSum + ringCount,
        )
    }

    private fun onInvalid(reason: String, nowMs: Long) {
        stage = FadeStage.Failed
        this.reason = reason
        lastMark = FadeMark.INVALID
        publish(0, 0, emptyList(), 0, false, 0)
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun onReset() {
        stage = FadeStage.Empty
        reason = ""
        lastMark = FadeMark.EMPTY
        publish(0, 0, emptyList(), 0, false, 0)
    }

    private fun publish(
        startDepth: Int,
        ringCount: Int,
        depths: List<Int>,
        lastDepth: Int,
        lastInsufficient: Boolean,
        validRingCount: Int,
    ) {
        state = FadeSnapshot(
            startDepth = startDepth,
            ringCount = ringCount,
            depths = depths,
            lastDepth = lastDepth,
            lastInsufficient = lastInsufficient,
            validRingCount = validRingCount,
        )
    }
}
