package io.legado.app.core.host.readingapse

import kotlin.math.min

/**
 * 阅读半圆后殿状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，弧半径与龛深
 * 钳制、围合感折算与压抑判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① arcRadiusMm 钳到 [800, 4000]，越界计 clamped。
 * - ② nicheDepthMm 钳到 [100, 900]，越界计 clamped。
 * - ③ enclosure = min(1, 弧半径/4000×0.4 + 龛深/900×0.6)，钳到 [0, 1]。
 * - ④ 龛深 / 弧半径 > 0.5 时 oppressive=true，计 oppressive。
 * - ⑤ 同半径同龛深重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / oppressive）/ Empty（未设弧半径）/ Failed。
 */
class ReadingapseHost {

    private companion object {
        /** 弧半径下限（判据①）。 */
        const val RADIUS_MIN = 800f

        /** 弧半径上限（判据①）。 */
        const val RADIUS_MAX = 4000f

        /** 龛深下限（判据②）。 */
        const val DEPTH_MIN = 100f

        /** 龛深上限（判据②）。 */
        const val DEPTH_MAX = 900f

        /** 弧半径折算分母：满围合对应半径 4000mm（判据③）。 */
        const val RADIUS_BASE = 4000f

        /** 弧半径权重（判据③）。 */
        const val RADIUS_WEIGHT = 0.4f

        /** 龛深折算分母：满围合对应龛深 900mm（判据③）。 */
        const val DEPTH_BASE = 900f

        /** 龛深权重（判据③）。 */
        const val DEPTH_WEIGHT = 0.6f

        /** 围合感归一上限（判据③）。 */
        const val ENCL_MAX = 1f

        /** 压抑闸门：龛深 / 弧半径严格大于该值判压抑（判据④）。 */
        const val OPPRESSIVE_RATIO = 0.5f
    }

    /** 当前后殿快照（不可变，外部只读）。 */
    var state: ApseState = ApseState(
        spec = ApseSpec(arcRadiusMm = RADIUS_MIN, nicheDepthMm = DEPTH_MIN),
        enclosure = 0f,
        oppressive = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingapseStage = ReadingapseStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingapseMark = ReadingapseMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingapseStats = ReadingapseStats.Empty
        private set

    /** 当前弧半径（已钳制）。 */
    private var radius: Float = RADIUS_MIN

    /** 当前龛深（已钳制）。 */
    private var depth: Float = DEPTH_MIN

    /** 是否已设弧半径（判据⑥ Empty 口径）。 */
    private var radiusKnown: Boolean = false

    /** 当前压抑标记（快照回读）。 */
    private var oppressive: Boolean = false

    /** 当前围合感（快照回读）。 */
    private var enclosure: Float = 0f

    /** 上一条原始弧半径；用于判据⑤幂等比对。 */
    private var rawRadius: Float? = null

    /** 上一条原始龛深；用于判据⑤幂等比对。 */
    private var rawDepth: Float? = null

    /** 降级置位：发生过 clamped / oppressive 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingapseEvent): ApseState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingapseEvent.SetRadius -> onSetRadius(event.r)
            is ReadingapseEvent.SetDepth -> onSetDepth(event.d)
            ReadingapseEvent.Reset -> onReset()
        }
    }

    private fun onSetRadius(r: Float): ApseState {
        if (stage == ReadingapseStage.Failed) {
            return reject()
        }
        if (r.isNaN() || r.isInfinite()) {
            fail("弧半径非有限值：$r")
            return state
        }

        val clamped = r < RADIUS_MIN || r > RADIUS_MAX
        radius = r.coerceIn(RADIUS_MIN, RADIUS_MAX)
        val idempotent = rawRadius != null && rawDepth != null &&
            rawRadius == r && rawDepth == depth
        rawRadius = r
        radiusKnown = true

        recomputeEnclosure()
        oppressive = isOppressive()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingapseMark.CLAMPED
            }
            oppressive -> {
                // 压抑归属龛深维度：半径事件只回读标记，不重复累计 oppressiveCount。
                degraded = true
                lastMark = ReadingapseMark.OPPRESSIVE
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ReadingapseMark.IDEMPOTENT
            }
            else -> lastMark = ReadingapseMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onSetDepth(d: Float): ApseState {
        if (stage == ReadingapseStage.Failed) {
            return reject()
        }
        // 判据⑥：未设弧半径时龛深上报被拒，快照保持 Empty。
        if (!radiusKnown) {
            return reject()
        }
        if (d.isNaN() || d.isInfinite()) {
            fail("龛深非有限值：$d")
            return state
        }

        val clamped = d < DEPTH_MIN || d > DEPTH_MAX
        depth = d.coerceIn(DEPTH_MIN, DEPTH_MAX)
        val idempotent = rawRadius != null && rawDepth != null &&
            rawDepth == d && rawRadius == radius
        rawDepth = d

        recomputeEnclosure()
        oppressive = isOppressive()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingapseMark.CLAMPED
            }
            oppressive -> {
                degraded = true
                stats = stats.copy(oppressiveCount = stats.oppressiveCount + 1)
                lastMark = ReadingapseMark.OPPRESSIVE
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ReadingapseMark.IDEMPOTENT
            }
            else -> lastMark = ReadingapseMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onReset(): ApseState {
        radius = RADIUS_MIN
        depth = DEPTH_MIN
        radiusKnown = false
        oppressive = false
        enclosure = 0f
        rawRadius = null
        rawDepth = null
        degraded = false
        stage = ReadingapseStage.Empty
        reason = null
        lastMark = ReadingapseMark.PLAIN
        return publish()
    }

    /** 判据③：围合感 = min(1, 弧半径/4000×0.4 + 龛深/900×0.6)，再钳到 [0, 1]。 */
    private fun recomputeEnclosure() {
        val radiusTerm = radius / RADIUS_BASE * RADIUS_WEIGHT
        val depthTerm = depth / DEPTH_BASE * DEPTH_WEIGHT
        enclosure = min(ENCL_MAX, (radiusTerm + depthTerm).coerceIn(0f, ENCL_MAX))
    }

    /** 判据④：龛深 / 弧半径严格大于 0.5 判压抑；半径钳后 ≥ 800，不除零。 */
    private fun isOppressive(): Boolean {
        return depth / radius > OPPRESSIVE_RATIO
    }

    private fun refreshStage() {
        if (stage == ReadingapseStage.Failed) {
            return
        }
        stage = when {
            !radiusKnown -> ReadingapseStage.Empty
            degraded -> ReadingapseStage.Degraded
            else -> ReadingapseStage.Ready
        }
    }

    private fun reject(): ApseState {
        lastMark = ReadingapseMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingapseStage.Failed
        lastMark = ReadingapseMark.INVALID
        // INVALID 收口不计入 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
    }

    private fun publish(): ApseState {
        state = ApseState(
            spec = ApseSpec(arcRadiusMm = radius, nicheDepthMm = depth),
            enclosure = enclosure,
            oppressive = oppressive,
        )
        return state
    }
}
