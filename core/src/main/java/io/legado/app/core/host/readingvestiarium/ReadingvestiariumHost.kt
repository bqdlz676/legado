package io.legado.app.core.host.readingvestiarium

import io.legado.app.core.host.readingvestiarium.ReadingvestiariumEvent
import io.legado.app.core.host.readingvestiarium.ReadingvestiariumMark
import io.legado.app.core.host.readingvestiarium.ReadingvestiariumStage
import io.legado.app.core.host.readingvestiarium.ReadingvestiariumStats
import io.legado.app.core.host.readingvestiarium.VestiariumSpec
import io.legado.app.core.host.readingvestiarium.VestiariumState
import kotlin.math.min

/**
 * 藏书前室状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，挂架 / 周转钳制、
 * 顺畅度折算与积压判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① hooks 钳到 [1, 120]，越界计 clamped。
 * - ② turnoverPerDay 钳到 [0, 40]，越界计 clamped。
 * - ③ flow = min(1, 挂架/120×0.4 + 周转/40×0.6)，钳到 [0, 1]。
 * - ④ turnoverPerDay > 30 时 backlogged=true，计 backlogged。
 * - ⑤ 同挂架同周转幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / backlogged）/ Empty（未设挂架）/ Failed。
 */
class ReadingvestiariumHost {

    private companion object {
        /** 挂架下限（判据①）。 */
        const val HOOKS_MIN = 1

        /** 挂架上限（判据①）。 */
        const val HOOKS_MAX = 120

        /** 周转下限（判据②）。 */
        const val TURN_MIN = 0

        /** 周转上限（判据②）。 */
        const val TURN_MAX = 40

        /** 挂架归一基准（判据③）。 */
        const val HOOKS_NORM = 120f

        /** 周转归一基准（判据③）。 */
        const val TURN_NORM = 40f

        /** 挂架折算权重（判据③）。 */
        const val HOOKS_WEIGHT = 0.4f

        /** 周转折算权重（判据③）。 */
        const val TURN_WEIGHT = 0.6f

        /** 顺畅度下限（判据③）。 */
        const val FLOW_MIN = 0f

        /** 顺畅度上限（判据③）。 */
        const val FLOW_MAX = 1f

        /** 积压阈值：周转严格高于该值判积压（判据④）。 */
        const val BACKLOG_GATE = 30
    }

    /** 当前藏书前室快照（不可变，外部只读）。 */
    var state: VestiariumState = VestiariumState(
        spec = VestiariumSpec(hooks = 0, turnoverPerDay = 0),
        flow = 0f,
        backlogged = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingvestiariumStage = ReadingvestiariumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingvestiariumMark = ReadingvestiariumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingvestiariumStats = ReadingvestiariumStats.Empty
        private set

    /** 当前挂架数（已钳制）。 */
    private var hooks: Int = 0

    /** 当前每日周转（已钳制）。 */
    private var turnover: Int = 0

    /** 是否已设挂架（判据⑥ Empty 口径）。 */
    private var hooksKnown: Boolean = false

    /** 当前积压标记（快照回读）。 */
    private var backlogged: Boolean = false

    /** 当前顺畅度（快照回读）。 */
    private var flow: Float = 0f

    /** 上一条原始挂架数；用于判据⑤幂等比对。 */
    private var rawHooks: Int? = null

    /** 上一条原始周转；用于判据⑤幂等比对。 */
    private var rawTurn: Int? = null

    /** 降级置位：发生过 clamped / backlogged 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingvestiariumEvent): VestiariumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingvestiariumEvent.SetHooks -> onSetHooks(event.n)
            is ReadingvestiariumEvent.SetTurnover -> onSetTurnover(event.k)
            ReadingvestiariumEvent.Reset -> onReset()
        }
    }

    private fun onSetHooks(n: Int): VestiariumState {
        if (stage == ReadingvestiariumStage.Failed) {
            return reject()
        }
        hooksKnown = true

        // 判据⑤：连续同挂架同周转幂等，早退不改状态，避免重复累加积压 / 钳制计数。
        val idempotent = rawHooks != null && rawHooks == n && rawTurn != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingvestiariumMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < HOOKS_MIN || n > HOOKS_MAX
        hooks = n.coerceIn(HOOKS_MIN, HOOKS_MAX)
        rawHooks = n

        recomputeFlow()
        backlogged = turnover > BACKLOG_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingvestiariumMark.CLAMPED
            }
            backlogged -> {
                degraded = true
                stats = stats.copy(backloggedCount = stats.backloggedCount + 1)
                lastMark = ReadingvestiariumMark.BACKLOGGED
            }
            else -> lastMark = ReadingvestiariumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTurnover(k: Int): VestiariumState {
        if (stage == ReadingvestiariumStage.Failed) {
            return reject()
        }
        // 判据⑥：未设挂架时周转上报被拒，快照保持 Empty。
        if (!hooksKnown) {
            return reject()
        }

        // 判据⑤：连续同周转同挂架幂等，早退不改状态。
        val idempotent = rawTurn != null && rawTurn == k && rawHooks != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingvestiariumMark.IDEMPOTENT
            return publish()
        }

        val clamped = k < TURN_MIN || k > TURN_MAX
        turnover = k.coerceIn(TURN_MIN, TURN_MAX)
        rawTurn = k

        recomputeFlow()
        backlogged = turnover > BACKLOG_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingvestiariumMark.CLAMPED
            }
            backlogged -> {
                degraded = true
                stats = stats.copy(backloggedCount = stats.backloggedCount + 1)
                lastMark = ReadingvestiariumMark.BACKLOGGED
            }
            else -> lastMark = ReadingvestiariumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): VestiariumState {
        hooks = 0
        turnover = 0
        hooksKnown = false
        backlogged = false
        flow = 0f
        rawHooks = null
        rawTurn = null
        degraded = false
        stage = ReadingvestiariumStage.Empty
        reason = null
        lastMark = ReadingvestiariumMark.PLAIN
        return publish()
    }

    /** 判据③：顺畅度 = min(1, 挂架/120×0.4 + 周转/40×0.6)，再钳到 [0, 1]。 */
    private fun recomputeFlow() {
        val hooksPart = hooks.toFloat() / HOOKS_NORM * HOOKS_WEIGHT
        val turnPart = turnover.toFloat() / TURN_NORM * TURN_WEIGHT
        val rawValue = hooksPart + turnPart
        flow = min(FLOW_MAX, rawValue).coerceIn(FLOW_MIN, FLOW_MAX)
    }

    private fun refreshStage() {
        if (stage == ReadingvestiariumStage.Failed) {
            return
        }
        stage = when {
            !hooksKnown -> ReadingvestiariumStage.Empty
            degraded -> ReadingvestiariumStage.Degraded
            else -> ReadingvestiariumStage.Ready
        }
    }

    private fun reject(): VestiariumState {
        lastMark = ReadingvestiariumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    /**
     * Failed 收口（预留）：本包两字段恒为 Int，不存在 NaN / 无穷大入口，当前公共事件不可达；
     * 后续若接入浮点事件，须先补有限值校验再激活本分支。
     */
    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingvestiariumStage.Failed
        lastMark = ReadingvestiariumMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): VestiariumState {
        state = VestiariumState(
            spec = VestiariumSpec(hooks = hooks, turnoverPerDay = turnover),
            flow = flow,
            backlogged = backlogged,
        )
        return state
    }
}
