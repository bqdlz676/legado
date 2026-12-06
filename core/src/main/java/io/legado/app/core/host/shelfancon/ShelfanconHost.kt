package io.legado.app.core.host.shelfancon

import io.legado.app.core.host.shelfancon.AnconSpec
import io.legado.app.core.host.shelfancon.AnconState
import io.legado.app.core.host.shelfancon.ShelfanconEvent
import io.legado.app.core.host.shelfancon.ShelfanconMark
import io.legado.app.core.host.shelfancon.ShelfanconStage
import io.legado.app.core.host.shelfancon.ShelfanconStats

/**
 * 卷轴托状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，托臂与涡卷
 * 规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① armLengthMm 钳到 [10, 400]，越界计 clamped。
 * - ② voluteTurns 钳到 [0, 6]，越界计 clamped。
 * - ③ cantilever = min(1, 臂长/400 × 0.6 + 圈数/6 × 0.4)，钳到 [0, 1]。
 * - ④ armLengthMm > 320 时 leaning=true，计 leaning。
 * - ⑤ 连续相同臂长 + 圈数幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / leaning）/ Empty（未设托臂）/ Failed。
 */
class ShelfanconHost {

    private companion object {
        /** 托臂长下限（判据①）。 */
        const val ARM_MIN = 10

        /** 托臂长上限（判据①）。 */
        const val ARM_MAX = 400

        /** 涡卷圈数下限（判据②）。 */
        const val TURN_MIN = 0

        /** 涡卷圈数上限（判据②）。 */
        const val TURN_MAX = 6

        /** 臂长满档基准（判据③）。 */
        const val ARM_FULL = 400f

        /** 圈数满档基准（判据③）。 */
        const val TURN_FULL = 6f

        /** 臂长折算权重（判据③）。 */
        const val ARM_WEIGHT = 0.6f

        /** 圈数折算权重（判据③）。 */
        const val TURN_WEIGHT = 0.4f

        /** 外倾阈值：托臂长严格大于此值判外倾（判据④）。 */
        const val LEAN_THRESHOLD = 320

        /** 悬挑承载下限（判据③）。 */
        const val CANT_MIN = 0f

        /** 悬挑承载上限（判据③）。 */
        const val CANT_MAX = 1f
    }

    /** 当前托臂快照（不可变，外部只读）。 */
    var state: AnconState = AnconState(
        spec = AnconSpec(armLengthMm = ARM_MIN, voluteTurns = TURN_MIN),
        cantilever = CANT_MIN,
        leaning = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfanconStage = ShelfanconStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfanconMark = ShelfanconMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfanconStats = ShelfanconStats.Empty
        private set

    /** 当前托臂长（钳制后）。 */
    private var armLengthMm: Int = ARM_MIN

    /** 当前涡卷圈数（钳制后）。 */
    private var voluteTurns: Int = TURN_MIN

    /** 是否已携入托臂信息（判据⑥ Empty 口径）。 */
    private var armKnown: Boolean = false

    /** 当前是否外倾（判据④）。 */
    private var leaning: Boolean = false

    /** 当前悬挑承载（判据③）。 */
    private var cantilever: Float = CANT_MIN

    /** 上一条原始臂长；用于判据⑤幂等比对。 */
    private var lastRawArm: Int? = null

    /** 上一条原始圈数；用于判据⑤幂等比对。 */
    private var lastRawTurns: Int? = null

    /** 降级置位：发生过 clamped / leaning 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfanconEvent): AnconState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfanconEvent.SetArm -> onSetArm(event.mm)
            is ShelfanconEvent.SetTurns -> onSetTurns(event.turns)
            is ShelfanconEvent.Reset -> onReset()
        }
    }

    private fun onSetArm(mm: Int): AnconState {
        if (stage == ShelfanconStage.Failed) {
            return reject()
        }
        // 首条携入托臂信息的臂长事件落地后，托况视为已知。
        armKnown = true

        // 判据⑤：连续相同臂长 + 圈数幂等，不改状态。
        if (lastRawArm != null && lastRawArm == mm) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfanconMark.IDEMPOTENT
            return publish()
        }

        val clamped = mm < ARM_MIN || mm > ARM_MAX
        armLengthMm = mm.coerceIn(ARM_MIN, ARM_MAX)
        lastRawArm = mm

        applyDerived()

        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (leaning) {
            degraded = true
            stats = stats.copy(leaningCount = stats.leaningCount + 1)
        }
        lastMark = when {
            clamped -> ShelfanconMark.CLAMPED
            leaning -> ShelfanconMark.LEANING
            else -> ShelfanconMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTurns(turns: Int): AnconState {
        if (stage == ShelfanconStage.Failed) {
            return reject()
        }
        // 判据⑥：未设托臂时圈数动作被拒，快照保持空态。
        if (!armKnown) {
            return reject()
        }

        // 判据⑤：连续相同臂长 + 圈数幂等，不改状态。
        if (lastRawTurns != null && lastRawTurns == turns) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfanconMark.IDEMPOTENT
            return publish()
        }

        val clamped = turns < TURN_MIN || turns > TURN_MAX
        voluteTurns = turns.coerceIn(TURN_MIN, TURN_MAX)
        lastRawTurns = turns

        applyDerived()

        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (leaning) {
            degraded = true
            stats = stats.copy(leaningCount = stats.leaningCount + 1)
        }
        lastMark = when {
            clamped -> ShelfanconMark.CLAMPED
            leaning -> ShelfanconMark.LEANING
            else -> ShelfanconMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 由钳制后的臂长 / 圈数重算外倾与悬挑承载（判据③④）。 */
    private fun applyDerived() {
        leaning = armLengthMm > LEAN_THRESHOLD
        val armPart = armLengthMm.toFloat() / ARM_FULL * ARM_WEIGHT
        val turnPart = voluteTurns.toFloat() / TURN_FULL * TURN_WEIGHT
        cantilever = minOf(CANT_MAX, armPart + turnPart).coerceIn(CANT_MIN, CANT_MAX)
    }

    private fun onReset(): AnconState {
        armLengthMm = ARM_MIN
        voluteTurns = TURN_MIN
        armKnown = false
        leaning = false
        cantilever = CANT_MIN
        lastRawArm = null
        lastRawTurns = null
        degraded = false
        stage = ShelfanconStage.Empty
        reason = null
        lastMark = ShelfanconMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfanconStage.Failed) {
            return
        }
        stage = when {
            !armKnown -> ShelfanconStage.Empty
            degraded -> ShelfanconStage.Degraded
            else -> ShelfanconStage.Ready
        }
    }

    private fun reject(): AnconState {
        lastMark = ShelfanconMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): AnconState {
        state = AnconState(
            spec = AnconSpec(armLengthMm = armLengthMm, voluteTurns = voluteTurns),
            cantilever = cantilever,
            leaning = leaning,
        )
        return state
    }
}
