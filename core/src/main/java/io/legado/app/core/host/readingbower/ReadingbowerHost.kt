package io.legado.app.core.host.readingbower

import io.legado.app.core.host.readingbower.BowerSpec
import io.legado.app.core.host.readingbower.BowerState
import io.legado.app.core.host.readingbower.ReadingbowerEvent
import io.legado.app.core.host.readingbower.ReadingbowerMark
import io.legado.app.core.host.readingbower.ReadingbowerStage
import io.legado.app.core.host.readingbower.ReadingbowerStats
import kotlin.math.abs
import kotlin.math.min

/**
 * 阅读凉棚状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，荫蔽率与闷热
 * 规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① frameHeightDp 钳到 [300, 1200]，越界计 clamped。
 * - ② shadeRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ shadow = min(1, 遮度×0.7 + (1 − |棚高−700|/700)×0.3)，钳到 [0, 1]。
 * - ④ 遮度 > 0.9 且棚高 < 500 时 stuffy=true，计 stuffy。
 * - ⑤ 同 frame+shade 重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / stuffy）/ Empty（未设棚高）/ Failed。
 */
class ReadingbowerHost {

    private companion object {
        /** 棚高下限（判据①）。 */
        const val FRAME_MIN = 300f

        /** 棚高上限（判据①）。 */
        const val FRAME_MAX = 1200f

        /** 遮度下限（判据②）。 */
        const val SHADE_MIN = 0f

        /** 遮度上限（判据②）。 */
        const val SHADE_MAX = 1f

        /** 荫蔽率归一上限（判据③）。 */
        const val SHADOW_MAX = 1f

        /** 闷热遮度阈值（判据④，严格大于）。 */
        const val STUFFY_SHADE = 0.9f

        /** 闷热棚高阈值（判据④，严格小于）。 */
        const val STUFFY_FRAME = 500f

        /** 棚高理想参照（判据③）。 */
        const val FRAME_IDEAL = 700f

        /** 遮度在荫蔽率中的权重（判据③）。 */
        const val SHADE_WEIGHT = 0.7f

        /** 棚高在荫蔽率中的权重（判据③）。 */
        const val FRAME_WEIGHT = 0.3f
    }

    /** 当前凉棚快照（不可变，外部只读）。 */
    var state: BowerState = BowerState(
        spec = BowerSpec(frameHeightDp = FRAME_MIN, shadeRatio = SHADE_MIN),
        shadow = 0f,
        stuffy = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingbowerStage = ReadingbowerStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingbowerMark = ReadingbowerMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingbowerStats = ReadingbowerStats.Empty
        private set

    /** 棚高是否已设置；未设置落 Empty（判据⑥）。 */
    private var frameSet: Boolean = false

    /** 当前棚高（钳制后）。 */
    private var frame: Float = FRAME_MIN

    /** 当前遮度（钳制后）。 */
    private var shade: Float = SHADE_MIN

    /** 上一条原始棚高；用于判据⑤幂等比对。 */
    private var lastRawFrame: Float? = null

    /** 上一条原始遮度；用于判据⑤幂等比对。 */
    private var lastRawShade: Float? = null

    /** 降级置位：发生过 clamped / stuffy 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingbowerEvent): BowerState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingbowerEvent.SetFrame -> onSetFrame(event.h)
            is ReadingbowerEvent.SetShade -> onSetShade(event.s)
            ReadingbowerEvent.Reset -> onReset()
        }
    }

    private fun onSetFrame(h: Float): BowerState {
        if (stage == ReadingbowerStage.Failed) {
            return reject()
        }
        if (h.isNaN() || h.isInfinite()) {
            fail("棚高非有限值：$h")
            return state
        }

        val clamped = h < FRAME_MIN || h > FRAME_MAX
        frame = h.coerceIn(FRAME_MIN, FRAME_MAX)
        frameSet = true
        val idempotent = lastRawFrame != null && lastRawShade != null &&
            lastRawFrame == h && lastRawShade == shade
        lastRawFrame = h
        lastRawShade = shade

        val nextStuffy = settleStuffy()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingbowerMark.CLAMPED
            }
            nextStuffy -> lastMark = ReadingbowerMark.STUFFY
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ReadingbowerMark.IDEMPOTENT
            }
            else -> lastMark = ReadingbowerMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetShade(s: Float): BowerState {
        if (stage == ReadingbowerStage.Failed) {
            return reject()
        }
        // 判据⑥：未设棚高时遮度动作被拒，快照保持空态。
        if (!frameSet) {
            return reject()
        }
        if (s.isNaN() || s.isInfinite()) {
            fail("遮度非有限值：$s")
            return state
        }

        val clamped = s < SHADE_MIN || s > SHADE_MAX
        shade = s.coerceIn(SHADE_MIN, SHADE_MAX)
        val idempotent = lastRawFrame != null && lastRawShade != null &&
            lastRawFrame == frame && lastRawShade == s
        lastRawFrame = frame
        lastRawShade = s

        val nextStuffy = settleStuffy()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingbowerMark.CLAMPED
            }
            nextStuffy -> lastMark = ReadingbowerMark.STUFFY
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ReadingbowerMark.IDEMPOTENT
            }
            else -> lastMark = ReadingbowerMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): BowerState {
        frame = FRAME_MIN
        shade = SHADE_MIN
        frameSet = false
        lastRawFrame = null
        lastRawShade = null
        degraded = false
        stage = ReadingbowerStage.Empty
        reason = null
        lastMark = ReadingbowerMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingbowerStage.Failed) {
            return
        }
        stage = when {
            !frameSet -> ReadingbowerStage.Empty
            degraded -> ReadingbowerStage.Degraded
            else -> ReadingbowerStage.Ready
        }
    }

    private fun reject(): BowerState {
        lastMark = ReadingbowerMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingbowerStage.Failed
        lastMark = ReadingbowerMark.INVALID
    }

    private fun publish(): BowerState {
        val shadow = computeShadow()
        state = BowerState(
            spec = BowerSpec(frameHeightDp = frame, shadeRatio = shade),
            shadow = shadow,
            stuffy = isStuffy(),
        )
        return state
    }

    /** 闷热双条件：遮度 > 0.9 且棚高 < 500（判据④），均按钳后值判定。 */
    private fun isStuffy(): Boolean = shade > STUFFY_SHADE && frame < STUFFY_FRAME

    /** 闷热为合取状态，边沿触发：仅 false→true 跃迁计一次，两入口共用；同一条记录多次合法提交最多 +1。 */
    private fun settleStuffy(): Boolean {
        val next = isStuffy()
        if (next && !state.stuffy) {
            degraded = true
            stats = stats.copy(stuffyCount = stats.stuffyCount + 1)
        }
        return next
    }

    /** 荫蔽率 = min(1, 遮度×0.7 + (1 − |棚高−700|/700)×0.3)，钳到 [0, 1]（判据③）。 */
    private fun computeShadow(): Float {
        val shadeTerm = shade * SHADE_WEIGHT
        val frameTerm = (1f - abs(frame - FRAME_IDEAL) / FRAME_IDEAL) * FRAME_WEIGHT
        return min(SHADOW_MAX, (shadeTerm + frameTerm).coerceIn(0f, SHADOW_MAX))
    }
}
