package io.legado.app.core.host.inksmaltblue2

import io.legado.app.core.host.inksmaltblue2.Inksmaltblue2Event
import io.legado.app.core.host.inksmaltblue2.Inksmaltblue2Mark
import io.legado.app.core.host.inksmaltblue2.Inksmaltblue2Stage
import io.legado.app.core.host.inksmaltblue2.Inksmaltblue2Stats
import io.legado.app.core.host.inksmaltblue2.Smaltblue2Spec
import io.legado.app.core.host.inksmaltblue2.Smaltblue2State

/**
 * 钴玻璃蓝状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，研磨度 / 钴比钳制、
 * 玻璃光泽折算与粗砺判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① mill 钳到 [0, 24]，越界计 clamped。
 * - ② cobaltRatio 钳到 [0, 1]，越界计 clamped；NaN / ±Inf 落 Failed 计 INVALID。
 * - ③ vitreous = 研磨/24×0.65 + 钴比×0.35，取 min(1) 后钳到 [0,1]。
 * - ④ cobaltRatio > 0.85f 时 gritty=true，计 gritty（0.85 不判）。
 * - ⑤ 归一后同一规格重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / gritty）/ Empty（未设研磨）/ Failed；未设研磨时钴比动作被拒。
 *
 * 幂等口径（D5）：守卫按本维原始入参 + 已设标志比对，不拿钳制后回读值比对。
 */
class InkSmaltblue2Host {

    private companion object {
        /** 研磨度下限（判据①）。 */
        const val MILL_MIN = 0

        /** 研磨度上限（判据①）。 */
        const val MILL_MAX = 24

        /** 钴比下限（判据②）。 */
        const val COBALT_MIN = 0f

        /** 钴比上限（判据②）。 */
        const val COBALT_MAX = 1f

        /** 粗砺闸门：钴比严格大于此值判 gritty（判据④）。 */
        const val GRITTY_ABOVE = 0.85f

        /** 研磨度折合玻璃光泽权重（判据③）。 */
        const val WEIGHT_MILL = 0.65f

        /** 钴比折合玻璃光泽权重（判据③）。 */
        const val WEIGHT_COBALT = 0.35f

        /** 研磨度归一分母（判据③）。 */
        const val MILL_NORM = 24f

        /** 玻璃光泽归一上限（判据③）。 */
        const val VITREOUS_MAX = 1f
    }

    /** 当前钴蓝快照（不可变，外部只读）；未设研磨时规格为零值。 */
    var state: Smaltblue2State = Smaltblue2State(
        spec = Smaltblue2Spec(mill = 0, cobaltRatio = 0f),
        vitreous = 0f,
        gritty = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Inksmaltblue2Stage = Inksmaltblue2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Inksmaltblue2Mark = Inksmaltblue2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Inksmaltblue2Stats = Inksmaltblue2Stats.Empty
        private set

    /** 当前归一后的研磨度。 */
    private var mill: Int = 0

    /** 研磨度是否已设置；未设置落 Empty（判据⑥）。 */
    private var millSet: Boolean = false

    /** 当前归一后的钴比。 */
    private var cobalt: Float = 0f

    /** 钴比是否已设置；未设置前不触发光泽折算与粗砺判定（边界守卫）。 */
    private var cobaltSet: Boolean = false

    /** 当前玻璃光泽折算值。 */
    private var vitreous: Float = 0f

    /** 当前是否粗砺。 */
    private var gritty: Boolean = false

    /** 上一条原始研磨度；幂等守卫按 raw 入参比对（判据⑤）。 */
    private var lastRawMill: Int? = null

    /** 上一条原始钴比；幂等守卫按 raw 入参比对（判据⑤）。 */
    private var lastRawCobalt: Float? = null

    /** 降级置位：发生过 clamped / gritty 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Inksmaltblue2Event): Smaltblue2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Inksmaltblue2Event.SetMill -> onSetMill(event.n)
            is Inksmaltblue2Event.SetCobalt -> onSetCobalt(event.v)
            Inksmaltblue2Event.Reset -> onReset()
        }
    }

    private fun onSetMill(n: Int): Smaltblue2State {
        if (stage == Inksmaltblue2Stage.Failed) {
            return reject()
        }
        val clamped = n < MILL_MIN || n > MILL_MAX
        // 判据⑤：本维 raw 入参 + 两维已设标志才判幂等。
        if (millSet && lastRawMill != null && n == lastRawMill && cobaltSet) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inksmaltblue2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        mill = n.coerceIn(MILL_MIN, MILL_MAX)
        millSet = true
        lastRawMill = n
        val wasGritty = gritty
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (gritty) {
            degraded = true
            if (!wasGritty) {
                stats = stats.copy(grittyCount = stats.grittyCount + 1)
            }
        }
        lastMark = when {
            gritty -> Inksmaltblue2Mark.GRITTY
            clamped -> Inksmaltblue2Mark.CLAMPED
            else -> Inksmaltblue2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetCobalt(v: Float): Smaltblue2State {
        if (stage == Inksmaltblue2Stage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("钴比含非有限浮点值：$v")
            return state
        }
        // 判据⑥：未设研磨时钴比动作被拒，快照保持空态。
        if (!millSet) {
            return reject()
        }
        val clamped = v < COBALT_MIN || v > COBALT_MAX
        // 判据⑤：本维 raw 入参 + 两维已设标志才判幂等。
        if (cobaltSet && lastRawCobalt != null && v == lastRawCobalt && millSet) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Inksmaltblue2Mark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        cobalt = v.coerceIn(COBALT_MIN, COBALT_MAX)
        cobaltSet = true
        lastRawCobalt = v
        val wasGritty = gritty
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (gritty) {
            degraded = true
            if (!wasGritty) {
                stats = stats.copy(grittyCount = stats.grittyCount + 1)
            }
        }
        lastMark = when {
            gritty -> Inksmaltblue2Mark.GRITTY
            clamped -> Inksmaltblue2Mark.CLAMPED
            else -> Inksmaltblue2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 玻璃光泽 = min(1, 研磨/24×0.65 + 钴比×0.35)；粗砺 = 钴比 > 0.85（判据③④）。 */
    private fun recompute() {
        if (!millSet) {
            vitreous = 0f
            gritty = false
            return
        }
        // W586 教训：第二字段未设前不回读粗砺判定，避免拿默认值误判。
        if (!cobaltSet) {
            vitreous = 0f
            gritty = false
            return
        }
        val millPart = mill.toFloat() / MILL_NORM * WEIGHT_MILL
        val cobaltPart = cobalt * WEIGHT_COBALT
        val raw = millPart + cobaltPart
        vitreous = minOf(VITREOUS_MAX, raw).coerceIn(0f, VITREOUS_MAX)
        gritty = cobalt > GRITTY_ABOVE
    }

    private fun onReset(): Smaltblue2State {
        mill = 0
        millSet = false
        cobalt = 0f
        cobaltSet = false
        vitreous = 0f
        gritty = false
        lastRawMill = null
        lastRawCobalt = null
        degraded = false
        stage = Inksmaltblue2Stage.Empty
        reason = null
        lastMark = Inksmaltblue2Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Inksmaltblue2Stage.Failed) {
            return
        }
        stage = when {
            !millSet -> Inksmaltblue2Stage.Empty
            degraded -> Inksmaltblue2Stage.Degraded
            else -> Inksmaltblue2Stage.Ready
        }
    }

    private fun reject(): Smaltblue2State {
        lastMark = Inksmaltblue2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = Inksmaltblue2Stage.Failed
        lastMark = Inksmaltblue2Mark.INVALID
    }

    private fun publish(): Smaltblue2State {
        state = Smaltblue2State(
            spec = Smaltblue2Spec(mill = mill, cobaltRatio = cobalt),
            vitreous = vitreous,
            gritty = gritty,
        )
        return state
    }
}
