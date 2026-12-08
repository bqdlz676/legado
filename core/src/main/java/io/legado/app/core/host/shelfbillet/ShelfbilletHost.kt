package io.legado.app.core.host.shelfbillet

import io.legado.app.core.host.shelfbillet.BilletSpec
import io.legado.app.core.host.shelfbillet.BilletState
import io.legado.app.core.host.shelfbillet.ShelfbilletEvent
import io.legado.app.core.host.shelfbillet.ShelfbilletMark
import io.legado.app.core.host.shelfbillet.ShelfbilletStage
import io.legado.app.core.host.shelfbillet.ShelfbilletStats
import kotlin.math.min

/**
 * 线脚条状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，条数 / 间距钳制、
 * 节奏折算与断续判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① billetCount 钳到 [4, 40]，越界计 clamped。
 * - ② spacingMm 钳到 [5, 60]，越界计 clamped。
 * - ③ rhythm = min(1, 条/40×0.5 + 距/60×0.5)，钳到 [0, 1]。
 * - ④ spacingMm < 8 时 broken=true，计 broken。
 * - ⑤ 同条同距幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / broken）/ Empty（未设条数）/ Failed。
 */
class ShelfbilletHost {

    private companion object {
        /** 条数下限（判据①）。 */
        const val COUNT_MIN = 4

        /** 条数上限（判据①）。 */
        const val COUNT_MAX = 40

        /** 条数归一基准：40 条满幅（判据③）。 */
        const val COUNT_BASE = 40f

        /** 条数项权重（判据③）。 */
        const val COUNT_WEIGHT = 0.5f

        /** 间距下限（判据②）。 */
        const val SPACING_MIN = 5f

        /** 间距上限（判据②）。 */
        const val SPACING_MAX = 60f

        /** 间距归一基准：60 毫米满幅（判据③）。 */
        const val SPACING_BASE = 60f

        /** 间距项权重（判据③）。 */
        const val SPACING_WEIGHT = 0.5f

        /** 节奏归一下限（判据③）。 */
        const val RHYTHM_MIN = 0f

        /** 节奏归一上限（判据③）。 */
        const val RHYTHM_MAX = 1f

        /** 断续闸门：间距严格小于 8 毫米才判断续（判据④）。 */
        const val BROKEN_GATE = 8f
    }

    /** 当前线脚条快照（不可变，外部只读）。 */
    var state: BilletState = BilletState(
        spec = BilletSpec(billetCount = COUNT_MIN, spacingMm = SPACING_MIN),
        rhythm = 0f,
        broken = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfbilletStage = ShelfbilletStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfbilletMark = ShelfbilletMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfbilletStats = ShelfbilletStats.Empty
        private set

    /** 当前条数（已钳制）。 */
    private var count: Int = COUNT_MIN

    /** 当前条间距（已钳制）。 */
    private var spacing: Float = SPACING_MIN

    /** 是否已设条数（判据⑥ Empty 口径）。 */
    private var countKnown: Boolean = false

    /** 是否已设间距；未设前不触发断续标记，避免空数据误报。 */
    private var spacingKnown: Boolean = false

    /** 当前断续标记（快照回读）。 */
    private var broken: Boolean = false

    /** 当前线脚节奏度（快照回读）。 */
    private var rhythm: Float = 0f

    /** 上一条原始条数；用于判据⑤幂等比对。 */
    private var rawCount: Int? = null

    /** 上一条原始间距；用于判据⑤幂等比对。 */
    private var rawSpacing: Float? = null

    /** 降级置位：发生过 clamped / broken 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfbilletEvent): BilletState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfbilletEvent.SetCount -> onSetCount(event.n)
            is ShelfbilletEvent.SetSpacing -> onSetSpacing(event.v)
            ShelfbilletEvent.Reset -> onReset()
        }
    }

    private fun onSetCount(n: Int): BilletState {
        if (stage == ShelfbilletStage.Failed) {
            return reject()
        }

        // 判据⑤：连续同条同距幂等，早退不改状态，避免重复累加断续 / 钳制计数。
        val idempotent = rawCount != null && rawCount == n && rawSpacing != null && rawSpacing == spacing
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfbilletMark.IDEMPOTENT
            return publish()
        }

        countKnown = true
        val clamped = n < COUNT_MIN || n > COUNT_MAX
        count = n.coerceIn(COUNT_MIN, COUNT_MAX)
        rawCount = n
        rawSpacing = spacing

        recomputeRhythm()
        // 断续由间距闸门判定；条数事件只回读快照标记，不重复累计断续计数，避免同态双计。
        broken = spacingKnown && spacing < BROKEN_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ShelfbilletMark.CLAMPED
        } else {
            lastMark = ShelfbilletMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetSpacing(v: Float): BilletState {
        if (stage == ShelfbilletStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("条间距非有限值：$v")
            return state
        }
        // 判据⑥：未设条数时间距上报被拒，快照保持 Empty。
        if (!countKnown) {
            return reject()
        }

        // 判据⑤：连续同距同条幂等，早退不改状态。
        val idempotent = rawSpacing != null && rawSpacing == v && rawCount != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfbilletMark.IDEMPOTENT
            return publish()
        }

        spacingKnown = true
        val clamped = v < SPACING_MIN || v > SPACING_MAX
        spacing = v.coerceIn(SPACING_MIN, SPACING_MAX)
        rawSpacing = v

        recomputeRhythm()
        // 钳制与断续两条判定独立：各自计数，标记按优先口径落 CLAMPED。
        broken = spacing < BROKEN_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (broken) {
            degraded = true
            stats = stats.copy(brokenCount = stats.brokenCount + 1)
        }
        lastMark = when {
            clamped -> ShelfbilletMark.CLAMPED
            broken -> ShelfbilletMark.BROKEN
            else -> ShelfbilletMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：节奏 = min(1, 条/40×0.5 + 距/60×0.5)，再钳到 [0, 1]。 */
    private fun recomputeRhythm() {
        val countPart = count.toFloat() / COUNT_BASE * COUNT_WEIGHT
        val spacingPart = spacing / SPACING_BASE * SPACING_WEIGHT
        val rawRhythm = countPart + spacingPart
        rhythm = min(RHYTHM_MAX, rawRhythm.coerceIn(RHYTHM_MIN, RHYTHM_MAX))
    }

    private fun onReset(): BilletState {
        count = COUNT_MIN
        spacing = SPACING_MIN
        countKnown = false
        spacingKnown = false
        broken = false
        rhythm = 0f
        rawCount = null
        rawSpacing = null
        degraded = false
        stage = ShelfbilletStage.Empty
        reason = null
        lastMark = ShelfbilletMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfbilletStage.Failed) {
            return
        }
        stage = when {
            !countKnown -> ShelfbilletStage.Empty
            degraded -> ShelfbilletStage.Degraded
            else -> ShelfbilletStage.Ready
        }
    }

    private fun reject(): BilletState {
        lastMark = ShelfbilletMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfbilletStage.Failed
        lastMark = ShelfbilletMark.INVALID
    }

    private fun publish(): BilletState {
        state = BilletState(
            spec = BilletSpec(billetCount = count, spacingMm = spacing),
            rhythm = rhythm,
            broken = broken,
        )
        return state
    }
}
