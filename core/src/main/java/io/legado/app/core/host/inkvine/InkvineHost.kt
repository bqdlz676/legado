package io.legado.app.core.host.inkvine

import io.legado.app.core.host.inkvine.InkvineEvent
import io.legado.app.core.host.inkvine.InkvineStats
import io.legado.app.core.host.inkvine.VineMark
import io.legado.app.core.host.inkvine.VineSpec
import io.legado.app.core.host.inkvine.VineStage
import io.legado.app.core.host.inkvine.VineState
import kotlin.math.min

/**
 * 墨藤状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，生气与枯断
 * 规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① tendrilTurns 钳到 [2, 10]，越界计 clamped。
 * - ② inkDryness 钳到 [0, 1]，越界计 clamped。
 * - ③ vitality = min(1, 圈数/10×0.5 + (1 − 干度)×0.5)，钳到 [0, 1]。
 * - ④ vitality < 0.3 时 brittle=true，计 brittle。
 * - ⑤ 同 turns+dryness 重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / brittle）/ Empty（未设圈数）/ Failed。
 */
class InkvineHost {

    private companion object {
        /** 圈数下限（判据①）。 */
        const val TURNS_MIN = 2

        /** 圈数上限（判据①）。 */
        const val TURNS_MAX = 10

        /** 干度下限（判据②）。 */
        const val DRY_MIN = 0f

        /** 干度上限（判据②）。 */
        const val DRY_MAX = 1f

        /** 生气归一上限（判据③）。 */
        const val VITALITY_MAX = 1f

        /** 枯断生气阈值（判据④，严格小于）。 */
        const val BRITTLE_THRESHOLD = 0.3f
    }

    /** 当前墨藤快照（不可变，外部只读）。 */
    var state: VineState = VineState(
        spec = VineSpec(tendrilTurns = TURNS_MIN, inkDryness = DRY_MIN),
        vitality = 0f,
        brittle = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: VineStage = VineStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: VineMark = VineMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkvineStats = InkvineStats.Empty
        private set

    /** 圈数是否已设置；未设置落 Empty（判据⑥）。 */
    private var turnsSet: Boolean = false

    /** 当前圈数（钳制后）。 */
    private var turns: Int = TURNS_MIN

    /** 当前干度（钳制后）。 */
    private var dryness: Float = DRY_MIN

    /** 上一条原始圈数；用于判据⑤幂等比对。 */
    private var lastRawTurns: Int? = null

    /** 上一条原始干度；用于判据⑤幂等比对。 */
    private var lastRawDryness: Float? = null

    /** 降级置位：发生过 clamped / brittle 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkvineEvent): VineState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkvineEvent.SetTurns -> onSetTurns(event.n)
            is InkvineEvent.SetDryness -> onSetDryness(event.d)
            InkvineEvent.Reset -> onReset()
        }
    }

    private fun onSetTurns(n: Int): VineState {
        if (stage == VineStage.Failed) {
            return reject()
        }

        val clamped = n < TURNS_MIN || n > TURNS_MAX
        turns = n.coerceIn(TURNS_MIN, TURNS_MAX)
        turnsSet = true
        val idempotent = lastRawTurns != null && lastRawDryness != null &&
            lastRawTurns == n && lastRawDryness == dryness
        lastRawTurns = n
        lastRawDryness = dryness

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = VineMark.CLAMPED
            }
            computeVitality() < BRITTLE_THRESHOLD -> {
                degraded = true
                stats = stats.copy(brittleCount = stats.brittleCount + 1)
                lastMark = VineMark.BRITTLE
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = VineMark.IDEMPOTENT
            }
            else -> lastMark = VineMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetDryness(d: Float): VineState {
        if (stage == VineStage.Failed) {
            return reject()
        }
        // 判据⑥：未设圈数时干度动作被拒，快照保持空态。
        if (!turnsSet) {
            return reject()
        }
        if (d.isNaN() || d.isInfinite()) {
            fail("墨干度非有限值：$d")
            return state
        }

        val clamped = d < DRY_MIN || d > DRY_MAX
        dryness = d.coerceIn(DRY_MIN, DRY_MAX)
        val idempotent = lastRawTurns != null && lastRawDryness != null &&
            lastRawTurns == turns && lastRawDryness == d
        lastRawTurns = turns
        lastRawDryness = d

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = VineMark.CLAMPED
            }
            computeVitality() < BRITTLE_THRESHOLD -> {
                degraded = true
                stats = stats.copy(brittleCount = stats.brittleCount + 1)
                lastMark = VineMark.BRITTLE
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = VineMark.IDEMPOTENT
            }
            else -> lastMark = VineMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): VineState {
        turns = TURNS_MIN
        dryness = DRY_MIN
        turnsSet = false
        lastRawTurns = null
        lastRawDryness = null
        degraded = false
        stage = VineStage.Empty
        reason = null
        lastMark = VineMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == VineStage.Failed) {
            return
        }
        stage = when {
            !turnsSet -> VineStage.Empty
            degraded -> VineStage.Degraded
            else -> VineStage.Ready
        }
    }

    private fun reject(): VineState {
        lastMark = VineMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = VineStage.Failed
        lastMark = VineMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): VineState {
        val vitality = computeVitality()
        state = VineState(
            spec = VineSpec(tendrilTurns = turns, inkDryness = dryness),
            vitality = vitality,
            brittle = vitality < BRITTLE_THRESHOLD,
        )
        return state
    }

    /** 生气 = min(1, 圈数/10×0.5 + (1 − 干度)×0.5)，钳到 [0, 1]（判据③）。 */
    private fun computeVitality(): Float {
        val turnsTerm = turns.toFloat() / TURNS_MAX.toFloat() * 0.5f
        val dryTerm = (1f - dryness) * 0.5f
        return min(VITALITY_MAX, (turnsTerm + dryTerm).coerceIn(0f, VITALITY_MAX))
    }
}
