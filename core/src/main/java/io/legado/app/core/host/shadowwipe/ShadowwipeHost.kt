package io.legado.app.core.host.shadowwipe

/**
 * 翻页扫影状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 进度钳到 [0,1000]，带宽钳到 [0,1000]，越界计 clamped；带宽为负直接拒入。
 * - ② 阴影位置 = 进度；crossedMid = 进度严格大于中线 500。
 * - ③ 残余带宽 = 带宽 ×(1000−进度)/1000；分母恒为正，除法前无需判零。
 * - ④ Residual 增量 ≤0 被拒；收窄后带宽不得低于 0。
 * - ⑤ 扫影记录最多保留最近 4 条，超出时最早一条被挤出。
 * - ⑥ 四态 Ready / Degraded(钳制) / Empty(无记录) / Failed(时间戳非法)。
 *
 * Host 不取系统时钟、不碰平台类型；时间一律由 nowMs 入参携带。
 */
class ShadowwipeHost {

    private companion object {
        /** 进度下限（判据①）。 */
        const val PROGRESS_MIN = 0

        /** 进度上限，同时是残余带宽分母。 */
        const val PROGRESS_MAX = 1000

        /** 中线进度（判据②）。 */
        const val MID = 500

        /** 带宽下限。 */
        const val WIDTH_MIN = 0

        /** 带宽上限。 */
        const val WIDTH_MAX = 1000

        /** 历史记录保留条数（判据⑤）。 */
        const val HISTORY_MAX = 4
    }

    /** 当前扫影快照（不可变，外部只读）。 */
    var state: WipeState = WipeState(
        progress = PROGRESS_MIN,
        bandWidth = WIDTH_MIN,
        bands = emptyList(),
        crossedMid = false,
        lastMs = 0L,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: WipeStage = WipeStage.Empty
        private set

    /** Failed 携带的原因；常规态为空串，不用 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: WipeMark = WipeMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShadowwipeStats = ShadowwipeStats.Empty
        private set

    /** 当前进度。 */
    private var progress: Int = PROGRESS_MIN

    /** 当前带宽。 */
    private var bandWidth: Int = WIDTH_MIN

    /** 最近扫影记录。 */
    private var bands: List<WipeBand> = emptyList()

    /** 最近一次是否越过中线。 */
    private var crossedMid: Boolean = false

    /** 降级置位：发生过钳制即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 最近一次事件时间戳。 */
    private var lastMs: Long = 0L

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: WipeEvent): WipeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is WipeEvent.Sweep -> onSweep(event.progress, event.bandWidth, event.nowMs)
            is WipeEvent.Residual -> onResidual(event.delta, event.nowMs)
            is WipeEvent.Reset -> onReset(event.nowMs)
        }
    }

    private fun onSweep(rawProgress: Int, rawWidth: Int, nowMs: Long): WipeState {
        if (stage == WipeStage.Failed) {
            return reject()
        }
        if (nowMs < 0L) {
            fail("时间戳为负：$nowMs")
            return publish()
        }
        if (rawWidth < 0) {
            return reject()
        }
        var clamped = false
        val clampedProgress = rawProgress.coerceIn(PROGRESS_MIN, PROGRESS_MAX)
        if (clampedProgress != rawProgress) {
            clamped = true
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        val clampedWidth = rawWidth.coerceIn(WIDTH_MIN, WIDTH_MAX)
        if (clampedWidth != rawWidth) {
            clamped = true
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        progress = clampedProgress
        bandWidth = clampedWidth
        crossedMid = progress > MID
        if (crossedMid) {
            stats = stats.copy(crossedCount = stats.crossedCount + 1)
        }
        val residual = bandWidth * (PROGRESS_MAX - progress) / PROGRESS_MAX
        val band = WipeBand(
            progress = progress,
            bandWidth = bandWidth,
            position = progress,
            crossedMid = crossedMid,
            residualWidth = residual,
        )
        bands = (bands + band).takeLast(HISTORY_MAX)
        lastMs = nowMs
        lastMark = when {
            clamped -> WipeMark.CLAMPED
            crossedMid -> WipeMark.CROSSED
            else -> WipeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onResidual(delta: Int, nowMs: Long): WipeState {
        if (stage == WipeStage.Failed) {
            return reject()
        }
        if (nowMs < 0L) {
            fail("时间戳为负：$nowMs")
            return publish()
        }
        if (delta <= 0 || bands.isEmpty()) {
            return reject()
        }
        bandWidth = (bandWidth - delta).coerceAtLeast(WIDTH_MIN)
        val residual = bandWidth * (PROGRESS_MAX - progress) / PROGRESS_MAX
        val latest = WipeBand(
            progress = progress,
            bandWidth = bandWidth,
            position = progress,
            crossedMid = crossedMid,
            residualWidth = residual,
        )
        bands = bands.dropLast(1) + latest
        lastMs = nowMs
        lastMark = WipeMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(nowMs: Long): WipeState {
        if (nowMs < 0L) {
            fail("时间戳为负：$nowMs")
            return publish()
        }
        progress = PROGRESS_MIN
        bandWidth = WIDTH_MIN
        bands = emptyList()
        crossedMid = false
        degraded = false
        stage = WipeStage.Empty
        reason = ""
        lastMark = WipeMark.PLAIN
        lastMs = nowMs
        stats = stats.copy(successCount = stats.successCount + 1)
        return publish()
    }

    private fun refreshStage() {
        if (stage == WipeStage.Failed) {
            return
        }
        stage = when {
            bands.isEmpty() -> WipeStage.Empty
            degraded -> WipeStage.Degraded
            else -> WipeStage.Ready
        }
    }

    private fun reject(): WipeState {
        lastMark = WipeMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = WipeStage.Failed
        lastMark = WipeMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun publish(): WipeState {
        val next = WipeState(
            progress = progress,
            bandWidth = bandWidth,
            bands = bands,
            crossedMid = crossedMid,
            lastMs = lastMs,
        )
        state = next
        return next
    }
}
