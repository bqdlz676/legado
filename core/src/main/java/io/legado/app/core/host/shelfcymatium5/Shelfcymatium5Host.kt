package io.legado.app.core.host.shelfcymatium5

import io.legado.app.core.host.shelfcymatium5.Cymatium5Spec
import io.legado.app.core.host.shelfcymatium5.Cymatium5State
import io.legado.app.core.host.shelfcymatium5.Shelfcymatium5Event
import io.legado.app.core.host.shelfcymatium5.Shelfcymatium5Mark
import io.legado.app.core.host.shelfcymatium5.Shelfcymatium5Stage
import io.legado.app.core.host.shelfcymatium5.Shelfcymatium5Stats

/**
 * 波状檐口状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，波幅 / 波长钳制与
 * 过噪判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① waveMm 钳到 [2, 30]，越界计 clamped。
 * - ② pitchMm 钳到 [10, 120]，越界计 clamped。
 * - ③ rhythm = min(1, 波幅/30×0.5 + (120−波长)/110×0.5)，再钳到 [0,1]。
 * - ④ waveMm > 24 时 noisy=true，计 noisy（24 不判）；只在 false→true 跃迁时落一次账，
 *   重复落定事件不重复累计。
 * - ⑤ 同波幅同波长重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / noisy）/ Empty（未设波幅）/ Failed。
 */
class Shelfcymatium5Host {

    private companion object {
        /** 波幅下限（判据①）。 */
        const val WAVE_MIN = 2

        /** 波幅上限（判据①）。 */
        const val WAVE_MAX = 30

        /** 波幅归一基准：30mm 时波幅项为 1（判据③）。 */
        const val WAVE_BASE = 30f

        /** 波幅项权重（判据③）。 */
        const val WAVE_WEIGHT = 0.5f

        /** 波长下限（判据②）。 */
        const val PITCH_MIN = 10

        /** 波长上限（判据②）。 */
        const val PITCH_MAX = 120

        /** 波长归一跨距：上限减下限（判据③）。 */
        const val PITCH_SPAN = 110f

        /** 波长项权重（判据③）。 */
        const val PITCH_WEIGHT = 0.5f

        /** 过噪闸门：波幅严格大于此值判 noisy（判据④）。 */
        const val NOISY_ABOVE = 24

        /** 韵律感下限（判据③）。 */
        const val RHYTHM_MIN = 0f

        /** 韵律感上限（判据③）。 */
        const val RHYTHM_MAX = 1f
    }

    /** 当前檐口快照（不可变，外部只读）；未设波幅时规格为零值。 */
    var state: Cymatium5State = Cymatium5State(
        spec = Cymatium5Spec(waveMm = WAVE_MIN, pitchMm = PITCH_MIN),
        rhythm = 0f,
        noisy = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Shelfcymatium5Stage = Shelfcymatium5Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Shelfcymatium5Mark = Shelfcymatium5Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Shelfcymatium5Stats = Shelfcymatium5Stats.Empty
        private set

    /** 当前波幅（已钳制）。 */
    private var wave: Int = WAVE_MIN

    /** 当前波长（已钳制）。 */
    private var pitch: Int = PITCH_MIN

    /** 是否已设波幅（判据⑥ Empty 口径）。 */
    private var waveKnown: Boolean = false

    /** 是否已设波长；未设前不触发过噪回读，避免空数据误报。 */
    private var pitchKnown: Boolean = false

    /** 当前过噪标记（快照回读）。 */
    private var noisy: Boolean = false

    /** 当前韵律感（快照回读）。 */
    private var rhythm: Float = 0f

    /** 上一条原始波幅；用于判据⑤幂等比对。 */
    private var rawWave: Int? = null

    /** 上一条原始波长；用于判据⑤幂等比对。 */
    private var rawPitch: Int? = null

    /** 降级置位：发生过 clamped / noisy 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Shelfcymatium5Event): Cymatium5State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Shelfcymatium5Event.SetWave -> onSetWave(event.mm)
            is Shelfcymatium5Event.SetPitch -> onSetPitch(event.mm)
            Shelfcymatium5Event.Reset -> onReset()
        }
    }

    private fun onSetWave(n: Int): Cymatium5State {
        if (stage == Shelfcymatium5Stage.Failed) {
            return reject()
        }

        // 判据⑤：两值均已设且波幅未变才幂等，早退不改状态，避免重复累加钳制 / 过噪计数。
        val idempotent = rawWave != null && rawWave == n && pitchKnown
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfcymatium5Mark.IDEMPOTENT
            return publish()
        }

        val clamped = n < WAVE_MIN || n > WAVE_MAX
        wave = n.coerceIn(WAVE_MIN, WAVE_MAX)
        rawWave = n
        waveKnown = true

        recomputeRhythm()
        val wasNoisy = noisy
        val noisyNow = wave > NOISY_ABOVE
        noisy = noisyNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = Shelfcymatium5Mark.CLAMPED
            }
            noisyNow -> {
                degraded = true
                if (!wasNoisy) {
                    stats = stats.copy(noisyCount = stats.noisyCount + 1)
                }
                lastMark = Shelfcymatium5Mark.NOISY
            }
            else -> lastMark = Shelfcymatium5Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetPitch(n: Int): Cymatium5State {
        if (stage == Shelfcymatium5Stage.Failed) {
            return reject()
        }
        // 判据⑥：未设波幅时波长上报被拒，快照保持 Empty（波长先于波幅判 rejected）。
        if (!waveKnown) {
            return reject()
        }

        val idempotent = rawWave != null && rawPitch != null && rawPitch == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Shelfcymatium5Mark.IDEMPOTENT
            return publish()
        }

        val clamped = n < PITCH_MIN || n > PITCH_MAX
        pitch = n.coerceIn(PITCH_MIN, PITCH_MAX)
        rawPitch = n
        pitchKnown = true

        recomputeRhythm()
        val wasNoisy = noisy
        val noisyNow = wave > NOISY_ABOVE
        noisy = noisyNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = Shelfcymatium5Mark.CLAMPED
            }
            noisyNow -> {
                degraded = true
                if (!wasNoisy) {
                    stats = stats.copy(noisyCount = stats.noisyCount + 1)
                }
                lastMark = Shelfcymatium5Mark.NOISY
            }
            else -> lastMark = Shelfcymatium5Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：韵律感 = min(1, 波幅/30×0.5 + (120−波长)/110×0.5)，再钳到 [0, 1]。 */
    private fun recomputeRhythm() {
        val wavePart = wave.toFloat() / WAVE_BASE * WAVE_WEIGHT
        val pitchPart = (PITCH_MAX - pitch).toFloat() / PITCH_SPAN * PITCH_WEIGHT
        val rawRhythm = wavePart + pitchPart
        rhythm = minOf(RHYTHM_MAX, rawRhythm.coerceIn(RHYTHM_MIN, RHYTHM_MAX))
    }

    private fun onReset(): Cymatium5State {
        wave = WAVE_MIN
        pitch = PITCH_MIN
        waveKnown = false
        pitchKnown = false
        noisy = false
        rhythm = 0f
        rawWave = null
        rawPitch = null
        degraded = false
        stage = Shelfcymatium5Stage.Empty
        reason = null
        lastMark = Shelfcymatium5Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Shelfcymatium5Stage.Failed) {
            return
        }
        stage = when {
            !waveKnown -> Shelfcymatium5Stage.Empty
            degraded -> Shelfcymatium5Stage.Degraded
            else -> Shelfcymatium5Stage.Ready
        }
    }

    private fun reject(): Cymatium5State {
        lastMark = Shelfcymatium5Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 本包入参均为 Int，无非有限浮点入口；该分支为契约对齐保留，运行期不可达。
        reason = reasonText
        stage = Shelfcymatium5Stage.Failed
        lastMark = Shelfcymatium5Mark.INVALID
    }

    private fun publish(): Cymatium5State {
        state = Cymatium5State(
            spec = Cymatium5Spec(waveMm = wave, pitchMm = pitch),
            rhythm = rhythm,
            noisy = noisy,
        )
        return state
    }
}
