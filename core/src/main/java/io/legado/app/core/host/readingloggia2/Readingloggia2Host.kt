package io.legado.app.core.host.readingloggia2

import io.legado.app.core.host.readingloggia2.Loggia2Spec
import io.legado.app.core.host.readingloggia2.Loggia2State
import io.legado.app.core.host.readingloggia2.Readingloggia2Event
import io.legado.app.core.host.readingloggia2.Readingloggia2Mark
import io.legado.app.core.host.readingloggia2.Readingloggia2Stage
import io.legado.app.core.host.readingloggia2.Readingloggia2Stats
import kotlin.math.min

/**
 * 阅读外廊状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，柱距 / 檐口高钳制、
 * 遮阳度折算与曝晒判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① pillarSpacingDp 钳到 [300, 1500]，越界计 clamped。
 * - ② corniceHeightDp 钳到 [400, 1800]，越界计 clamped。
 * - ③ sunShade = min(1, (1 − pillarSpacingDp/1500) × 0.6 + corniceHeightDp/1800 × 0.4)，钳到 [0, 1]。
 * - ④ sunShade < 0.3 时 exposedToSun=true，计 exposed。
 * - ⑤ 同距同高幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / exposed）/ Empty（未设柱距）/ Failed。
 */
class Readingloggia2Host {

    private companion object {
        /** 柱距下限（dp，判据①）。 */
        const val SPACING_MIN = 300f

        /** 柱距上限（dp，判据①）。 */
        const val SPACING_MAX = 1500f

        /** 檐口高下限（dp，判据②）。 */
        const val HEIGHT_MIN = 400f

        /** 檐口高上限（dp，判据②）。 */
        const val HEIGHT_MAX = 1800f

        /** 柱距满档基准：1500dp 时间距比为 1（判据③）。 */
        const val SPACING_BASE = 1500f

        /** 檐口高满档基准：1800dp 时高度比为 1（判据③）。 */
        const val HEIGHT_BASE = 1800f

        /** 柱距项权重（判据③）。 */
        const val SPACING_WEIGHT = 0.6f

        /** 檐口高项权重（判据③）。 */
        const val HEIGHT_WEIGHT = 0.4f

        /** 遮阳度下限（判据③）。 */
        const val SHADE_MIN = 0f

        /** 遮阳度上限（判据③）。 */
        const val SHADE_MAX = 1f

        /** 曝晒闸门：遮阳度严格小于 0.3 才曝晒（判据④）。 */
        const val EXPOSED_GATE = 0.3f
    }

    /** 当前外廊快照（不可变，外部只读）。 */
    var state: Loggia2State = Loggia2State(
        spec = Loggia2Spec(pillarSpacingDp = SPACING_MAX, corniceHeightDp = HEIGHT_MIN),
        sunShade = 0f,
        exposedToSun = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: Readingloggia2Stage = Readingloggia2Stage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: Readingloggia2Mark = Readingloggia2Mark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: Readingloggia2Stats = Readingloggia2Stats.Empty
        private set

    /** 当前柱距（已钳制）。 */
    private var spacingDp: Float = SPACING_MAX

    /** 当前檐口高（已钳制）。 */
    private var heightDp: Float = HEIGHT_MIN

    /** 是否已设柱距（判据⑥ Empty 口径）。 */
    private var spacingKnown: Boolean = false

    /** 是否已设檐口高；未设前不触发曝晒标记，避免空数据误报。 */
    private var heightKnown: Boolean = false

    /** 当前曝晒标记（快照回读）。 */
    private var exposedToSun: Boolean = false

    /** 当前遮阳度（快照回读）。 */
    private var sunShade: Float = 0f

    /** 上一条原始柱距；用于判据⑤幂等比对。 */
    private var rawSpacing: Float? = null

    /** 上一条原始檐口高；用于判据⑤幂等比对。 */
    private var rawHeight: Float? = null

    /** 降级置位：发生过 clamped / exposed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: Readingloggia2Event): Loggia2State {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is Readingloggia2Event.SetSpacing -> onSetSpacing(event.s)
            is Readingloggia2Event.SetCornice -> onSetCornice(event.h)
            Readingloggia2Event.Reset -> onReset()
        }
    }

    private fun onSetSpacing(s: Float): Loggia2State {
        if (stage == Readingloggia2Stage.Failed) {
            return reject()
        }
        if (s.isNaN() || s.isInfinite()) {
            fail("廊柱距非有限值：$s")
            return state
        }
        spacingKnown = true

        // 判据⑤：连续同距同高幂等，早退不改状态，避免重复累加曝晒 / 钳制计数。
        val idempotent = rawSpacing != null && rawSpacing == s && rawHeight != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Readingloggia2Mark.IDEMPOTENT
            return publish()
        }

        val clamped = s < SPACING_MIN || s > SPACING_MAX
        spacingDp = s.coerceIn(SPACING_MIN, SPACING_MAX)
        rawSpacing = s

        recomputeShade()
        // 曝晒由遮阳度判定：柱距事件只回读快照标记，不重复累计曝晒计数，避免同态双计。
        exposedToSun = heightKnown && sunShade < EXPOSED_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = Readingloggia2Mark.CLAMPED
        } else {
            lastMark = Readingloggia2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetCornice(h: Float): Loggia2State {
        if (stage == Readingloggia2Stage.Failed) {
            return reject()
        }
        // 判据⑥：未设柱距时檐口高上报被拒，快照保持 Empty。
        if (!spacingKnown) {
            return reject()
        }
        if (h.isNaN() || h.isInfinite()) {
            fail("檐口高非有限值：$h")
            return state
        }
        heightKnown = true

        // 判据⑤：连续同高同距幂等，早退不改状态。
        val idempotent = rawSpacing != null && rawHeight != null && rawHeight == h
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = Readingloggia2Mark.IDEMPOTENT
            return publish()
        }

        val clamped = h < HEIGHT_MIN || h > HEIGHT_MAX
        heightDp = h.coerceIn(HEIGHT_MIN, HEIGHT_MAX)
        rawHeight = h

        recomputeShade()
        exposedToSun = sunShade < EXPOSED_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = Readingloggia2Mark.CLAMPED
            }
            exposedToSun -> {
                degraded = true
                stats = stats.copy(exposedCount = stats.exposedCount + 1)
                lastMark = Readingloggia2Mark.EXPOSED
            }
            else -> lastMark = Readingloggia2Mark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：遮阳度 = min(1, (1 − 距/1500)×0.6 + 高/1800×0.4)，再钳到 [0, 1]。 */
    private fun recomputeShade() {
        val spacingPart = (1f - spacingDp / SPACING_BASE) * SPACING_WEIGHT
        val heightPart = heightDp / HEIGHT_BASE * HEIGHT_WEIGHT
        val rawShade = spacingPart + heightPart
        sunShade = min(SHADE_MAX, rawShade.coerceIn(SHADE_MIN, SHADE_MAX))
    }

    private fun onReset(): Loggia2State {
        spacingDp = SPACING_MAX
        heightDp = HEIGHT_MIN
        spacingKnown = false
        heightKnown = false
        exposedToSun = false
        sunShade = 0f
        rawSpacing = null
        rawHeight = null
        degraded = false
        stage = Readingloggia2Stage.Empty
        reason = null
        lastMark = Readingloggia2Mark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == Readingloggia2Stage.Failed) {
            return
        }
        stage = when {
            !spacingKnown -> Readingloggia2Stage.Empty
            degraded -> Readingloggia2Stage.Degraded
            else -> Readingloggia2Stage.Ready
        }
    }

    private fun reject(): Loggia2State {
        lastMark = Readingloggia2Mark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = Readingloggia2Stage.Failed
        lastMark = Readingloggia2Mark.INVALID
    }

    private fun publish(): Loggia2State {
        state = Loggia2State(
            spec = Loggia2Spec(pillarSpacingDp = spacingDp, corniceHeightDp = heightDp),
            sunShade = sunShade,
            exposedToSun = exposedToSun,
        )
        return state
    }
}
