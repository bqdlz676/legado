package io.legado.app.core.host.shelfanta

import io.legado.app.core.host.shelfanta.AntaSpec
import io.legado.app.core.host.shelfanta.AntaState
import io.legado.app.core.host.shelfanta.ShelfantaEvent
import io.legado.app.core.host.shelfanta.ShelfantaMark
import io.legado.app.core.host.shelfanta.ShelfantaStage
import io.legado.app.core.host.shelfanta.ShelfantaStats
import kotlin.math.min

/**
 * 壁柱端头状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，端宽 / 收分率钳制、
 * 立面收口折算与碰撞判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① endWidthMm 钳到 [20, 260]，越界计 clamped。
 * - ② taperRatio 钳到 [0, 0.6]，越界计 clamped。
 * - ③ closure = min(1, 端宽/260×0.6 + (1−收分率)×0.4)，钳到 [0, 1]。
 * - ④ taperRatio > 0.45 时 collided=true，计 collided。
 * - ⑤ 同宽同率幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / collided）/ Empty（未设端宽）/ Failed。
 */
class ShelfantaHost {

    private companion object {
        /** 端宽下限（毫米，判据①）。 */
        const val WIDTH_MIN = 20f

        /** 端宽上限（毫米，判据①）。 */
        const val WIDTH_MAX = 260f

        /** 端宽折算基准：260mm 时端宽项为 1（判据③）。 */
        const val WIDTH_BASE = 260f

        /** 端宽项权重（判据③）。 */
        const val WIDTH_WEIGHT = 0.6f

        /** 收分率下限（判据②）。 */
        const val TAPER_MIN = 0f

        /** 收分率上限（判据②）。 */
        const val TAPER_MAX = 0.6f

        /** 收分项权重（判据③）。 */
        const val TAPER_WEIGHT = 0.4f

        /** 收口下限（判据③）。 */
        const val CLOSURE_MIN = 0f

        /** 收口上限（判据③）。 */
        const val CLOSURE_MAX = 1f

        /** 碰撞闸门：收分率严格大于 0.45 才计入碰撞（判据④）。 */
        const val COLLIDE_GATE = 0.45f
    }

    /** 当前壁柱端头快照（不可变，外部只读）。 */
    var state: AntaState = AntaState(
        spec = AntaSpec(endWidthMm = WIDTH_MIN, taperRatio = TAPER_MIN),
        closure = 0f,
        collided = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfantaStage = ShelfantaStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfantaMark = ShelfantaMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfantaStats = ShelfantaStats.Empty
        private set

    /** 当前端宽（已钳制）。 */
    private var width: Float = WIDTH_MIN

    /** 当前收分率（已钳制）。 */
    private var taper: Float = TAPER_MIN

    /** 是否已设端宽（判据⑥ Empty 口径）。 */
    private var widthKnown: Boolean = false

    /** 是否已设收分率；未设前不触发碰撞标记，避免空数据误报。 */
    private var taperKnown: Boolean = false

    /** 当前碰撞标记（快照回读）。 */
    private var collided: Boolean = false

    /** 当前立面收口（快照回读）。 */
    private var closure: Float = 0f

    /** 上一条原始端宽；用于判据⑤幂等比对。 */
    private var rawWidth: Float? = null

    /** 上一条原始收分率；用于判据⑤幂等比对。 */
    private var rawTaper: Float? = null

    /** 降级置位：发生过 clamped / collided 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfantaEvent): AntaState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfantaEvent.SetWidth -> onSetWidth(event.v)
            is ShelfantaEvent.SetTaper -> onSetTaper(event.v)
            ShelfantaEvent.Reset -> onReset()
        }
    }

    private fun onSetWidth(v: Float): AntaState {
        if (stage == ShelfantaStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("端宽非有限值：$v")
            return state
        }
        widthKnown = true

        // 判据⑤：连续同宽同率幂等，早退不改状态，避免重复累加碰撞 / 钳制计数。
        val idempotent = rawWidth != null && rawWidth == v && rawTaper != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfantaMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < WIDTH_MIN || v > WIDTH_MAX
        width = v.coerceIn(WIDTH_MIN, WIDTH_MAX)
        rawWidth = v

        recomputeClosure()
        // 碰撞由收分率闸门判定：端宽事件只回读快照标记，不重复累计碰撞计数，避免同态双计。
        collided = taperKnown && taper > COLLIDE_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfantaMark.CLAMPED
            }
            collided -> {
                degraded = true
                stats = stats.copy(collidedCount = stats.collidedCount + 1)
                lastMark = ShelfantaMark.COLLIDED
            }
            else -> lastMark = ShelfantaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTaper(v: Float): AntaState {
        if (stage == ShelfantaStage.Failed) {
            return reject()
        }
        // 判据⑥：未设端宽时收分率上报被拒，快照保持 Empty。
        if (!widthKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("收分率非有限值：$v")
            return state
        }
        taperKnown = true

        // 判据⑤：连续同率同宽幂等，早退不改状态。
        val idempotent = rawWidth != null && rawTaper != null && rawTaper == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfantaMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < TAPER_MIN || v > TAPER_MAX
        taper = v.coerceIn(TAPER_MIN, TAPER_MAX)
        rawTaper = v

        recomputeClosure()
        collided = taper > COLLIDE_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfantaMark.CLAMPED
            }
            collided -> {
                degraded = true
                stats = stats.copy(collidedCount = stats.collidedCount + 1)
                lastMark = ShelfantaMark.COLLIDED
            }
            else -> lastMark = ShelfantaMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：收口 = min(1, 端宽/260×0.6 + (1−收分率)×0.4)，再钳到 [0, 1]。 */
    private fun recomputeClosure() {
        val widthPart = width / WIDTH_BASE * WIDTH_WEIGHT
        val taperPart = (1f - taper) * TAPER_WEIGHT
        val rawClosure = widthPart + taperPart
        closure = min(CLOSURE_MAX, rawClosure.coerceIn(CLOSURE_MIN, CLOSURE_MAX))
    }

    private fun onReset(): AntaState {
        width = WIDTH_MIN
        taper = TAPER_MIN
        widthKnown = false
        taperKnown = false
        collided = false
        closure = 0f
        rawWidth = null
        rawTaper = null
        degraded = false
        stage = ShelfantaStage.Empty
        reason = null
        lastMark = ShelfantaMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfantaStage.Failed) {
            return
        }
        stage = when {
            !widthKnown -> ShelfantaStage.Empty
            degraded -> ShelfantaStage.Degraded
            else -> ShelfantaStage.Ready
        }
    }

    private fun reject(): AntaState {
        lastMark = ShelfantaMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfantaStage.Failed
        lastMark = ShelfantaMark.INVALID
    }

    private fun publish(): AntaState {
        state = AntaState(
            spec = AntaSpec(endWidthMm = width, taperRatio = taper),
            closure = closure,
            collided = collided,
        )
        return state
    }
}
