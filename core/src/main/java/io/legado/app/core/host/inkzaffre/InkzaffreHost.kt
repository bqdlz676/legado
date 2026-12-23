package io.legado.app.core.host.inkzaffre

import io.legado.app.core.host.inkzaffre.InkzaffreEvent
import io.legado.app.core.host.inkzaffre.InkzaffreMark
import io.legado.app.core.host.inkzaffre.InkzaffreStage
import io.legado.app.core.host.inkzaffre.InkzaffreStats
import io.legado.app.core.host.inkzaffre.ZaffreSpec
import io.legado.app.core.host.inkzaffre.ZaffreState
import kotlin.math.min

/**
 * 钴蓝状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，纯度 / 次数钳制、
 * 沉稳度折算与发灰判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① cobaltPurity 钳到 [0, 1]，越界计 clamped。
 * - ② calcineRounds 钳到 [0, 8]，越界计 clamped。
 * - ③ deepBlue = min(1, 纯度×0.8 + 次数/8×0.2)，钳到 [0, 1]。
 * - ④ cobaltPurity < 0.25f 时 ashen=true，计 ashen。
 * - ⑤ 同纯度同次数幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / ashen）/ Empty（未设钴矿）/ Failed。
 */
class InkzaffreHost {

    private companion object {
        /** 纯度下限（判据①）。 */
        const val PURITY_MIN = 0f

        /** 纯度上限（判据①）。 */
        const val PURITY_MAX = 1f

        /** 纯度项权重（判据③）。 */
        const val PURITY_WEIGHT = 0.8f

        /** 煅烧次数下限（判据②）。 */
        const val ROUND_MIN = 0

        /** 煅烧次数上限（判据②）。 */
        const val ROUND_MAX = 8

        /** 次数折算基准：8 次时次数项为 1（判据③）。 */
        const val ROUND_BASE = 8f

        /** 次数项权重（判据③）。 */
        const val ROUND_WEIGHT = 0.2f

        /** 沉稳归一下限（判据③）。 */
        const val BLUE_MIN = 0f

        /** 沉稳归一上限（判据③）。 */
        const val BLUE_MAX = 1f

        /** 发灰闸门：纯度严格小于 0.25 才计入（判据④）。 */
        const val ASHEN_GATE = 0.25f
    }

    /** 当前钴蓝快照（不可变，外部只读）。 */
    var state: ZaffreState = ZaffreState(
        spec = ZaffreSpec(cobaltPurity = PURITY_MIN, calcineRounds = ROUND_MIN),
        deepBlue = 0f,
        ashen = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkzaffreStage = InkzaffreStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkzaffreMark = InkzaffreMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkzaffreStats = InkzaffreStats.Empty
        private set

    /** 当前纯度（已钳制）。 */
    private var purity: Float = PURITY_MIN

    /** 当前煅烧次数（已钳制）。 */
    private var rounds: Int = ROUND_MIN

    /** 是否已设纯度（判据⑥ Empty 口径）。 */
    private var purityKnown: Boolean = false

    /** 是否已设次数；未设前不触发发灰标记，避免空数据误报。 */
    private var roundsKnown: Boolean = false

    /** 当前发灰标记（快照回读）。 */
    private var ashen: Boolean = false

    /** 当前深蓝沉稳度（快照回读）。 */
    private var deepBlue: Float = 0f

    /** 上一条原始纯度；用于判据⑤幂等比对。 */
    private var rawPurity: Float? = null

    /** 上一条原始次数；用于判据⑤幂等比对。 */
    private var rawRounds: Int? = null

    /** 降级置位：发生过 clamped / ashen 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkzaffreEvent): ZaffreState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkzaffreEvent.SetPurity -> onSetPurity(event.v)
            is InkzaffreEvent.SetCalcine -> onSetCalcine(event.n)
            InkzaffreEvent.Reset -> onReset()
        }
    }

    private fun onSetPurity(v: Float): ZaffreState {
        if (stage == InkzaffreStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("纯度非有限值：$v")
            return state
        }
        purityKnown = true

        // 判据⑤：连续同纯度同次数幂等，早退不改状态，避免重复累加发灰 / 钳制计数。
        val idempotent = rawPurity != null && rawPurity == v && rawRounds != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkzaffreMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < PURITY_MIN || v > PURITY_MAX
        purity = v.coerceIn(PURITY_MIN, PURITY_MAX)
        rawPurity = v
        rawRounds = rounds

        recomputeDeepBlue()
        // 发灰由纯度闸门判定；次数事件只回读快照标记，不重复累计发灰计数，避免同态双计。
        ashen = purity < ASHEN_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkzaffreMark.CLAMPED
            }
            ashen -> {
                degraded = true
                stats = stats.copy(ashenCount = stats.ashenCount + 1)
                lastMark = InkzaffreMark.ASHEN
            }
            else -> lastMark = InkzaffreMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetCalcine(n: Int): ZaffreState {
        if (stage == InkzaffreStage.Failed) {
            return reject()
        }
        // 判据⑥：未设纯度时煅烧次数上报被拒，快照保持 Empty。
        if (!purityKnown) {
            return reject()
        }
        roundsKnown = true

        // 判据⑤：连续同次数同纯度幂等，早退不改状态。
        val idempotent = rawPurity != null && rawRounds != null && rawRounds == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkzaffreMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < ROUND_MIN || n > ROUND_MAX
        rounds = n.coerceIn(ROUND_MIN, ROUND_MAX)
        rawRounds = n

        recomputeDeepBlue()
        ashen = purityKnown && purity < ASHEN_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InkzaffreMark.CLAMPED
        } else {
            lastMark = InkzaffreMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：沉稳度 = min(1, 纯度×0.8 + 次数/8×0.2)，再钳到 [0, 1]。 */
    private fun recomputeDeepBlue() {
        val purityPart = purity * PURITY_WEIGHT
        val roundPart = rounds.toFloat() / ROUND_BASE * ROUND_WEIGHT
        val rawBlue = purityPart + roundPart
        deepBlue = min(BLUE_MAX, rawBlue.coerceIn(BLUE_MIN, BLUE_MAX))
    }

    private fun onReset(): ZaffreState {
        purity = PURITY_MIN
        rounds = ROUND_MIN
        purityKnown = false
        roundsKnown = false
        ashen = false
        deepBlue = 0f
        rawPurity = null
        rawRounds = null
        degraded = false
        stage = InkzaffreStage.Empty
        reason = null
        lastMark = InkzaffreMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkzaffreStage.Failed) {
            return
        }
        stage = when {
            !purityKnown -> InkzaffreStage.Empty
            degraded -> InkzaffreStage.Degraded
            else -> InkzaffreStage.Ready
        }
    }

    private fun reject(): ZaffreState {
        lastMark = InkzaffreMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkzaffreStage.Failed
        lastMark = InkzaffreMark.INVALID
    }

    private fun publish(): ZaffreState {
        state = ZaffreState(
            spec = ZaffreSpec(cobaltPurity = purity, calcineRounds = rounds),
            deepBlue = deepBlue,
            ashen = ashen,
        )
        return state
    }
}
