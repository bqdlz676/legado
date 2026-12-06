package io.legado.app.core.host.shelfmetope

import io.legado.app.core.host.shelfmetope.MetopeSpec
import io.legado.app.core.host.shelfmetope.MetopeState
import io.legado.app.core.host.shelfmetope.ShelfmetopeEvent
import io.legado.app.core.host.shelfmetope.ShelfmetopeMark
import io.legado.app.core.host.shelfmetope.ShelfmetopeStage
import io.legado.app.core.host.shelfmetope.ShelfmetopeStats
import kotlin.math.min

/**
 * 间板状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，板宽 / 深度钳制、
 * 立面节奏折算与空洞判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① panelWidthMm 钳到 [40, 900]，越界计 clamped。
 * - ② reliefDepthMm 钳到 [0, 60]，越界计 clamped。
 * - ③ rhythm = min(1, 宽/900×0.55 + 深/60×0.45)，钳到 [0, 1]。
 * - ④ reliefDepthMm < 5 时 hollow=true，计 hollow。
 * - ⑤ 同板宽同深度幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / hollow）/ Empty（未设板宽）/ Failed。
 */
class ShelfmetopeHost {

    private companion object {
        /** 板宽下限（毫米，判据①）。 */
        const val WIDTH_MIN = 40f

        /** 板宽上限（毫米，判据①）。 */
        const val WIDTH_MAX = 900f

        /** 板宽折算基准：900 毫米时板宽项为满幅（判据③）。 */
        const val WIDTH_BASE = 900f

        /** 板宽项权重（判据③）。 */
        const val WIDTH_WEIGHT = 0.55f

        /** 浮雕深度下限（毫米，判据②）。 */
        const val DEPTH_MIN = 0f

        /** 浮雕深度上限（毫米，判据②）。 */
        const val DEPTH_MAX = 60f

        /** 深度折算基准：60 毫米时深度项为满幅（判据③）。 */
        const val DEPTH_BASE = 60f

        /** 深度项权重（判据③）。 */
        const val DEPTH_WEIGHT = 0.45f

        /** 节奏归一下限（判据③）。 */
        const val RHYTHM_MIN = 0f

        /** 节奏归一上限（判据③）。 */
        const val RHYTHM_MAX = 1f

        /** 空洞闸门：浮雕深度严格小于 5 毫米才判空洞（判据④）。 */
        const val HOLLOW_GATE = 5f
    }

    /** 当前间板快照（不可变，外部只读）。 */
    var state: MetopeState = MetopeState(
        spec = MetopeSpec(panelWidthMm = WIDTH_MIN, reliefDepthMm = DEPTH_MIN),
        rhythm = 0f,
        hollow = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfmetopeStage = ShelfmetopeStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfmetopeMark = ShelfmetopeMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfmetopeStats = ShelfmetopeStats.Empty
        private set

    /** 当前板宽（已钳制）。 */
    private var width: Float = WIDTH_MIN

    /** 当前浮雕深度（已钳制）。 */
    private var depth: Float = DEPTH_MIN

    /** 是否已设板宽（判据⑥ Empty 口径）。 */
    private var widthKnown: Boolean = false

    /** 是否已设深度；未设前不触发空洞标记，避免空数据误报。 */
    private var depthKnown: Boolean = false

    /** 当前空洞标记（快照回读）。 */
    private var hollow: Boolean = false

    /** 当前立面节奏（快照回读）。 */
    private var rhythm: Float = 0f

    /** 上一条原始板宽；用于判据⑤幂等比对。 */
    private var rawWidth: Float? = null

    /** 上一条原始深度；用于判据⑤幂等比对。 */
    private var rawDepth: Float? = null

    /** 降级置位：发生过 clamped / hollow 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfmetopeEvent): MetopeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfmetopeEvent.SetWidth -> onSetWidth(event.v)
            is ShelfmetopeEvent.SetDepth -> onSetDepth(event.v)
            ShelfmetopeEvent.Reset -> onReset()
        }
    }

    private fun onSetWidth(v: Float): MetopeState {
        if (stage == ShelfmetopeStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("板宽非有限值：$v")
            return state
        }
        widthKnown = true

        // 判据⑤：连续同板宽同深度幂等，早退不改状态，避免重复累加空洞 / 钳制计数。
        val idempotent = rawWidth != null && rawWidth == v && rawDepth != null && rawDepth == depth
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfmetopeMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < WIDTH_MIN || v > WIDTH_MAX
        width = v.coerceIn(WIDTH_MIN, WIDTH_MAX)
        rawWidth = v
        rawDepth = depth

        recomputeRhythm()
        // 空洞由深度闸门判定；板宽事件只回读快照标记，不重复累计空洞计数，避免同态双计。
        hollow = depthKnown && depth < HOLLOW_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfmetopeMark.CLAMPED
            }
            hollow -> {
                degraded = true
                stats = stats.copy(hollowCount = stats.hollowCount + 1)
                lastMark = ShelfmetopeMark.HOLLOW
            }
            else -> lastMark = ShelfmetopeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetDepth(v: Float): MetopeState {
        if (stage == ShelfmetopeStage.Failed) {
            return reject()
        }
        // 判据⑥：未设板宽时深度上报被拒，快照保持 Empty。
        if (!widthKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("浮雕深度非有限值：$v")
            return state
        }
        depthKnown = true

        // 判据⑤：连续同深度同板宽幂等，早退不改状态。
        val idempotent = rawDepth != null && rawDepth == v && rawWidth != null && rawWidth == width
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfmetopeMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < DEPTH_MIN || v > DEPTH_MAX
        depth = v.coerceIn(DEPTH_MIN, DEPTH_MAX)
        rawDepth = v

        recomputeRhythm()
        hollow = depth < HOLLOW_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ShelfmetopeMark.CLAMPED
        } else if (hollow) {
            degraded = true
            stats = stats.copy(hollowCount = stats.hollowCount + 1)
            lastMark = ShelfmetopeMark.HOLLOW
        } else {
            lastMark = ShelfmetopeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：节奏 = min(1, 宽/900×0.55 + 深/60×0.45)，再钳到 [0, 1]。 */
    private fun recomputeRhythm() {
        val widthPart = width / WIDTH_BASE * WIDTH_WEIGHT
        val depthPart = depth / DEPTH_BASE * DEPTH_WEIGHT
        val rawRhythm = widthPart + depthPart
        rhythm = min(RHYTHM_MAX, rawRhythm.coerceIn(RHYTHM_MIN, RHYTHM_MAX))
    }

    private fun onReset(): MetopeState {
        width = WIDTH_MIN
        depth = DEPTH_MIN
        widthKnown = false
        depthKnown = false
        hollow = false
        rhythm = 0f
        rawWidth = null
        rawDepth = null
        degraded = false
        stage = ShelfmetopeStage.Empty
        reason = null
        lastMark = ShelfmetopeMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfmetopeStage.Failed) {
            return
        }
        stage = when {
            !widthKnown -> ShelfmetopeStage.Empty
            degraded -> ShelfmetopeStage.Degraded
            else -> ShelfmetopeStage.Ready
        }
    }

    private fun reject(): MetopeState {
        lastMark = ShelfmetopeMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfmetopeStage.Failed
        lastMark = ShelfmetopeMark.INVALID
    }

    private fun publish(): MetopeState {
        state = MetopeState(
            spec = MetopeSpec(panelWidthMm = width, reliefDepthMm = depth),
            rhythm = rhythm,
            hollow = hollow,
        )
        return state
    }
}
