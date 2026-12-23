package io.legado.app.core.host.creasefade

/**
 * 折痕消退状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：progress 0–1000、ageMs ≥0，越界落 Failed；可见度 = 剩余年龄比例 × (1000 - progress)，
 * 整数运算且除法前判零；年龄超过总周期夹紧到零并记 Degraded；已消失下次复检为 0，
 * 未消失复检间隔不低于最小毫秒数。
 */
class CreasefadeHost {

    /** 当前取样结果（不可变，外部只读）。 */
    var state: FadeResult = FadeResult(visibility = 0, gone = true, nextCheckMs = 0L, sampledAtMs = 0L)
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: FadeStage = FadeStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FadeMark = FadeMark.PLAIN
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: CreasefadeStats = CreasefadeStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: FadeEvent): FadeResult {
        stats = stats.copy(sampleTotal = stats.sampleTotal + 1)
        return when (event) {
            is FadeEvent.Sample -> onSample(event)
            FadeEvent.Reset -> onReset()
        }
    }

    private fun onSample(e: FadeEvent.Sample): FadeResult {
        if (e.progress < 0 || e.progress > VIS_MAX || e.ageMs < 0L) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = FadeMark.INVALID
            lastHint = "invalid-fade-input"
            reasonCode = CODE_INVALID_INPUT
            stage = FadeStage.Failed
            return state
        }
        val base = VIS_MAX - e.progress
        val remaining = TOTAL_AGE_MS - e.ageMs
        if (remaining <= 0L) {
            state = FadeResult(visibility = 0, gone = true, nextCheckMs = 0L, sampledAtMs = e.nowMs)
            configured = true
            reasonCode = 0
            stats = stats.copy(expiredCount = stats.expiredCount + 1, goneCount = stats.goneCount + 1)
            lastMark = FadeMark.EXPIRED
            lastHint = "age-expired"
            refreshStage()
            return state
        }
        if (TOTAL_AGE_MS <= 0L) {
            state = FadeResult(visibility = 0, gone = true, nextCheckMs = 0L, sampledAtMs = e.nowMs)
            configured = true
            reasonCode = CODE_BAD_TOTAL
            stage = FadeStage.Failed
            return state
        }
        val raw = remaining * base / TOTAL_AGE_MS
        val visibility = raw.toInt().coerceIn(0, VIS_MAX)
        val gone = visibility <= 0
        val nextCheck = if (gone) 0L else (remaining / CHECK_STEPS).coerceAtLeast(MIN_NEXT_CHECK_MS)
        state = FadeResult(visibility = visibility, gone = gone, nextCheckMs = nextCheck, sampledAtMs = e.nowMs)
        configured = true
        reasonCode = 0
        if (gone) {
            stats = stats.copy(goneCount = stats.goneCount + 1)
            lastMark = FadeMark.PLAIN
            lastHint = "fully-faded"
        } else {
            lastMark = FadeMark.FRESH
            lastHint = ""
        }
        refreshStage()
        return state
    }

    private fun onReset(): FadeResult {
        state = FadeResult(visibility = 0, gone = true, nextCheckMs = 0L, sampledAtMs = 0L)
        configured = false
        stage = FadeStage.Empty
        reasonCode = 0
        lastMark = FadeMark.PLAIN
        lastHint = ""
        return state
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == FadeStage.Failed) return
        stage = when {
            !configured -> FadeStage.Empty
            stats.expiredCount > 0 -> FadeStage.Degraded
            else -> FadeStage.Ready
        }
    }

    companion object {
        const val VIS_MAX = 1000
        const val TOTAL_AGE_MS = 86_400_000L
        const val MIN_NEXT_CHECK_MS = 1_000L
        const val CHECK_STEPS = 20
        const val CODE_INVALID_INPUT = 1
        const val CODE_BAD_TOTAL = 2
    }
}
