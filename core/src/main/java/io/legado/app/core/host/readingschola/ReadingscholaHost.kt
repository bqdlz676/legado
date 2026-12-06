package io.legado.app.core.host.readingschola

import io.legado.app.core.host.readingschola.ScholaSpec
import io.legado.app.core.host.readingschola.ScholaState
import io.legado.app.core.host.readingschola.ReadingscholaEvent
import io.legado.app.core.host.readingschola.ReadingscholaMark
import io.legado.app.core.host.readingschola.ReadingscholaStage
import io.legado.app.core.host.readingschola.ReadingscholaStats
import kotlin.math.min

/**
 * 学园状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，讲席 / 轮次钳制、
 * 秩序折算与嘈杂判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① lecterns 钳到 [1, 60]，越界计 clamped。
 * - ② sweepingRounds 钳到 [0, 12]，越界计 clamped。
 * - ③ order = min(1, 席/60×0.4 + 轮/12×0.6)，钳到 [0, 1]。
 * - ④ lecterns > 45 时 noisy=true，计 noisy。
 * - ⑤ 同席同轮幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / noisy）/ Empty（未设讲席）/ Failed。
 */
class ReadingscholaHost {

    private companion object {
        /** 讲席数下限（判据①）。 */
        const val LECTERN_MIN = 1

        /** 讲席数上限（判据①）。 */
        const val LECTERN_MAX = 60

        /** 讲席折算基准：60 席时讲席项为 1（判据③）。 */
        const val LECTERN_BASE = 60f

        /** 讲席项权重（判据③）。 */
        const val LECTERN_WEIGHT = 0.4f

        /** 洒扫轮次下限（判据②）。 */
        const val SWEEP_MIN = 0

        /** 洒扫轮次上限（判据②）。 */
        const val SWEEP_MAX = 12

        /** 轮次折算基准：12 轮时轮次项为 1（判据③）。 */
        const val SWEEP_BASE = 12f

        /** 轮次项权重（判据③）。 */
        const val SWEEP_WEIGHT = 0.6f

        /** 秩序归一下限（判据③）。 */
        const val ORDER_MIN = 0f

        /** 秩序归一上限（判据③）。 */
        const val ORDER_MAX = 1f

        /** 嘈杂闸门：讲席数严格大于 45 才判嘈杂（判据④）。 */
        const val NOISY_GATE = 45
    }

    /** 当前学园快照（不可变，外部只读）。 */
    var state: ScholaState = ScholaState(
        spec = ScholaSpec(lecterns = LECTERN_MIN, sweepingRounds = SWEEP_MIN),
        order = 0f,
        noisy = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingscholaStage = ReadingscholaStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingscholaMark = ReadingscholaMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingscholaStats = ReadingscholaStats.Empty
        private set

    /** 当前讲席数（已钳制）。 */
    private var lecterns: Int = LECTERN_MIN

    /** 当前洒扫轮次（已钳制）。 */
    private var sweeps: Int = SWEEP_MIN

    /** 是否已设讲席（判据⑥ Empty 口径）。 */
    private var lecternsKnown: Boolean = false

    /** 是否已设轮次；未设前不触发嘈杂标记，避免空数据误报。 */
    private var sweepsKnown: Boolean = false

    /** 当前嘈杂标记（快照回读）。 */
    private var noisy: Boolean = false

    /** 当前研读秩序度（快照回读）。 */
    private var order: Float = 0f

    /** 上一条原始讲席数；用于判据⑤幂等比对。 */
    private var rawLecterns: Int? = null

    /** 上一条原始轮次；用于判据⑤幂等比对。 */
    private var rawSweeps: Int? = null

    /** 降级置位：发生过 clamped / noisy 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingscholaEvent): ScholaState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingscholaEvent.SetLecterns -> onSetLecterns(event.n)
            is ReadingscholaEvent.SetSweeps -> onSetSweeps(event.r)
            ReadingscholaEvent.Reset -> onReset()
        }
    }

    private fun onSetLecterns(n: Int): ScholaState {
        if (stage == ReadingscholaStage.Failed) {
            return reject()
        }
        lecternsKnown = true

        // 判据⑤：连续同席同轮幂等，早退不改状态，避免重复累加嘈杂 / 钳制计数。
        val idempotent = rawLecterns != null && rawLecterns == n && rawSweeps != null && rawSweeps == sweeps
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingscholaMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < LECTERN_MIN || n > LECTERN_MAX
        lecterns = n.coerceIn(LECTERN_MIN, LECTERN_MAX)
        rawLecterns = n
        rawSweeps = sweeps

        recomputeOrder()
        // 嘈杂由讲席闸门判定；轮次事件只回读快照标记，不重复累计嘈杂计数，避免同态双计。
        noisy = lecterns > NOISY_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingscholaMark.CLAMPED
            }
            noisy -> {
                degraded = true
                stats = stats.copy(noisyCount = stats.noisyCount + 1)
                lastMark = ReadingscholaMark.NOISY
            }
            else -> lastMark = ReadingscholaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetSweeps(r: Int): ScholaState {
        if (stage == ReadingscholaStage.Failed) {
            return reject()
        }
        // 判据⑥：未设讲席时轮次上报被拒，快照保持 Empty。
        if (!lecternsKnown) {
            return reject()
        }
        sweepsKnown = true

        // 判据⑤：连续同轮同席幂等，早退不改状态。
        val idempotent = rawLecterns != null && rawSweeps != null && rawSweeps == r
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingscholaMark.IDEMPOTENT
            return publish()
        }

        val clamped = r < SWEEP_MIN || r > SWEEP_MAX
        sweeps = r.coerceIn(SWEEP_MIN, SWEEP_MAX)
        rawSweeps = r

        recomputeOrder()
        noisy = lecternsKnown && lecterns > NOISY_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadingscholaMark.CLAMPED
        } else {
            lastMark = ReadingscholaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：秩序 = min(1, 席/60×0.4 + 轮/12×0.6)，再钳到 [0, 1]。 */
    private fun recomputeOrder() {
        val lecternPart = lecterns.toFloat() / LECTERN_BASE * LECTERN_WEIGHT
        val sweepPart = sweeps.toFloat() / SWEEP_BASE * SWEEP_WEIGHT
        val rawOrder = lecternPart + sweepPart
        order = min(ORDER_MAX, rawOrder.coerceIn(ORDER_MIN, ORDER_MAX))
    }

    private fun onReset(): ScholaState {
        lecterns = LECTERN_MIN
        sweeps = SWEEP_MIN
        lecternsKnown = false
        sweepsKnown = false
        noisy = false
        order = 0f
        rawLecterns = null
        rawSweeps = null
        degraded = false
        stage = ReadingscholaStage.Empty
        reason = null
        lastMark = ReadingscholaMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingscholaStage.Failed) {
            return
        }
        stage = when {
            !lecternsKnown -> ReadingscholaStage.Empty
            degraded -> ReadingscholaStage.Degraded
            else -> ReadingscholaStage.Ready
        }
    }

    private fun reject(): ScholaState {
        lastMark = ReadingscholaMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 预留收口：本包输入恒为 Int，无非法浮点可进；保留分支与 Failed 态以对齐三包四态契约。
        reason = reasonText
        stage = ReadingscholaStage.Failed
        lastMark = ReadingscholaMark.INVALID
    }

    private fun publish(): ScholaState {
        state = ScholaState(
            spec = ScholaSpec(lecterns = lecterns, sweepingRounds = sweeps),
            order = order,
            noisy = noisy,
        )
        return state
    }
}
