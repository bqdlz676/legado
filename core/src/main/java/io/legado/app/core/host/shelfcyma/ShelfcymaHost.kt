package io.legado.app.core.host.shelfcyma

import kotlin.math.min

/**
 * 书架反曲线檐状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，波数钳制、
 * 曲线张力折算与断裂判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① waveCount 钳到 [1, 16]，越界计 clamped。
 * - ② amplitudeMm 钳到 [2, 40]，越界计 clamped。
 * - ③ tension = min(1, 波数/16×0.5 + 波幅/40×0.5)，钳到 [0, 1]。
 * - ④ amplitudeMm > 32 时 fractured=true，计 fractured。
 * - ⑤ 同波数同波幅幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / fractured）/ Empty（未设波数）/ Failed。
 */
class ShelfcymaHost {

    private companion object {
        /** 波数下限（判据①）。 */
        const val WAVE_MIN = 1

        /** 波数上限（判据①）。 */
        const val WAVE_MAX = 16

        /** 波幅下限（判据②）。 */
        const val AMP_MIN = 2f

        /** 波幅上限（判据②）。 */
        const val AMP_MAX = 40f

        /** 波数折算分母：满张力对应波峰 16（判据③）。 */
        const val WAVE_BASE = 16

        /** 波幅折算分母：满张力对应波幅 40mm（判据③）。 */
        const val AMP_BASE = 40f

        /** 波数权重（判据③）。 */
        const val WAVE_WEIGHT = 0.5f

        /** 波幅权重（判据③）。 */
        const val AMP_WEIGHT = 0.5f

        /** 张力归一上限（判据③）。 */
        const val TENSION_MAX = 1f

        /** 断裂阈值：波幅严格大于该值判断裂（判据④）。 */
        const val FRACTURE_THRESHOLD = 32f
    }

    /** 当前曲线檐快照（不可变，外部只读）。 */
    var state: CymaState = CymaState(
        spec = CymaSpec(waveCount = 0, amplitudeMm = 0f),
        tension = 0f,
        fractured = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfcymaStage = ShelfcymaStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfcymaMark = ShelfcymaMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfcymaStats = ShelfcymaStats.Empty
        private set

    /** 当前波峰数（已钳制）。 */
    private var waveCount: Int = 0

    /** 当前波幅（已钳制）。 */
    private var amplitudeMm: Float = 0f

    /** 是否已设波峰数（判据⑥ Empty 口径）。 */
    private var wavesKnown: Boolean = false

    /** 当前断裂标记（快照回读）。 */
    private var fractured: Boolean = false

    /** 当前曲线张力（快照回读）。 */
    private var tension: Float = 0f

    /** 上一条原始波峰数；用于判据⑤幂等比对。 */
    private var rawWaves: Int? = null

    /** 上一条原始波幅；用于判据⑤幂等比对。 */
    private var rawAmp: Float? = null

    /** 降级置位：发生过 clamped / fractured 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfcymaEvent): CymaState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfcymaEvent.SetWaves -> onSetWaves(event.n)
            is ShelfcymaEvent.SetAmplitude -> onSetAmplitude(event.a)
            ShelfcymaEvent.Reset -> onReset()
        }
    }

    private fun onSetWaves(n: Int): CymaState {
        if (stage == ShelfcymaStage.Failed) {
            return reject()
        }
        wavesKnown = true

        // 判据⑤：连续同波数同波幅幂等，早退不改状态，避免重复累加断裂 / 钳制计数。
        val idempotent = rawWaves != null && rawWaves == n && rawAmp != null && rawAmp == amplitudeMm
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfcymaMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < WAVE_MIN || n > WAVE_MAX
        waveCount = n.coerceIn(WAVE_MIN, WAVE_MAX)
        rawWaves = n
        rawAmp = amplitudeMm

        recomputeTension()
        val wasFractured = fractured
        fractured = amplitudeMm > FRACTURE_THRESHOLD
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfcymaMark.CLAMPED
            }
            fractured -> {
                degraded = true
                if (!wasFractured) {
                    stats = stats.copy(fracturedCount = stats.fracturedCount + 1)
                }
                lastMark = ShelfcymaMark.FRACTURED
            }
            else -> lastMark = ShelfcymaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetAmplitude(a: Float): CymaState {
        if (stage == ShelfcymaStage.Failed) {
            return reject()
        }
        // 判据⑥：未设波数时波幅上报被拒，快照保持 Empty。
        if (!wavesKnown) {
            return reject()
        }
        if (a.isNaN() || a.isInfinite()) {
            fail("波幅非有限值：$a")
            return state
        }

        // 判据⑤：连续同波幅同波数幂等，早退不改状态。
        val idempotent = rawWaves != null && rawAmp != null && rawAmp == a
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfcymaMark.IDEMPOTENT
            return publish()
        }

        val clamped = a < AMP_MIN || a > AMP_MAX
        amplitudeMm = a.coerceIn(AMP_MIN, AMP_MAX)
        rawAmp = a

        recomputeTension()
        val wasFractured = fractured
        fractured = amplitudeMm > FRACTURE_THRESHOLD
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfcymaMark.CLAMPED
            }
            fractured -> {
                degraded = true
                if (!wasFractured) {
                    stats = stats.copy(fracturedCount = stats.fracturedCount + 1)
                }
                lastMark = ShelfcymaMark.FRACTURED
            }
            else -> lastMark = ShelfcymaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): CymaState {
        waveCount = 0
        amplitudeMm = 0f
        wavesKnown = false
        fractured = false
        tension = 0f
        rawWaves = null
        rawAmp = null
        degraded = false
        stage = ShelfcymaStage.Empty
        reason = null
        lastMark = ShelfcymaMark.PLAIN
        return publish()
    }

    /** 判据③：张力 = min(1, 波数/16×0.5 + 波幅/40×0.5)，再钳到 [0, 1]。 */
    private fun recomputeTension() {
        val waveRatio = waveCount.toFloat() / WAVE_BASE
        val ampRatio = amplitudeMm / AMP_BASE
        val raw = waveRatio * WAVE_WEIGHT + ampRatio * AMP_WEIGHT
        tension = min(TENSION_MAX, raw.coerceIn(0f, TENSION_MAX))
    }

    private fun refreshStage() {
        if (stage == ShelfcymaStage.Failed) {
            return
        }
        stage = when {
            !wavesKnown -> ShelfcymaStage.Empty
            degraded -> ShelfcymaStage.Degraded
            else -> ShelfcymaStage.Ready
        }
    }

    private fun reject(): CymaState {
        lastMark = ShelfcymaMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfcymaStage.Failed
        lastMark = ShelfcymaMark.INVALID
    }

    private fun publish(): CymaState {
        state = CymaState(
            spec = CymaSpec(waveCount = waveCount, amplitudeMm = amplitudeMm),
            tension = tension,
            fractured = fractured,
        )
        return state
    }
}
