package io.legado.app.core.host.readinglectern

import kotlin.math.abs
import kotlin.math.min

/**
 * 阅读诵经架状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，倾角钳制、
 * 翻页省力度折算与夹伤判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① slopeDeg 钳到 [10, 60]，越界计 clamped。
 * - ② clipForceN 钳到 [0, 8]，越界计 clamped。
 * - ③ pageEase = min(1, (1 − |倾角−35|/60)×0.5 + (1 − 夹力/8)×0.5)，钳到 [0, 1]。
 * - ④ clipForceN > 6 时 pinching=true，计 pinching。
 * - ⑤ 同倾角同夹力幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / pinching）/ Empty（未设斜面）/ Failed。
 */
class ReadinglecternHost {

    private companion object {
        /** 倾角下限（判据①）。 */
        const val SLOPE_MIN = 10f

        /** 倾角上限（判据①）。 */
        const val SLOPE_MAX = 60f

        /** 夹力下限（判据②）。 */
        const val CLIP_MIN = 0f

        /** 夹力上限（判据②）。 */
        const val CLIP_MAX = 8f

        /** 倾角偏离折算分母：距理想角 60 度时该项归零（判据③）。 */
        const val SLOPE_BASE = 60f

        /** 夹力折算分母：满省力度对应夹力 0N（判据③）。 */
        const val CLIP_BASE = 8f

        /** 倾角权重（判据③）。 */
        const val SLOPE_WEIGHT = 0.5f

        /** 夹力权重（判据③）。 */
        const val CLIP_WEIGHT = 0.5f

        /** 省力度归一上限（判据③）。 */
        const val EASE_MAX = 1f

        /** 理想倾角：偏离该角越远省力度越低（判据③）。 */
        const val IDEAL_SLOPE = 35f

        /** 夹伤阈值：夹力严格大于该值判夹伤（判据④）。 */
        const val PINCH_THRESHOLD = 6f
    }

    /** 当前诵经架快照（不可变，外部只读）。 */
    var state: LecternState = LecternState(
        spec = LecternSpec(slopeDeg = 0f, clipForceN = 0f),
        pageEase = 0f,
        pinching = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadinglecternStage = ReadinglecternStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadinglecternMark = ReadinglecternMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadinglecternStats = ReadinglecternStats.Empty
        private set

    /** 当前倾角（已钳制）。 */
    private var slopeDeg: Float = 0f

    /** 当前夹力（已钳制）。 */
    private var clipN: Float = 0f

    /** 是否已设斜面（判据⑥ Empty 口径）。 */
    private var slopeKnown: Boolean = false

    /** 当前夹伤标记（快照回读）。 */
    private var pinching: Boolean = false

    /** 当前省力度（快照回读）。 */
    private var pageEase: Float = 0f

    /** 上一条原始倾角；用于判据⑤幂等比对。 */
    private var rawSlope: Float? = null

    /** 上一条原始夹力；用于判据⑤幂等比对。 */
    private var rawClip: Float? = null

    /** 降级置位：发生过 clamped / pinching 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadinglecternEvent): LecternState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadinglecternEvent.SetSlope -> onSetSlope(event.a)
            is ReadinglecternEvent.SetClip -> onSetClip(event.f)
            ReadinglecternEvent.Reset -> onReset()
        }
    }

    private fun onSetSlope(a: Float): LecternState {
        if (stage == ReadinglecternStage.Failed) {
            return reject()
        }
        if (a.isNaN() || a.isInfinite()) {
            fail("斜面角非有限值：$a")
            return state
        }
        slopeKnown = true

        // 判据⑤：连续同倾角同夹力幂等，早退不改状态，避免重复累加夹伤 / 钳制计数。
        val idempotent = rawSlope != null && rawSlope == a && rawClip != null && rawClip == clipN
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadinglecternMark.IDEMPOTENT
            return publish()
        }

        val clamped = a < SLOPE_MIN || a > SLOPE_MAX
        slopeDeg = a.coerceIn(SLOPE_MIN, SLOPE_MAX)
        rawSlope = a
        rawClip = clipN

        recomputeEase()
        pinching = clipN > PINCH_THRESHOLD
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadinglecternMark.CLAMPED
            }
            else -> lastMark = ReadinglecternMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetClip(f: Float): LecternState {
        if (stage == ReadinglecternStage.Failed) {
            return reject()
        }
        // 判据⑥：未设斜面时夹力上报被拒，快照保持 Empty。
        if (!slopeKnown) {
            return reject()
        }
        if (f.isNaN() || f.isInfinite()) {
            fail("夹力非有限值：$f")
            return state
        }

        // 判据⑤：连续同夹力同倾角幂等，早退不改状态。
        val idempotent = rawSlope != null && rawClip != null && rawClip == f
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadinglecternMark.IDEMPOTENT
            return publish()
        }

        val clamped = f < CLIP_MIN || f > CLIP_MAX
        clipN = f.coerceIn(CLIP_MIN, CLIP_MAX)
        rawClip = f

        recomputeEase()
        pinching = clipN > PINCH_THRESHOLD
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadinglecternMark.CLAMPED
            }
            pinching -> {
                degraded = true
                stats = stats.copy(pinchingCount = stats.pinchingCount + 1)
                lastMark = ReadinglecternMark.PINCHING
            }
            else -> lastMark = ReadinglecternMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): LecternState {
        slopeDeg = 0f
        clipN = 0f
        slopeKnown = false
        pinching = false
        pageEase = 0f
        rawSlope = null
        rawClip = null
        degraded = false
        stage = ReadinglecternStage.Empty
        reason = null
        lastMark = ReadinglecternMark.PLAIN
        return publish()
    }

    /** 判据③：省力度 = min(1, (1 − |倾角−35|/60)×0.5 + (1 − 夹力/8)×0.5)，再钳到 [0, 1]。 */
    private fun recomputeEase() {
        val slopeTerm = 1f - abs(slopeDeg - IDEAL_SLOPE) / SLOPE_BASE
        val clipTerm = 1f - clipN / CLIP_BASE
        val raw = slopeTerm * SLOPE_WEIGHT + clipTerm * CLIP_WEIGHT
        pageEase = min(EASE_MAX, raw.coerceIn(0f, EASE_MAX))
    }

    private fun refreshStage() {
        if (stage == ReadinglecternStage.Failed) {
            return
        }
        stage = when {
            !slopeKnown -> ReadinglecternStage.Empty
            degraded -> ReadinglecternStage.Degraded
            else -> ReadinglecternStage.Ready
        }
    }

    private fun reject(): LecternState {
        lastMark = ReadinglecternMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadinglecternStage.Failed
        lastMark = ReadinglecternMark.INVALID
    }

    private fun publish(): LecternState {
        state = LecternState(
            spec = LecternSpec(slopeDeg = slopeDeg, clipForceN = clipN),
            pageEase = pageEase,
            pinching = pinching,
        )
        return state
    }
}
