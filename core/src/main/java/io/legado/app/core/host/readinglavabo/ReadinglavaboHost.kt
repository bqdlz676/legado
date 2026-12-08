package io.legado.app.core.host.readinglavabo

import io.legado.app.core.host.readinglavabo.LavaboSpec
import io.legado.app.core.host.readinglavabo.LavaboState
import io.legado.app.core.host.readinglavabo.ReadinglavaboEvent
import io.legado.app.core.host.readinglavabo.ReadinglavaboMark
import io.legado.app.core.host.readinglavabo.ReadinglavaboStage
import io.legado.app.core.host.readinglavabo.ReadinglavaboStats
import kotlin.math.min

/**
 * 洗手所状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，盆位 / 流速钳制、
 * 便利折算与积水判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① basins 钳到 [1, 12]，越界计 clamped。
 * - ② flowRate 钳到 [0, 3]，越界计 clamped。
 * - ③ convenience = min(1, 盆/12×0.4 + 流/3×0.6)，钳到 [0, 1]。
 * - ④ flowRate < 0.3 时 pooling=true，计 pooling。
 * - ⑤ 同位同速幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / pooling）/ Empty（未设盆位）/ Failed。
 */
class ReadinglavaboHost {

    private companion object {
        /** 盆位下限（判据①）。 */
        const val BASIN_MIN = 1

        /** 盆位上限（判据①）。 */
        const val BASIN_MAX = 12

        /** 盆位归一基准：12 盆满幅（判据③）。 */
        const val BASIN_BASE = 12f

        /** 盆位项权重（判据③）。 */
        const val BASIN_WEIGHT = 0.4f

        /** 流速下限（判据②）。 */
        const val FLOW_MIN = 0f

        /** 流速上限（判据②）。 */
        const val FLOW_MAX = 3f

        /** 流速归一基准：3 满幅（判据③）。 */
        const val FLOW_BASE = 3f

        /** 流速项权重（判据③）。 */
        const val FLOW_WEIGHT = 0.6f

        /** 便利归一下限（判据③）。 */
        const val CONV_MIN = 0f

        /** 便利归一上限（判据③）。 */
        const val CONV_MAX = 1f

        /** 积水闸门：流速严格小于 0.3 才判积水（判据④）。 */
        const val POOLING_GATE = 0.3f
    }

    /** 当前洗手所快照（不可变，外部只读）。 */
    var state: LavaboState = LavaboState(
        spec = LavaboSpec(basins = BASIN_MIN, flowRate = FLOW_MIN),
        convenience = 0f,
        pooling = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadinglavaboStage = ReadinglavaboStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadinglavaboMark = ReadinglavaboMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadinglavaboStats = ReadinglavaboStats.Empty
        private set

    /** 当前盆位数（已钳制）。 */
    private var basins: Int = BASIN_MIN

    /** 当前水面流速（已钳制）。 */
    private var flow: Float = FLOW_MIN

    /** 是否已设盆位（判据⑥ Empty 口径）。 */
    private var basinsKnown: Boolean = false

    /** 是否已设流速；未设前不触发积水标记，避免空数据误报。 */
    private var flowKnown: Boolean = false

    /** 当前积水标记（快照回读）。 */
    private var pooling: Boolean = false

    /** 当前净手便利度（快照回读）。 */
    private var convenience: Float = 0f

    /** 上一条原始盆位；用于判据⑤幂等比对。 */
    private var rawBasins: Int? = null

    /** 上一条原始流速；用于判据⑤幂等比对。 */
    private var rawFlow: Float? = null

    /** 降级置位：发生过 clamped / pooling 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadinglavaboEvent): LavaboState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadinglavaboEvent.SetBasins -> onSetBasins(event.n)
            is ReadinglavaboEvent.SetFlow -> onSetFlow(event.v)
            ReadinglavaboEvent.Reset -> onReset()
        }
    }

    private fun onSetBasins(n: Int): LavaboState {
        if (stage == ReadinglavaboStage.Failed) {
            return reject()
        }

        // 判据⑤：连续同位同速幂等，早退不改状态，避免重复累加积水 / 钳制计数。
        val idempotent = rawBasins != null && rawBasins == n && rawFlow != null && rawFlow == flow
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadinglavaboMark.IDEMPOTENT
            return publish()
        }

        basinsKnown = true
        val clamped = n < BASIN_MIN || n > BASIN_MAX
        basins = n.coerceIn(BASIN_MIN, BASIN_MAX)
        rawBasins = n
        rawFlow = flow

        recomputeConvenience()
        // 积水由流速闸门判定；盆位事件只回读快照标记，不重复累计积水计数，避免同态双计。
        pooling = flowKnown && flow < POOLING_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadinglavaboMark.CLAMPED
        } else {
            lastMark = ReadinglavaboMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetFlow(v: Float): LavaboState {
        if (stage == ReadinglavaboStage.Failed) {
            return reject()
        }
        // 判据⑥：未设盆位时流速上报被拒，快照保持 Empty。
        if (!basinsKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("水面流速非有限值：$v")
            return state
        }

        // 判据⑤：连续同速同位幂等，早退不改状态。
        val idempotent = rawFlow != null && rawFlow == v && rawBasins != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadinglavaboMark.IDEMPOTENT
            return publish()
        }

        flowKnown = true
        val clamped = v < FLOW_MIN || v > FLOW_MAX
        flow = v.coerceIn(FLOW_MIN, FLOW_MAX)
        rawFlow = v

        recomputeConvenience()
        pooling = flow < POOLING_GATE
        // 钳制与积水两条判定独立分别累计；主标记只记一个（钳制优先）。
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (pooling) {
            degraded = true
            stats = stats.copy(poolingCount = stats.poolingCount + 1)
        }
        lastMark = when {
            clamped -> ReadinglavaboMark.CLAMPED
            pooling -> ReadinglavaboMark.POOLING
            else -> ReadinglavaboMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：便利 = min(1, 盆/12×0.4 + 流/3×0.6)，再钳到 [0, 1]。 */
    private fun recomputeConvenience() {
        val basinPart = basins.toFloat() / BASIN_BASE * BASIN_WEIGHT
        val flowPart = flow / FLOW_BASE * FLOW_WEIGHT
        val rawConv = basinPart + flowPart
        convenience = min(CONV_MAX, rawConv.coerceIn(CONV_MIN, CONV_MAX))
    }

    private fun onReset(): LavaboState {
        basins = BASIN_MIN
        flow = FLOW_MIN
        basinsKnown = false
        flowKnown = false
        pooling = false
        convenience = 0f
        rawBasins = null
        rawFlow = null
        degraded = false
        stage = ReadinglavaboStage.Empty
        reason = null
        lastMark = ReadinglavaboMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadinglavaboStage.Failed) {
            return
        }
        stage = when {
            !basinsKnown -> ReadinglavaboStage.Empty
            degraded -> ReadinglavaboStage.Degraded
            else -> ReadinglavaboStage.Ready
        }
    }

    private fun reject(): LavaboState {
        lastMark = ReadinglavaboMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ReadinglavaboStage.Failed
        lastMark = ReadinglavaboMark.INVALID
    }

    private fun publish(): LavaboState {
        state = LavaboState(
            spec = LavaboSpec(basins = basins, flowRate = flow),
            convenience = convenience,
            pooling = pooling,
        )
        return state
    }
}
