package io.legado.app.core.host.readingambulatory

import io.legado.app.core.host.readingambulatory.AmbulatorySpec
import io.legado.app.core.host.readingambulatory.AmbulatoryState
import io.legado.app.core.host.readingambulatory.ReadingambulatoryEvent
import io.legado.app.core.host.readingambulatory.ReadingambulatoryMark
import io.legado.app.core.host.readingambulatory.ReadingambulatoryStage
import io.legado.app.core.host.readingambulatory.ReadingambulatoryStats
import kotlin.math.min

/**
 * 回廊状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，拱跨 / 路径钳制、
 * 顺畅折算与迷向判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① vaultBays 钳到 [4, 64]，越界计 clamped。
 * - ② pathMeters 钳到 [10, 400]，越界计 clamped。
 * - ③ ease = min(1, (64-跨)/60×0.45 + 路/400×0.55)，钳到 [0, 1]。
 * - ④ pathMeters > 320 时 disoriented=true，计 disoriented。
 * - ⑤ 同跨同路径幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / disoriented）/ Empty（未设拱跨）/ Failed。
 */
class ReadingambulatoryHost {

    private companion object {
        /** 拱跨数下限（判据①）。 */
        const val BAY_MIN = 4

        /** 拱跨数上限（判据①）。 */
        const val BAY_MAX = 64

        /** 拱跨折算基准：64 跨时拱跨项为 0（判据③）。 */
        const val BAY_BASE = 64f

        /** 拱跨归一跨度：64 到 4 差 60（判据③）。 */
        const val BAY_SPAN = 60f

        /** 拱跨项权重（判据③）。 */
        const val BAY_WEIGHT = 0.45f

        /** 路径长下限（判据②）。 */
        const val PATH_MIN = 10

        /** 路径长上限（判据②）。 */
        const val PATH_MAX = 400

        /** 路径折算基准：400 米时路径项为 1（判据③）。 */
        const val PATH_NORM = 400f

        /** 路径项权重（判据③）。 */
        const val PATH_WEIGHT = 0.55f

        /** 顺畅归一下限（判据③）。 */
        const val EASE_MIN = 0f

        /** 顺畅归一上限（判据③）。 */
        const val EASE_MAX = 1f

        /** 迷向闸门：路径长严格大于 320 米才判迷向（判据④）。 */
        const val DISORIENTED_GATE = 320
    }

    /** 当前回廊快照（不可变，外部只读）。 */
    var state: AmbulatoryState = AmbulatoryState(
        spec = AmbulatorySpec(vaultBays = BAY_MIN, pathMeters = PATH_MIN),
        ease = 0f,
        disoriented = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingambulatoryStage = ReadingambulatoryStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingambulatoryMark = ReadingambulatoryMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingambulatoryStats = ReadingambulatoryStats.Empty
        private set

    /** 当前拱跨数（已钳制）。 */
    private var bays: Int = BAY_MIN

    /** 当前绕行路径长（已钳制）。 */
    private var path: Int = PATH_MIN

    /** 是否已设拱跨（判据⑥ Empty 口径）。 */
    private var baysKnown: Boolean = false

    /** 是否已设路径；未设前不触发迷向标记，避免空数据误报。 */
    private var pathKnown: Boolean = false

    /** 当前迷向标记（快照回读）。 */
    private var disoriented: Boolean = false

    /** 当前顺畅度（快照回读）。 */
    private var ease: Float = 0f

    /** 上一条原始拱跨数；用于判据⑤幂等比对。 */
    private var rawBays: Int? = null

    /** 上一条原始路径长；用于判据⑤幂等比对。 */
    private var rawPath: Int? = null

    /** 降级置位：发生过 clamped / disoriented 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingambulatoryEvent): AmbulatoryState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingambulatoryEvent.SetBays -> onSetBays(event.n)
            is ReadingambulatoryEvent.SetPath -> onSetPath(event.n)
            ReadingambulatoryEvent.Reset -> onReset()
        }
    }

    private fun onSetBays(n: Int): AmbulatoryState {
        if (stage == ReadingambulatoryStage.Failed) {
            return reject()
        }
        baysKnown = true

        // 判据⑤：连续同跨同路径幂等，早退不改状态，避免重复累加迷向 / 钳制计数。
        val idempotent = rawBays != null && rawBays == n && rawPath != null && rawPath == path
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingambulatoryMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < BAY_MIN || n > BAY_MAX
        bays = n.coerceIn(BAY_MIN, BAY_MAX)
        rawBays = n
        rawPath = path

        recomputeEase()
        // 迷向由路径闸门判定；拱跨事件只回读快照标记，不重复累计迷向计数，避免同态双计。
        disoriented = baysKnown && path > DISORIENTED_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadingambulatoryMark.CLAMPED
        } else {
            lastMark = ReadingambulatoryMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetPath(n: Int): AmbulatoryState {
        if (stage == ReadingambulatoryStage.Failed) {
            return reject()
        }
        // 判据⑥：未设拱跨时路径上报被拒，快照保持 Empty。
        if (!baysKnown) {
            return reject()
        }
        pathKnown = true

        // 判据⑤：连续同路径同跨幂等，早退不改状态。
        val idempotent = rawBays != null && rawPath != null && rawPath == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingambulatoryMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < PATH_MIN || n > PATH_MAX
        path = n.coerceIn(PATH_MIN, PATH_MAX)
        rawPath = n

        recomputeEase()
        disoriented = path > DISORIENTED_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingambulatoryMark.CLAMPED
            }
            disoriented -> {
                degraded = true
                stats = stats.copy(disorientedCount = stats.disorientedCount + 1)
                lastMark = ReadingambulatoryMark.DISORIENTED
            }
            else -> lastMark = ReadingambulatoryMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：顺畅 = min(1, (64-跨)/60×0.45 + 路/400×0.55)，再钳到 [0, 1]。 */
    private fun recomputeEase() {
        val bayPart = (BAY_BASE - bays.toFloat()) / BAY_SPAN * BAY_WEIGHT
        val pathPart = path.toFloat() / PATH_NORM * PATH_WEIGHT
        val rawEase = bayPart + pathPart
        ease = min(EASE_MAX, rawEase.coerceIn(EASE_MIN, EASE_MAX))
    }

    private fun onReset(): AmbulatoryState {
        bays = BAY_MIN
        path = PATH_MIN
        baysKnown = false
        pathKnown = false
        disoriented = false
        ease = 0f
        rawBays = null
        rawPath = null
        degraded = false
        stage = ReadingambulatoryStage.Empty
        reason = null
        lastMark = ReadingambulatoryMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingambulatoryStage.Failed) {
            return
        }
        stage = when {
            !baysKnown -> ReadingambulatoryStage.Empty
            degraded -> ReadingambulatoryStage.Degraded
            else -> ReadingambulatoryStage.Ready
        }
    }

    private fun reject(): AmbulatoryState {
        lastMark = ReadingambulatoryMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 预留收口：本包输入恒为 Int，无非法浮点可进；保留分支与 Failed 态以对齐三包四态契约。
        reason = reasonText
        stage = ReadingambulatoryStage.Failed
        lastMark = ReadingambulatoryMark.INVALID
    }

    private fun publish(): AmbulatoryState {
        state = AmbulatoryState(
            spec = AmbulatorySpec(vaultBays = bays, pathMeters = path),
            ease = ease,
            disoriented = disoriented,
        )
        return state
    }
}
