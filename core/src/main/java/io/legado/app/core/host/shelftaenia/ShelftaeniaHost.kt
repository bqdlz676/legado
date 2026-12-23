package io.legado.app.core.host.shelftaenia

import kotlin.math.min

/**
 * 带饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，带宽钳制、
 * 节奏折算与松脱判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① bandWidthMm 钳到 [2, 40]，越界计 clamped。
 * - ② wrapTurns 钳到 [1, 8]，越界计 clamped。
 * - ③ rhythm = min(1, 带宽/40×0.5 + 圈数/8×0.5)，钳到 [0, 1]。
 * - ④ wrapTurns < 2 时 loosened=true，计 loosened。
 * - ⑤ 同带宽同圈数幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / loosened）/ Empty（未设带宽）/ Failed。
 */
class ShelftaeniaHost {

    private companion object {
        /** 带宽下限（判据①）。 */
        const val BAND_MIN = 2f

        /** 带宽上限（判据①）。 */
        const val BAND_MAX = 40f

        /** 圈数下限（判据②）。 */
        const val TURNS_MIN = 1

        /** 圈数上限（判据②）。 */
        const val TURNS_MAX = 8

        /** 带宽折算分母：满节奏对应带宽 40mm（判据③）。 */
        const val BAND_BASE = 40f

        /** 圈数折算分母：满节奏对应圈数 8（判据③）。 */
        const val TURNS_BASE = 8f

        /** 带宽权重（判据③）。 */
        const val BAND_WEIGHT = 0.5f

        /** 圈数权重（判据③）。 */
        const val TURNS_WEIGHT = 0.5f

        /** 节奏归一上限（判据③）。 */
        const val RHYTHM_MAX = 1f

        /** 松脱阈值：圈数严格小于该值判松脱（判据④）。 */
        const val LOOSEN_GATE = 2
    }

    /** 当前带饰快照（不可变，外部只读）。 */
    var state: TaeniaState = TaeniaState(
        spec = TaeniaSpec(bandWidthMm = 0f, wrapTurns = 0),
        rhythm = 0f,
        loosened = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelftaeniaStage = ShelftaeniaStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelftaeniaMark = ShelftaeniaMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelftaeniaStats = ShelftaeniaStats.Empty
        private set

    /** 当前带宽（已钳制）。 */
    private var bandMm: Float = 0f

    /** 当前圈数（已钳制）。 */
    private var turns: Int = 0

    /** 是否已设带宽（判据⑥ Empty 口径）。 */
    private var bandKnown: Boolean = false

    /** 是否已设圈数；未设前不触发松脱标记，避免空数据误报。 */
    private var turnsKnown: Boolean = false

    /** 当前松脱标记（快照回读）。 */
    private var loosened: Boolean = false

    /** 当前节奏（快照回读）。 */
    private var rhythm: Float = 0f

    /** 上一条原始带宽；用于判据⑤幂等比对。 */
    private var rawBand: Float? = null

    /** 上一条原始圈数；用于判据⑤幂等比对。 */
    private var rawTurns: Int? = null

    /** 降级置位：发生过 clamped / loosened 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelftaeniaEvent): TaeniaState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelftaeniaEvent.SetBand -> onSetBand(event.v)
            is ShelftaeniaEvent.SetTurns -> onSetTurns(event.n)
            ShelftaeniaEvent.Reset -> onReset()
        }
    }

    private fun onSetBand(v: Float): TaeniaState {
        if (stage == ShelftaeniaStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("带宽非有限值：$v")
            return state
        }
        bandKnown = true

        // 判据⑤：连续同带宽幂等，早退不改状态，避免重复累加松脱 / 钳制计数。
        val idempotent = rawBand != null && rawBand == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelftaeniaMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < BAND_MIN || v > BAND_MAX
        bandMm = v.coerceIn(BAND_MIN, BAND_MAX)
        rawBand = v
        rawTurns = turns

        recomputeRhythm()
        // 松脱归属圈数维度：带宽事件只回读快照标记，不重复累计松脱计数，避免同态双计。
        loosened = turnsKnown && turns < LOOSEN_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelftaeniaMark.CLAMPED
            }
            loosened -> {
                lastMark = ShelftaeniaMark.LOOSENED
            }
            else -> lastMark = ShelftaeniaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTurns(n: Int): TaeniaState {
        if (stage == ShelftaeniaStage.Failed) {
            return reject()
        }
        // 判据⑥：未设带宽时圈数上报被拒，快照保持 Empty。
        if (!bandKnown) {
            return reject()
        }

        // 判据⑤：连续同圈数幂等，早退不改状态。
        val idempotent = rawTurns != null && rawTurns == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelftaeniaMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < TURNS_MIN || n > TURNS_MAX
        turns = n.coerceIn(TURNS_MIN, TURNS_MAX)
        turnsKnown = true
        rawTurns = n
        rawBand = bandMm

        recomputeRhythm()
        loosened = turns < LOOSEN_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelftaeniaMark.CLAMPED
            }
            loosened -> {
                degraded = true
                stats = stats.copy(loosenedCount = stats.loosenedCount + 1)
                lastMark = ShelftaeniaMark.LOOSENED
            }
            else -> lastMark = ShelftaeniaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): TaeniaState {
        bandMm = 0f
        turns = 0
        bandKnown = false
        turnsKnown = false
        loosened = false
        rhythm = 0f
        rawBand = null
        rawTurns = null
        degraded = false
        stage = ShelftaeniaStage.Empty
        reason = null
        lastMark = ShelftaeniaMark.PLAIN
        return publish()
    }

    /** 判据③：节奏 = min(1, 带宽/40×0.5 + 圈数/8×0.5)，再钳到 [0, 1]。 */
    private fun recomputeRhythm() {
        val bandRatio = bandMm / BAND_BASE
        val turnsRatio = turns / TURNS_BASE
        val raw = bandRatio * BAND_WEIGHT + turnsRatio * TURNS_WEIGHT
        rhythm = min(RHYTHM_MAX, raw.coerceIn(0f, RHYTHM_MAX))
    }

    private fun refreshStage() {
        if (stage == ShelftaeniaStage.Failed) {
            return
        }
        stage = when {
            !bandKnown -> ShelftaeniaStage.Empty
            degraded -> ShelftaeniaStage.Degraded
            else -> ShelftaeniaStage.Ready
        }
    }

    private fun reject(): TaeniaState {
        lastMark = ShelftaeniaMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelftaeniaStage.Failed
        lastMark = ShelftaeniaMark.INVALID
    }

    private fun publish(): TaeniaState {
        state = TaeniaState(
            spec = TaeniaSpec(bandWidthMm = bandMm, wrapTurns = turns),
            rhythm = rhythm,
            loosened = loosened,
        )
        return state
    }
}
