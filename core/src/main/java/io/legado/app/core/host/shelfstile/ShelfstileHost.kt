package io.legado.app.core.host.shelfstile

import io.legado.app.core.host.shelfstile.StileSpec
import io.legado.app.core.host.shelfstile.StileState
import io.legado.app.core.host.shelfstile.ShelfstileEvent
import io.legado.app.core.host.shelfstile.ShelfstileMark
import io.legado.app.core.host.shelfstile.ShelfstileStage
import io.legado.app.core.host.shelfstile.ShelfstileStats
import kotlin.math.min

/**
 * 书架槛阶状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，门槛高 / 踏面深钳制、
 * 省力度折算与磕碰判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① thresholdHeightMm 钳到 [0, 120]，越界计 clamped。
 * - ② treadDepthMm 钳到 [80, 400]，越界计 clamped。
 * - ③ ease = min(1, (1 − thresholdHeightMm/120)×0.6 + treadDepthMm/400×0.4)，钳到 [0, 1]。
 * - ④ thresholdHeightMm > 80 时 stubbed=true，计 stubbed。
 * - ⑤ 同高同深幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / stubbed）/ Empty（未设门槛）/ Failed。
 */
class ShelfstileHost {

    private companion object {
        /** 门槛高下限（毫米，判据①）。 */
        const val HEIGHT_MIN = 0f

        /** 门槛高上限（毫米，判据①）。 */
        const val HEIGHT_MAX = 120f

        /** 踏面深下限（毫米，判据②）。 */
        const val TREAD_MIN = 80f

        /** 踏面深上限（毫米，判据②）。 */
        const val TREAD_MAX = 400f

        /** 门槛高满档基准：120mm 时高度比为 1（判据③）。 */
        const val HEIGHT_BASE = 120f

        /** 踏面深满档基准：400mm 时踏面比为 1（判据③）。 */
        const val TREAD_BASE = 400f

        /** 门槛高项权重（判据③）。 */
        const val HEIGHT_WEIGHT = 0.6f

        /** 踏面深项权重（判据③）。 */
        const val TREAD_WEIGHT = 0.4f

        /** 省力度下限（判据③）。 */
        const val EASE_MIN = 0f

        /** 省力度上限（判据③）。 */
        const val EASE_MAX = 1f

        /** 磕碰闸门：门槛高严格大于 80mm 才磕碰（判据④）。 */
        const val STUB_GATE = 80f
    }

    /** 当前槛阶快照（不可变，外部只读）。 */
    var state: StileState = StileState(
        spec = StileSpec(thresholdHeightMm = 0f, treadDepthMm = TREAD_MIN),
        ease = 0f,
        stubbed = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfstileStage = ShelfstileStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfstileMark = ShelfstileMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfstileStats = ShelfstileStats.Empty
        private set

    /** 当前门槛高（已钳制）。 */
    private var thresholdHeightMm: Float = 0f

    /** 当前踏面深（已钳制）。 */
    private var treadDepthMm: Float = TREAD_MIN

    /** 是否已设门槛（判据⑥ Empty 口径）。 */
    private var heightKnown: Boolean = false

    /** 是否已设踏面深；未设前默认 80mm 不触发磕碰标记，避免空数据误报。 */
    private var treadKnown: Boolean = false

    /** 当前磕碰标记（快照回读）。 */
    private var stubbed: Boolean = false

    /** 当前省力度（快照回读）。 */
    private var ease: Float = 0f

    /** 上一条原始门槛高；用于判据⑤幂等比对。 */
    private var rawHeight: Float? = null

    /** 上一条原始踏面深；用于判据⑤幂等比对。 */
    private var rawTread: Float? = null

    /** 降级置位：发生过 clamped / stubbed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfstileEvent): StileState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfstileEvent.SetHeight -> onSetHeight(event.h)
            is ShelfstileEvent.SetTread -> onSetTread(event.d)
            ShelfstileEvent.Reset -> onReset()
        }
    }

    private fun onSetHeight(h: Float): StileState {
        if (stage == ShelfstileStage.Failed) {
            return reject()
        }
        if (h.isNaN() || h.isInfinite()) {
            fail("门槛高非有限值：$h")
            return state
        }
        heightKnown = true

        // 判据⑤：连续同高同深幂等，早退不改状态，避免重复累加磕碰 / 钳制计数。
        val idempotent = rawHeight != null && rawHeight == h && rawTread != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfstileMark.IDEMPOTENT
            return publish()
        }

        val clamped = h < HEIGHT_MIN || h > HEIGHT_MAX
        thresholdHeightMm = h.coerceIn(HEIGHT_MIN, HEIGHT_MAX)
        rawHeight = h

        recomputeEase()
        stubbed = thresholdHeightMm > STUB_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfstileMark.CLAMPED
            }
            stubbed -> {
                degraded = true
                stats = stats.copy(stubbedCount = stats.stubbedCount + 1)
                lastMark = ShelfstileMark.STUBBED
            }
            else -> lastMark = ShelfstileMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTread(d: Float): StileState {
        if (stage == ShelfstileStage.Failed) {
            return reject()
        }
        // 判据⑥：未设门槛时踏面深上报被拒，快照保持 Empty。
        if (!heightKnown) {
            return reject()
        }
        if (d.isNaN() || d.isInfinite()) {
            fail("踏面深非有限值：$d")
            return state
        }
        treadKnown = true

        // 判据⑤：连续同深同高幂等，早退不改状态。
        val idempotent = rawHeight != null && rawTread != null && rawTread == d
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfstileMark.IDEMPOTENT
            return publish()
        }

        val clamped = d < TREAD_MIN || d > TREAD_MAX
        treadDepthMm = d.coerceIn(TREAD_MIN, TREAD_MAX)
        rawTread = d

        recomputeEase()
        // 磕碰由门槛高维度判定：踏面事件只回读快照标记，不重复累计磕碰计数，避免同态双计。
        stubbed = thresholdHeightMm > STUB_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ShelfstileMark.CLAMPED
        } else {
            lastMark = ShelfstileMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：省力度 = min(1, (1 − 高/120)×0.6 + 深/400×0.4)，再钳到 [0, 1]。 */
    private fun recomputeEase() {
        val heightPart = (HEIGHT_BASE - thresholdHeightMm) / HEIGHT_BASE * HEIGHT_WEIGHT
        val treadPart = treadDepthMm / TREAD_BASE * TREAD_WEIGHT
        val rawEase = heightPart + treadPart
        ease = min(EASE_MAX, rawEase.coerceIn(EASE_MIN, EASE_MAX))
    }

    private fun onReset(): StileState {
        thresholdHeightMm = 0f
        treadDepthMm = TREAD_MIN
        heightKnown = false
        treadKnown = false
        stubbed = false
        ease = 0f
        rawHeight = null
        rawTread = null
        degraded = false
        stage = ShelfstileStage.Empty
        reason = null
        lastMark = ShelfstileMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfstileStage.Failed) {
            return
        }
        stage = when {
            !heightKnown -> ShelfstileStage.Empty
            degraded -> ShelfstileStage.Degraded
            else -> ShelfstileStage.Ready
        }
    }

    private fun reject(): StileState {
        lastMark = ShelfstileMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfstileStage.Failed
        lastMark = ShelfstileMark.INVALID
    }

    private fun publish(): StileState {
        state = StileState(
            spec = StileSpec(thresholdHeightMm = thresholdHeightMm, treadDepthMm = treadDepthMm),
            ease = ease,
            stubbed = stubbed,
        )
        return state
    }
}
