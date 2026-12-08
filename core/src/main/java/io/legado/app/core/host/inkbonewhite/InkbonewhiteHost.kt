package io.legado.app.core.host.inkbonewhite

import io.legado.app.core.host.inkbonewhite.InkbonewhiteEvent
import io.legado.app.core.host.inkbonewhite.InkbonewhiteMark
import io.legado.app.core.host.inkbonewhite.InkbonewhiteStage
import io.legado.app.core.host.inkbonewhite.InkbonewhiteStats
import io.legado.app.core.host.inkbonewhite.BonewhiteSpec
import io.legado.app.core.host.inkbonewhite.BonewhiteState
import kotlin.math.min

/**
 * 骨白状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，白度 / 胶薄度钳制、
 * 温润感折算与发青判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① whiteness 钳到 [0, 1]，越界计 clamped。
 * - ② glueThinness 钳到 [0, 1]，越界计 clamped。
 * - ③ ivory = min(1, 白度×0.65 + (1-胶薄度)×0.35)，钳到 [0, 1]。
 * - ④ whiteness < 0.35 时 bluish=true，计 bluish。
 * - ⑤ 同白度同胶薄度幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / bluish）/ Empty（未设白度）/ Failed。
 */
class InkbonewhiteHost {

    private companion object {
        /** 白度下限（判据①）。 */
        const val WHITE_MIN = 0f

        /** 白度上限（判据①）。 */
        const val WHITE_MAX = 1f

        /** 胶薄度下限（判据②）。 */
        const val THIN_MIN = 0f

        /** 胶薄度上限（判据②）。 */
        const val THIN_MAX = 1f

        /** 白度折算权重（判据③）。 */
        const val WHITE_WEIGHT = 0.65f

        /** 胶薄度折算权重（判据③）。 */
        const val THIN_WEIGHT = 0.35f

        /** 温润感下限（判据③）。 */
        const val IVORY_MIN = 0f

        /** 温润感上限（判据③）。 */
        const val IVORY_MAX = 1f

        /** 发青阈值：白度严格小于该值判发青（判据④）。 */
        const val BLUISH_GATE = 0.35f
    }

    /** 当前骨白快照（不可变，外部只读）。 */
    var state: BonewhiteState = BonewhiteState(
        spec = BonewhiteSpec(whiteness = 0f, glueThinness = 0f),
        ivory = 0f,
        bluish = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkbonewhiteStage = InkbonewhiteStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkbonewhiteMark = InkbonewhiteMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkbonewhiteStats = InkbonewhiteStats.Empty
        private set

    /** 当前白度（已钳制）。 */
    private var whiteness: Float = 0f

    /** 当前胶薄度（已钳制）。 */
    private var thinness: Float = 0f

    /** 是否已设白度（判据⑥ Empty 口径）。 */
    private var whiteKnown: Boolean = false

    /** 当前发青标记（快照回读）。 */
    private var bluish: Boolean = false

    /** 当前温润感（快照回读）。 */
    private var ivory: Float = 0f

    /** 上一条原始白度；用于判据⑤幂等比对。 */
    private var rawWhite: Float? = null

    /** 上一条原始胶薄度；用于判据⑤幂等比对。 */
    private var rawThin: Float? = null

    /** 降级置位：发生过 clamped / bluish 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkbonewhiteEvent): BonewhiteState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkbonewhiteEvent.SetWhite -> onSetWhite(event.v)
            is InkbonewhiteEvent.SetThin -> onSetThin(event.v)
            InkbonewhiteEvent.Reset -> onReset()
        }
    }

    private fun onSetWhite(v: Float): BonewhiteState {
        if (stage == InkbonewhiteStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("白度非有限值：$v")
            return state
        }
        whiteKnown = true

        // 判据⑤：连续同白度同胶薄度幂等，早退不改状态，避免重复累加发青 / 钳制计数。
        val idempotent = rawWhite != null && rawWhite == v && rawThin != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkbonewhiteMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < WHITE_MIN || v > WHITE_MAX
        whiteness = v.coerceIn(WHITE_MIN, WHITE_MAX)
        rawWhite = v

        recomputeIvory()
        bluish = whiteness < BLUISH_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkbonewhiteMark.CLAMPED
            }
            bluish -> {
                degraded = true
                stats = stats.copy(bluishCount = stats.bluishCount + 1)
                lastMark = InkbonewhiteMark.BLUISH
            }
            else -> lastMark = InkbonewhiteMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetThin(v: Float): BonewhiteState {
        if (stage == InkbonewhiteStage.Failed) {
            return reject()
        }
        // 判据⑥：未设白度时胶薄度上报被拒，快照保持 Empty。
        if (!whiteKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("胶薄度非有限值：$v")
            return state
        }

        // 判据⑤：连续同胶薄度同白度幂等，早退不改状态。
        val idempotent = rawThin != null && rawThin == v && rawWhite != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkbonewhiteMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < THIN_MIN || v > THIN_MAX
        thinness = v.coerceIn(THIN_MIN, THIN_MAX)
        rawThin = v

        recomputeIvory()
        bluish = whiteness < BLUISH_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkbonewhiteMark.CLAMPED
            }
            bluish -> {
                degraded = true
                stats = stats.copy(bluishCount = stats.bluishCount + 1)
                lastMark = InkbonewhiteMark.BLUISH
            }
            else -> lastMark = InkbonewhiteMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): BonewhiteState {
        whiteness = 0f
        thinness = 0f
        whiteKnown = false
        bluish = false
        ivory = 0f
        rawWhite = null
        rawThin = null
        degraded = false
        stage = InkbonewhiteStage.Empty
        reason = null
        lastMark = InkbonewhiteMark.PLAIN
        return publish()
    }

    /** 判据③：温润感 = min(1, 白度×0.65 + (1-胶薄度)×0.35)，再钳到 [0, 1]。 */
    private fun recomputeIvory() {
        val whitePart = whiteness * WHITE_WEIGHT
        val thinPart = (1f - thinness) * THIN_WEIGHT
        val rawValue = whitePart + thinPart
        ivory = min(IVORY_MAX, rawValue).coerceIn(IVORY_MIN, IVORY_MAX)
    }

    private fun refreshStage() {
        if (stage == InkbonewhiteStage.Failed) {
            return
        }
        stage = when {
            !whiteKnown -> InkbonewhiteStage.Empty
            degraded -> InkbonewhiteStage.Degraded
            else -> InkbonewhiteStage.Ready
        }
    }

    private fun reject(): BonewhiteState {
        lastMark = InkbonewhiteMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkbonewhiteStage.Failed
        lastMark = InkbonewhiteMark.INVALID
    }

    private fun publish(): BonewhiteState {
        state = BonewhiteState(
            spec = BonewhiteSpec(whiteness = whiteness, glueThinness = thinness),
            ivory = ivory,
            bluish = bluish,
        )
        return state
    }
}
