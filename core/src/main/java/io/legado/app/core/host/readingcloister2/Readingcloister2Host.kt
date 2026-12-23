package io.legado.app.core.host.readingcloister2

import io.legado.app.core.host.readingcloister2.Cloister2Spec
import io.legado.app.core.host.readingcloister2.Cloister2State
import io.legado.app.core.host.readingcloister2.Readingcloister2Event
import io.legado.app.core.host.readingcloister2.Readingcloister2Mark
import io.legado.app.core.host.readingcloister2.Readingcloister2Stage
import io.legado.app.core.host.readingcloister2.Readingcloister2Stats
import kotlin.math.min

/**
 * 阅读双廊状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，廊距 / 连桥数钳制、
 * 连通度折算与绕远判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① corridorGapDp 钳到 [400, 2000]，越界计 clamped。
 * - ② bridgeCount 钳到 [0, 6]，越界计 clamped。
 * - ③ connectivity = min(1, bridgeCount/6 × 0.7 + (1 − corridorGapDp/2000) × 0.3)，钳到 [0, 1]。
 * - ④ connectivity < 0.25 时 detour=true，计 detour。
 * - ⑤ 同廊距同桥数幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / detour）/ Empty（未设廊距）/ Failed。
 */
class Readingcloister2Host {

    private companion object {
        /** 廊距下限（dp，判据①）。 */
        const val GAP_MIN = 400f

        /** 廊距上限（dp，判据①）。 */
        const val GAP_MAX = 2000f

        /** 连桥数下限（判据②）。 */
        const val BRIDGE_MIN = 0

        /** 连桥数上限（判据②）。 */
        const val BRIDGE_MAX = 6

        /** 连桥满档基准：6 桥时桥数比为 1（判据③）。 */
        const val BRIDGE_BASE = 6f

        /** 连桥项权重（判据③）。 */
        const val BRIDGE_WEIGHT = 0.7f

        /** 廊距满档基准：2000dp 时间距比为 1（判据③）。 */
        const val GAP_BASE = 2000f

        /** 廊距项权重（判据③）。 */
        const val GAP_WEIGHT = 0.3f

        /** 连通度下限（判据③）。 */
        const val CONN_MIN = 0f

        /** 连通度上限（判据③）。 */
        const val CONN_MAX = 1f

        /** 绕远闸门：连通度严格小于 0.25 才绕远（判据④）。 */
        const val DETOUR_GATE = 0.25f
    }

    /** 当前双廊快照（不可变，外部只读）。 */
    var state: Cloister2State = Cloister2State(
        spec = Cloister2Spec(corridorGapDp = GAP_MAX, bridgeCount = 0),
        connectivity = 0f,
        detour = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Readingcloister2Stage = Readingcloister2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Readingcloister2Mark = Readingcloister2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Readingcloister2Stats = Readingcloister2Stats.Empty
        private set

    /** 当前双廊间距（已钳制）。 */
    private var gapDp: Float = GAP_MAX

    /** 当前连桥数（已钳制）。 */
    private var bridgeCount: Int = 0

    /** 是否已设廊距（判据⑥ Empty 口径）。 */
    private var gapKnown: Boolean = false

    /** 是否已设连桥数；未设前默认 0 桥不触发绕远标记，避免空数据误报。 */
    private var bridgesKnown: Boolean = false

    /** 当前绕远标记（快照回读）。 */
    private var detour: Boolean = false

    /** 当前连通度（快照回读）。 */
    private var connectivity: Float = 0f

    /** 上一条原始廊距；用于判据⑤幂等比对。 */
    private var rawGap: Float? = null

    /** 上一条原始桥数；用于判据⑤幂等比对。 */
    private var rawBridges: Int? = null

    /** 降级置位：发生过 clamped / detour 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Readingcloister2Event): Cloister2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Readingcloister2Event.SetGap -> onSetGap(event.g)
            is Readingcloister2Event.SetBridges -> onSetBridges(event.n)
            Readingcloister2Event.Reset -> onReset()
        }
    }

    private fun onSetGap(g: Float): Cloister2State {
        if (stage == Readingcloister2Stage.Failed) {
            return reject()
        }
        if (g.isNaN() || g.isInfinite()) {
            fail("双廊间距非有限值：$g")
            return state
        }
        gapKnown = true

        // 判据⑤：连续同廊距同桥数幂等，早退不改状态，避免重复累加绕远 / 钳制计数。
        val idempotent = rawGap != null && rawGap == g && rawBridges != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Readingcloister2Mark.IDEMPOTENT
            return publish()
        }

        val clamped = g < GAP_MIN || g > GAP_MAX
        gapDp = g.coerceIn(GAP_MIN, GAP_MAX)
        rawGap = g

        recomputeConnectivity()
        // 绕远由连通度判定：廊距事件只回读快照标记，不重复累计绕远计数，避免同态双计。
        detour = bridgesKnown && connectivity < DETOUR_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = Readingcloister2Mark.CLAMPED
        } else {
            lastMark = Readingcloister2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetBridges(n: Int): Cloister2State {
        if (stage == Readingcloister2Stage.Failed) {
            return reject()
        }
        // 判据⑥：未设廊距时连桥数上报被拒，快照保持 Empty。
        if (!gapKnown) {
            return reject()
        }
        bridgesKnown = true

        // 判据⑤：连续同桥数同廊距幂等，早退不改状态。
        val idempotent = rawGap != null && rawBridges != null && rawBridges == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Readingcloister2Mark.IDEMPOTENT
            return publish()
        }

        val clamped = n < BRIDGE_MIN || n > BRIDGE_MAX
        bridgeCount = n.coerceIn(BRIDGE_MIN, BRIDGE_MAX)
        rawBridges = n

        recomputeConnectivity()
        detour = connectivity < DETOUR_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = Readingcloister2Mark.CLAMPED
            }
            detour -> {
                degraded = true
                stats = stats.copy(detourCount = stats.detourCount + 1)
                lastMark = Readingcloister2Mark.DETOUR
            }
            else -> lastMark = Readingcloister2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：连通度 = min(1, 桥/6×0.7 + (1 − 廊距/2000)×0.3)，再钳到 [0, 1]。 */
    private fun recomputeConnectivity() {
        val bridgePart = bridgeCount.toFloat() / BRIDGE_BASE * BRIDGE_WEIGHT
        val gapPart = (1f - gapDp / GAP_BASE) * GAP_WEIGHT
        val rawConnectivity = bridgePart + gapPart
        connectivity = min(CONN_MAX, rawConnectivity.coerceIn(CONN_MIN, CONN_MAX))
    }

    private fun onReset(): Cloister2State {
        gapDp = GAP_MAX
        bridgeCount = 0
        gapKnown = false
        bridgesKnown = false
        detour = false
        connectivity = 0f
        rawGap = null
        rawBridges = null
        degraded = false
        stage = Readingcloister2Stage.Empty
        reason = null
        lastMark = Readingcloister2Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Readingcloister2Stage.Failed) {
            return
        }
        stage = when {
            !gapKnown -> Readingcloister2Stage.Empty
            degraded -> Readingcloister2Stage.Degraded
            else -> Readingcloister2Stage.Ready
        }
    }

    private fun reject(): Cloister2State {
        lastMark = Readingcloister2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = Readingcloister2Stage.Failed
        lastMark = Readingcloister2Mark.INVALID
    }

    private fun publish(): Cloister2State {
        state = Cloister2State(
            spec = Cloister2Spec(corridorGapDp = gapDp, bridgeCount = bridgeCount),
            connectivity = connectivity,
            detour = detour,
        )
        return state
    }
}
