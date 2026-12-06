package io.legado.app.core.host.inkpuddle

import io.legado.app.core.host.inkpuddle.InkpuddleEvent
import io.legado.app.core.host.inkpuddle.InkpuddleMark
import io.legado.app.core.host.inkpuddle.InkpuddleStage
import io.legado.app.core.host.inkpuddle.InkpuddleStats
import io.legado.app.core.host.inkpuddle.PuddleSpec
import io.legado.app.core.host.inkpuddle.PuddleState

/**
 * 墨洼状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，洼深 / 倾角钳制与反光
 * 判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① depthMm 钳到 [0, 0.8]，越界计 clamped。
 * - ② tiltDeg 钳到 [0, 90]，越界计 clamped。
 * - ③ poolRadius = 1.2 + depthMm × 3，钳到 [1.2, 3.6]。
 * - ④ tiltDeg < 5 且 depthMm > 0.3 时 gleam=true，计 gleamed。
 * - ⑤ depthMm 为 0 时无墨洼，poolRadius 恒 0，计 flat。
 * - ⑥ 四态 Ready / Degraded（clamped / gleamed / flat）/ Empty（未设洼深）/ Failed。
 */
class InkpuddleHost {

    private companion object {
        /** 洼深区间（判据①）。 */
        const val DEPTH_MIN = 0f
        const val DEPTH_MAX = 0.8f

        /** 倾角区间（判据②）。 */
        const val TILT_MIN = 0f
        const val TILT_MAX = 90f

        /** 墨面半径区间（判据③）。 */
        const val RADIUS_MIN = 1.2f
        const val RADIUS_MAX = 3.6f

        /** 反光判定：倾角阈值（判据④）。 */
        const val GLEAM_TILT = 5f

        /** 反光判定：洼深阈值（判据④）。 */
        const val GLEAM_DEPTH = 0.3f
    }

    /** 当前墨洼快照（不可变，外部只读）；未设洼深时半径为 0。 */
    var state: PuddleState = PuddleState(PuddleSpec(depthMm = DEPTH_MIN, tiltDeg = TILT_MIN), poolRadius = 0f, gleam = false)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkpuddleStage = InkpuddleStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkpuddleMark = InkpuddleMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkpuddleStats = InkpuddleStats.Empty
        private set

    /** 当前洼深（判据①③⑤）。 */
    private var depth: Float = DEPTH_MIN

    /** 当前倾角（判据②④）。 */
    private var tilt: Float = TILT_MIN

    /** 是否已设过洼深；未设落 Empty（判据⑥）。 */
    private var hasDepth: Boolean = false

    /** 降级置位：发生过 clamped / gleamed / flat 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkpuddleEvent): PuddleState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkpuddleEvent.SetDepth -> onSetDepth(event.depthMm)
            is InkpuddleEvent.SetTilt -> onSetTilt(event.tiltDeg)
            is InkpuddleEvent.Reset -> onReset()
        }
    }

    private fun onSetDepth(v: Float): PuddleState {
        if (stage == InkpuddleStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            return fail("depthMm 非有限值：$v")
        }
        val clamped = v < DEPTH_MIN || v > DEPTH_MAX
        val nextDepth = v.coerceIn(DEPTH_MIN, DEPTH_MAX)
        // 判据幂等：洼深与当前值完全相同，重复事件不改状态。
        if (hasDepth && nextDepth == depth && v == depth) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkpuddleMark.IDEMPOTENT
            return publish()
        }
        depth = nextDepth
        hasDepth = true
        when {
            nextDepth == DEPTH_MIN -> {
                degraded = true
                stats = stats.copy(flatCount = stats.flatCount + 1)
                lastMark = InkpuddleMark.FLAT
            }
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkpuddleMark.CLAMPED
            }
            else -> lastMark = InkpuddleMark.PLAIN
        }
        applyGleamIfNeeded()
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTilt(deg: Float): PuddleState {
        if (stage == InkpuddleStage.Failed) {
            return reject()
        }
        if (deg.isNaN() || deg.isInfinite()) {
            return fail("tiltDeg 非有限值：$deg")
        }
        val clamped = deg < TILT_MIN || deg > TILT_MAX
        val nextTilt = deg.coerceIn(TILT_MIN, TILT_MAX)
        // 判据幂等：倾角与当前值完全相同，重复事件不改状态。
        if (hasDepth && nextTilt == tilt && deg == tilt) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkpuddleMark.IDEMPOTENT
            return publish()
        }
        tilt = nextTilt
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InkpuddleMark.CLAMPED
        } else {
            lastMark = InkpuddleMark.PLAIN
        }
        applyGleamIfNeeded()
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 反光判定（判据④）：近乎水平且洼深 > 0.3 即置降级标记与计数。 */
    private fun applyGleamIfNeeded() {
        if (depth > GLEAM_DEPTH && tilt < GLEAM_TILT) {
            degraded = true
            stats = stats.copy(gleamedCount = stats.gleamedCount + 1)
            if (lastMark == InkpuddleMark.PLAIN) {
                lastMark = InkpuddleMark.GLEAMED
            }
        }
    }

    private fun onReset(): PuddleState {
        depth = DEPTH_MIN
        tilt = TILT_MIN
        hasDepth = false
        degraded = false
        stage = InkpuddleStage.Empty
        reason = null
        lastMark = InkpuddleMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkpuddleStage.Failed) {
            return
        }
        stage = when {
            !hasDepth -> InkpuddleStage.Empty
            degraded -> InkpuddleStage.Degraded
            else -> InkpuddleStage.Ready
        }
    }

    private fun reject(): PuddleState {
        lastMark = InkpuddleMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(message: String): PuddleState {
        stage = InkpuddleStage.Failed
        reason = message
        lastMark = InkpuddleMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): PuddleState {
        val radius = if (depth == DEPTH_MIN) {
            0f
        } else {
            (RADIUS_MIN + depth * 3f).coerceIn(RADIUS_MIN, RADIUS_MAX)
        }
        val gleam = depth > GLEAM_DEPTH && tilt < GLEAM_TILT
        state = PuddleState(
            spec = PuddleSpec(depthMm = depth, tiltDeg = tilt),
            poolRadius = radius,
            gleam = gleam,
        )
        return state
    }
}
