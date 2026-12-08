package io.legado.app.core.host.readingstoa

import io.legado.app.core.host.readingstoa.ReadingstoaEvent
import io.legado.app.core.host.readingstoa.ReadingstoaMark
import io.legado.app.core.host.readingstoa.ReadingstoaStage
import io.legado.app.core.host.readingstoa.ReadingstoaStats
import io.legado.app.core.host.readingstoa.StoaSpec
import io.legado.app.core.host.readingstoa.StoaState
import kotlin.math.min

/**
 * 阅读柱廊状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，开间 / 檐高钳制、
 * 遮阳游走折算与闷热判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① bayCount 钳到 [3, 40]，越界计 clamped。
 * - ② eaveHeightMm 钳到 [2000, 8000]，越界计 clamped。
 * - ③ shadeWalk = min(1, 开间/40×0.4 + 檐高/8000×0.6)，钳到 [0, 1]。
 * - ④ eaveHeightMm < 2500 时 stuffy=true，计 stuffy。
 * - ⑤ 同开间同檐高幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / stuffy）/ Empty（未设开间）/ Failed。
 */
class ReadingstoaHost {

    private companion object {
        /** 开间数下限（判据①）。 */
        const val BAY_MIN = 3

        /** 开间数上限（判据①）。 */
        const val BAY_MAX = 40

        /** 开间折算基准：40 开间时开间项为 1（判据③）。 */
        const val BAY_BASE = 40f

        /** 开间项权重（判据③）。 */
        const val BAY_WEIGHT = 0.4f

        /** 檐高下限（毫米，判据②）。 */
        const val EAVE_MIN = 2000

        /** 檐高上限（毫米，判据②）。 */
        const val EAVE_MAX = 8000

        /** 檐高折算基准：8000mm 时檐高项为 1（判据③）。 */
        const val EAVE_BASE = 8000f

        /** 檐高项权重（判据③）。 */
        const val EAVE_WEIGHT = 0.6f

        /** 遮阳游走下限（判据③）。 */
        const val SHADE_MIN = 0f

        /** 遮阳游走上限（判据③）。 */
        const val SHADE_MAX = 1f

        /** 闷热闸门：檐高严格小于 2500mm 才计入闷热（判据④）。 */
        const val STUFFY_GATE = 2500
    }

    /** 当前柱廊快照（不可变，外部只读）。 */
    var state: StoaState = StoaState(
        spec = StoaSpec(bayCount = BAY_MIN, eaveHeightMm = EAVE_MIN),
        shadeWalk = 0f,
        stuffy = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingstoaStage = ReadingstoaStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingstoaMark = ReadingstoaMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingstoaStats = ReadingstoaStats.Empty
        private set

    /** 当前开间数（已钳制）。 */
    private var bays: Int = BAY_MIN

    /** 当前檐高（已钳制）。 */
    private var eave: Int = EAVE_MIN

    /** 是否已设开间数（判据⑥ Empty 口径）。 */
    private var baysKnown: Boolean = false

    /** 是否已设檐高；闷热判定需两维齐套（判据④）。 */
    private var eaveSet: Boolean = false

    /** 当前闷热标记（快照回读）。 */
    private var stuffy: Boolean = false

    /** 当前遮阳游走（快照回读）。 */
    private var shadeWalk: Float = 0f

    /** 上一条原始开间数；用于判据⑤幂等比对。 */
    private var rawBays: Int? = null

    /** 上一条原始檐高；用于判据⑤幂等比对。 */
    private var rawEave: Int? = null

    /** 降级置位：发生过 clamped / stuffy 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingstoaEvent): StoaState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingstoaEvent.SetBays -> onSetBays(event.n)
            is ReadingstoaEvent.SetEave -> onSetEave(event.v)
            ReadingstoaEvent.Reset -> onReset()
        }
    }

    private fun onSetBays(n: Int): StoaState {
        if (stage == ReadingstoaStage.Failed) {
            return reject()
        }
        baysKnown = true

        // 判据⑤：连同开间檐高一致幂等，早退不改状态，避免重复累加闷热 / 钳制计数。
        val idempotent = rawBays != null && rawBays == n && rawEave != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingstoaMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < BAY_MIN || n > BAY_MAX
        bays = n.coerceIn(BAY_MIN, BAY_MAX)
        rawBays = n

        recomputeShadeWalk()
        // 判据④：次维檐高未上报时不据默认零值判闷热；齐套后按 false→true 跃迁落账一次。
        val wasStuffy = stuffy
        val stuffyNow = eaveSet && eave < STUFFY_GATE
        stuffy = stuffyNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingstoaMark.CLAMPED
            }
            stuffyNow -> {
                degraded = true
                if (!wasStuffy) {
                    stats = stats.copy(stuffyCount = stats.stuffyCount + 1)
                }
                lastMark = ReadingstoaMark.STUFFY
            }
            else -> lastMark = ReadingstoaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetEave(v: Int): StoaState {
        if (stage == ReadingstoaStage.Failed) {
            return reject()
        }
        // 判据⑥：未设开间时檐高上报被拒，快照保持 Empty。
        if (!baysKnown) {
            return reject()
        }

        // 判据⑤：连同檐高开间一致幂等，早退不改状态。
        val idempotent = rawBays != null && rawEave != null && rawEave == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingstoaMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < EAVE_MIN || v > EAVE_MAX
        eave = v.coerceIn(EAVE_MIN, EAVE_MAX)
        eaveSet = true
        rawEave = v

        recomputeShadeWalk()
        val wasStuffy = stuffy
        val stuffyNow = eave < STUFFY_GATE
        stuffy = stuffyNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingstoaMark.CLAMPED
            }
            stuffyNow -> {
                degraded = true
                if (!wasStuffy) {
                    stats = stats.copy(stuffyCount = stats.stuffyCount + 1)
                }
                lastMark = ReadingstoaMark.STUFFY
            }
            else -> lastMark = ReadingstoaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：遮阳游走 = min(1, 开间/40×0.4 + 檐高/8000×0.6)，再钳到 [0, 1]。 */
    private fun recomputeShadeWalk() {
        val bayPart = bays.toFloat() / BAY_BASE * BAY_WEIGHT
        val eavePart = eave.toFloat() / EAVE_BASE * EAVE_WEIGHT
        val rawShadeWalk = bayPart + eavePart
        shadeWalk = min(SHADE_MAX, rawShadeWalk.coerceIn(SHADE_MIN, SHADE_MAX))
    }

    private fun onReset(): StoaState {
        bays = BAY_MIN
        eave = EAVE_MIN
        baysKnown = false
        eaveSet = false
        stuffy = false
        shadeWalk = 0f
        rawBays = null
        rawEave = null
        degraded = false
        stage = ReadingstoaStage.Empty
        reason = null
        lastMark = ReadingstoaMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingstoaStage.Failed) {
            return
        }
        stage = when {
            !baysKnown -> ReadingstoaStage.Empty
            degraded -> ReadingstoaStage.Degraded
            else -> ReadingstoaStage.Ready
        }
    }

    private fun reject(): StoaState {
        lastMark = ReadingstoaMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 预留收口：本包输入恒为 Int，无非法浮点可进；保留分支与 Failed 态以对齐三包四态契约。
        reason = reasonText
        stage = ReadingstoaStage.Failed
        lastMark = ReadingstoaMark.INVALID
    }

    private fun publish(): StoaState {
        state = StoaState(
            spec = StoaSpec(bayCount = bays, eaveHeightMm = eave),
            shadeWalk = shadeWalk,
            stuffy = stuffy,
        )
        return state
    }
}
