package io.legado.app.core.host.inkwatchet

import kotlin.math.min

/**
 * 淡靛蓝状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，稀释度钳制、
 * 浅青灰度折算与浑浊判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① dilution 钳到 [0, 1]，越界计 clamped。
 * - ② greyWhite 钳到 [0, 1]，越界计 clamped。
 * - ③ paleness = min(1, 稀释×0.6 + 灰白×0.4)，钳到 [0, 1]。
 * - ④ greyWhite > 0.85 时 murky=true，计 murky。
 * - ⑤ 同稀释同灰白幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / murky）/ Empty（未设稀释）/ Failed。
 */
class InkwatchetHost {

    private companion object {
        /** 稀释度下限（判据①）。 */
        const val DIL_MIN = 0f

        /** 稀释度上限（判据①）。 */
        const val DIL_MAX = 1f

        /** 灰白调下限（判据②）。 */
        const val GREY_MIN = 0f

        /** 灰白调上限（判据②）。 */
        const val GREY_MAX = 1f

        /** 稀释项权重（判据③）。 */
        const val DIL_WEIGHT = 0.6f

        /** 灰白项权重（判据③）。 */
        const val GREY_WEIGHT = 0.4f

        /** 灰度归一上限（判据③）。 */
        const val PALENESS_MAX = 1f

        /** 浑浊闸门：灰白调严格大于 0.85 判浑浊（判据④）。 */
        const val MURKY_GATE = 0.85f
    }

    /** 当前淡靛蓝快照（不可变，外部只读）。 */
    var state: WatchetState = WatchetState(
        spec = WatchetSpec(dilution = 0f, greyWhite = 0f),
        paleness = 0f,
        murky = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkwatchetStage = InkwatchetStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkwatchetMark = InkwatchetMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkwatchetStats = InkwatchetStats.Empty
        private set

    /** 当前稀释度（已钳制）。 */
    private var dilution: Float = 0f

    /** 当前灰白调（已钳制）。 */
    private var grey: Float = 0f

    /** 是否已设稀释度（判据⑥ Empty 口径）。 */
    private var dilKnown: Boolean = false

    /** 是否已设灰白调；未设前不触发浑浊标记，避免空数据误报。 */
    private var greyKnown: Boolean = false

    /** 当前浑浊标记（快照回读）。 */
    private var murky: Boolean = false

    /** 当前浅青灰度（快照回读）。 */
    private var paleness: Float = 0f

    /** 上一条原始稀释度；用于判据⑤幂等比对。 */
    private var rawDil: Float? = null

    /** 上一条原始灰白调；用于判据⑤幂等比对。 */
    private var rawGrey: Float? = null

    /** 降级置位：发生过 clamped / murky 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkwatchetEvent): WatchetState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkwatchetEvent.SetDilution -> onSetDilution(event.v)
            is InkwatchetEvent.SetGrey -> onSetGrey(event.v)
            InkwatchetEvent.Reset -> onReset()
        }
    }

    private fun onSetDilution(v: Float): WatchetState {
        if (stage == InkwatchetStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("稀释度非有限值：$v")
            return state
        }
        dilKnown = true

        // 判据⑤：连续同稀释同灰白幂等，早退不改状态，避免重复累计浑浊 / 钳制计数。
        val idempotent = rawDil != null && rawDil == v && rawGrey != null && rawGrey == grey
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkwatchetMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < DIL_MIN || v > DIL_MAX
        dilution = v.coerceIn(DIL_MIN, DIL_MAX)
        rawDil = v
        rawGrey = grey

        recomputePaleness()
        // 浑浊由灰白闸门判定：稀释事件只回读快照标记，不重复累计浑浊计数，也不发浑浊标记，避免同态双计；
        // 灰白调未设前不触发浑浊，避免空数据误报。
        murky = greyKnown && grey > MURKY_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InkwatchetMark.CLAMPED
        } else {
            lastMark = InkwatchetMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetGrey(v: Float): WatchetState {
        if (stage == InkwatchetStage.Failed) {
            return reject()
        }
        // 判据⑥：未设稀释度时灰白上报被拒，快照保持 Empty。
        if (!dilKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("灰白调非有限值：$v")
            return state
        }
        greyKnown = true

        // 判据⑤：连续同灰白同稀释幂等，早退不改状态。
        val idempotent = rawDil != null && rawGrey != null && rawGrey == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkwatchetMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < GREY_MIN || v > GREY_MAX
        grey = v.coerceIn(GREY_MIN, GREY_MAX)
        rawGrey = v

        recomputePaleness()
        murky = grey > MURKY_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkwatchetMark.CLAMPED
            }
            murky -> {
                degraded = true
                stats = stats.copy(murkyCount = stats.murkyCount + 1)
                lastMark = InkwatchetMark.MURKY
            }
            else -> lastMark = InkwatchetMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：灰度 = min(1, 稀释×0.6 + 灰白×0.4)，再钳到 [0, 1]。 */
    private fun recomputePaleness() {
        val dilPart = dilution * DIL_WEIGHT
        val greyPart = grey * GREY_WEIGHT
        val rawPaleness = dilPart + greyPart
        paleness = min(PALENESS_MAX, rawPaleness.coerceIn(0f, PALENESS_MAX))
    }

    private fun onReset(): WatchetState {
        dilution = 0f
        grey = 0f
        dilKnown = false
        greyKnown = false
        murky = false
        paleness = 0f
        rawDil = null
        rawGrey = null
        degraded = false
        stage = InkwatchetStage.Empty
        reason = null
        lastMark = InkwatchetMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkwatchetStage.Failed) {
            return
        }
        stage = when {
            !dilKnown -> InkwatchetStage.Empty
            degraded -> InkwatchetStage.Degraded
            else -> InkwatchetStage.Ready
        }
    }

    private fun reject(): WatchetState {
        lastMark = InkwatchetMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkwatchetStage.Failed
        lastMark = InkwatchetMark.INVALID
    }

    private fun publish(): WatchetState {
        state = WatchetState(
            spec = WatchetSpec(dilution = dilution, greyWhite = grey),
            paleness = paleness,
            murky = murky,
        )
        return state
    }
}
