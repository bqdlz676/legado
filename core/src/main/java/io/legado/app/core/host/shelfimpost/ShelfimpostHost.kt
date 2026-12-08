package io.legado.app.core.host.shelfimpost

import io.legado.app.core.host.shelfimpost.ImpostSpec
import io.legado.app.core.host.shelfimpost.ImpostState
import io.legado.app.core.host.shelfimpost.ShelfimpostEvent
import io.legado.app.core.host.shelfimpost.ShelfimpostMark
import io.legado.app.core.host.shelfimpost.ShelfimpostStage
import io.legado.app.core.host.shelfimpost.ShelfimpostStats
import kotlin.math.min

/**
 * 拱基状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，宽度 / 矢高钳制、
 * 承托力折算与亏卷判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① bearingWidthMm 钳到 [20, 500]，越界计 clamped。
 * - ② riseHeightMm 钳到 [0, 240]，越界计 clamped。
 * - ③ support = min(1, 宽/500×0.6 + 高/240×0.4)，钳到 [0, 1]。
 * - ④ riseHeightMm < 8f 时 undercut=true，计 undercut。
 * - ⑤ 同宽同高幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / undercut）/ Empty（未设拱脚）/ Failed。
 */
class ShelfimpostHost {

    private companion object {
        /** 拱脚宽度下限（判据①）。 */
        const val WIDTH_MIN = 20f

        /** 拱脚宽度上限（判据①）。 */
        const val WIDTH_MAX = 500f

        /** 宽度折算基准：500 毫米时宽度项为 1（判据③）。 */
        const val WIDTH_BASE = 500f

        /** 宽度项权重（判据③）。 */
        const val WIDTH_WEIGHT = 0.6f

        /** 拱矢高下限（判据②）。 */
        const val HEIGHT_MIN = 0f

        /** 拱矢高上限（判据②）。 */
        const val HEIGHT_MAX = 240f

        /** 矢高折算基准：240 毫米时矢高项为 1（判据③）。 */
        const val HEIGHT_BASE = 240f

        /** 矢高项权重（判据③）。 */
        const val HEIGHT_WEIGHT = 0.4f

        /** 承托力归一下限（判据③）。 */
        const val SUPPORT_MIN = 0f

        /** 承托力归一上限（判据③）。 */
        const val SUPPORT_MAX = 1f

        /** 亏卷闸门：矢高严格小于 8 毫米才判亏卷（判据④）。 */
        const val UNDERCUT_GATE = 8f
    }

    /** 当前拱基快照（不可变，外部只读）。 */
    var state: ImpostState = ImpostState(
        spec = ImpostSpec(bearingWidthMm = WIDTH_MIN, riseHeightMm = HEIGHT_MIN),
        support = 0f,
        undercut = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfimpostStage = ShelfimpostStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfimpostMark = ShelfimpostMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfimpostStats = ShelfimpostStats.Empty
        private set

    /** 当前拱脚宽度（已钳制）。 */
    private var width: Float = WIDTH_MIN

    /** 当前拱矢高（已钳制）。 */
    private var height: Float = HEIGHT_MIN

    /** 是否已设拱脚宽度（判据⑥ Empty 口径）。 */
    private var widthKnown: Boolean = false

    /** 是否已设矢高；未设前不触发亏卷标记，避免空数据误报。 */
    private var heightKnown: Boolean = false

    /** 当前亏卷标记（快照回读）。 */
    private var undercut: Boolean = false

    /** 当前承托力（快照回读）。 */
    private var support: Float = 0f

    /** 上一条原始宽度；用于判据⑤幂等比对。 */
    private var rawWidth: Float? = null

    /** 上一条原始矢高；用于判据⑤幂等比对。 */
    private var rawHeight: Float? = null

    /** 降级置位：发生过 clamped / undercut 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfimpostEvent): ImpostState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfimpostEvent.SetWidth -> onSetWidth(event.v)
            is ShelfimpostEvent.SetHeight -> onSetHeight(event.v)
            ShelfimpostEvent.Reset -> onReset()
        }
    }

    private fun onSetWidth(v: Float): ImpostState {
        if (stage == ShelfimpostStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("拱脚宽度非有限值：$v")
            return state
        }
        widthKnown = true

        // 判据⑤：连续同宽同高幂等，早退不改状态，避免重复累加亏卷 / 钳制计数。
        val idempotent = rawWidth != null && rawWidth == v && rawHeight != null && rawHeight == height
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfimpostMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < WIDTH_MIN || v > WIDTH_MAX
        width = v.coerceIn(WIDTH_MIN, WIDTH_MAX)
        rawWidth = v
        rawHeight = height

        recomputeSupport()
        // 亏卷由矢高闸门判定；宽度事件只回读快照标记，不重复累计亏卷计数，避免同态双计。
        undercut = widthKnown && heightKnown && height < UNDERCUT_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ShelfimpostMark.CLAMPED
        } else {
            lastMark = ShelfimpostMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetHeight(v: Float): ImpostState {
        if (stage == ShelfimpostStage.Failed) {
            return reject()
        }
        // 判据⑥：未设拱脚宽度时矢高上报被拒，快照保持 Empty。
        if (!widthKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("拱矢高非有限值：$v")
            return state
        }
        heightKnown = true

        // 判据⑤：连续同高同宽幂等，早退不改状态。
        val idempotent = rawWidth != null && rawHeight != null && rawHeight == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfimpostMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < HEIGHT_MIN || v > HEIGHT_MAX
        height = v.coerceIn(HEIGHT_MIN, HEIGHT_MAX)
        rawHeight = v

        recomputeSupport()
        undercut = height < UNDERCUT_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfimpostMark.CLAMPED
            }
            undercut -> {
                degraded = true
                stats = stats.copy(undercutCount = stats.undercutCount + 1)
                lastMark = ShelfimpostMark.UNDERCUT
            }
            else -> lastMark = ShelfimpostMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：承托力 = min(1, 宽/500×0.6 + 高/240×0.4)，再钳到 [0, 1]。 */
    private fun recomputeSupport() {
        val widthPart = width / WIDTH_BASE * WIDTH_WEIGHT
        val heightPart = height / HEIGHT_BASE * HEIGHT_WEIGHT
        val rawSupport = widthPart + heightPart
        support = min(SUPPORT_MAX, rawSupport.coerceIn(SUPPORT_MIN, SUPPORT_MAX))
    }

    private fun onReset(): ImpostState {
        width = WIDTH_MIN
        height = HEIGHT_MIN
        widthKnown = false
        heightKnown = false
        undercut = false
        support = 0f
        rawWidth = null
        rawHeight = null
        degraded = false
        stage = ShelfimpostStage.Empty
        reason = null
        lastMark = ShelfimpostMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfimpostStage.Failed) {
            return
        }
        stage = when {
            !widthKnown -> ShelfimpostStage.Empty
            degraded -> ShelfimpostStage.Degraded
            else -> ShelfimpostStage.Ready
        }
    }

    private fun reject(): ImpostState {
        lastMark = ShelfimpostMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfimpostStage.Failed
        lastMark = ShelfimpostMark.INVALID
    }

    private fun publish(): ImpostState {
        state = ImpostState(
            spec = ImpostSpec(bearingWidthMm = width, riseHeightMm = height),
            support = support,
            undercut = undercut,
        )
        return state
    }
}
