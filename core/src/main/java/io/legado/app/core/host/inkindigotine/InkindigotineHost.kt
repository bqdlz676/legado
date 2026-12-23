package io.legado.app.core.host.inkindigotine

import kotlin.math.min

/**
 * 靛蓝状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，色素 / 酸碱度钳制、
 * 深沉度折算与泛灰判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖
 * 系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① pigmentRatio 钳到 [0, 1]，越界计 clamped。
 * - ② vatAlkalinity 钳到 [0, 1]，越界计 clamped。
 * - ③ depth = min(1, 色素×0.7 + 酸碱度×0.3)，钳到 [0, 1]。
 * - ④ vatAlkalinity < 0.25 时 greyed=true，计 greyed。
 * - ⑤ 同色素同酸碱度幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / greyed）/ Empty（未设色素）/ Failed。
 */
class InkindigotineHost {

    private companion object {
        /** 色素占比下限（判据①）。 */
        const val PIGMENT_MIN = 0f

        /** 色素占比上限（判据①）。 */
        const val PIGMENT_MAX = 1f

        /** 酸碱度下限（判据②）。 */
        const val VAT_MIN = 0f

        /** 酸碱度上限（判据②）。 */
        const val VAT_MAX = 1f

        /** 色素项深沉度权重（判据③）。 */
        const val PIGMENT_WEIGHT = 0.7f

        /** 酸碱度项深沉度权重（判据③）。 */
        const val VAT_WEIGHT = 0.3f

        /** 深沉度下限（判据③）。 */
        const val DEPTH_MIN = 0f

        /** 深沉度上限（判据③）。 */
        const val DEPTH_MAX = 1f

        /** 泛灰闸门：酸碱度严格小于 0.25 才计入（判据④）。 */
        const val GREY_GATE = 0.25f
    }

    /** 当前靛蓝快照（不可变，外部只读）。 */
    var state: IndigotineState = IndigotineState(
        spec = IndigotineSpec(pigmentRatio = PIGMENT_MIN, vatAlkalinity = VAT_MIN),
        depth = 0f,
        greyed = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkindigotineStage = InkindigotineStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkindigotineMark = InkindigotineMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkindigotineStats = InkindigotineStats.Empty
        private set

    /** 当前色素占比（已钳制）。 */
    private var pigment: Float = PIGMENT_MIN

    /** 当前酸碱度（已钳制）。 */
    private var vat: Float = VAT_MIN

    /** 是否已设色素占比（判据⑥ Empty 口径）。 */
    private var pigmentKnown: Boolean = false

    /** 是否已设酸碱度；未设前不触发泛灰标记，避免空数据误报。 */
    private var vatKnown: Boolean = false

    /** 当前泛灰标记（快照回读）。 */
    private var greyed: Boolean = false

    /** 当前深沉度（快照回读）。 */
    private var depth: Float = 0f

    /** 上一条原始色素；用于判据⑤幂等比对。 */
    private var rawPigment: Float? = null

    /** 上一条原始酸碱度；用于判据⑤幂等比对。 */
    private var rawVat: Float? = null

    /** 降级置位：发生过 clamped / greyed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkindigotineEvent): IndigotineState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkindigotineEvent.SetPigment -> onSetPigment(event.v)
            is InkindigotineEvent.SetVat -> onSetVat(event.v)
            InkindigotineEvent.Reset -> onReset()
        }
    }

    private fun onSetPigment(v: Float): IndigotineState {
        if (stage == InkindigotineStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("靛蓝素含量非有限值：$v")
            return state
        }
        pigmentKnown = true

        // 判据⑤：连续同色素同酸碱度幂等；守卫按本维 raw 入参 + 另一维已设判定，
        // 幂等不抢先于钳制判定，IDEMPOTENT 不顶掉 CLAMPED。
        val idempotent = rawPigment != null && rawPigment == v && rawVat != null

        val clamped = v < PIGMENT_MIN || v > PIGMENT_MAX
        pigment = v.coerceIn(PIGMENT_MIN, PIGMENT_MAX)
        rawPigment = v

        recomputeDepth()
        // 泛灰由酸碱度闸门判定：色素事件只回读快照标记，不重复累计泛灰计数，避免同态双计。
        greyed = vatKnown && vat < GREY_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkindigotineMark.CLAMPED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkindigotineMark.IDEMPOTENT
            }
            else -> lastMark = InkindigotineMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onSetVat(v: Float): IndigotineState {
        if (stage == InkindigotineStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("还原浴酸碱度非有限值：$v")
            return state
        }
        // 判据⑥：未设色素占比时酸碱度上报被拒，快照保持 Empty。
        if (!pigmentKnown) {
            return reject()
        }
        vatKnown = true

        // 判据⑤：连续同酸碱度同色素幂等；守卫按本维 raw 入参 + 另一维已设判定。
        val idempotent = rawPigment != null && rawVat != null && rawVat == v

        val clamped = v < VAT_MIN || v > VAT_MAX
        vat = v.coerceIn(VAT_MIN, VAT_MAX)
        rawVat = v

        recomputeDepth()
        val wasGreyed = greyed
        val greyedNow = vat < GREY_GATE
        greyed = greyedNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkindigotineMark.CLAMPED
            }
            greyedNow -> {
                degraded = true
                if (!wasGreyed) {
                    stats = stats.copy(greyedCount = stats.greyedCount + 1)
                }
                lastMark = InkindigotineMark.GREYED
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = InkindigotineMark.IDEMPOTENT
            }
            else -> lastMark = InkindigotineMark.PLAIN
        }
        refreshStage()
        return publish()
    }

    /** 判据③：深沉度 = min(1, 色素×0.7 + 酸碱度×0.3)，再钳到 [0, 1]。 */
    private fun recomputeDepth() {
        val pigmentPart = pigment * PIGMENT_WEIGHT
        val vatPart = vat * VAT_WEIGHT
        val rawDepth = pigmentPart + vatPart
        depth = min(DEPTH_MAX, rawDepth.coerceIn(DEPTH_MIN, DEPTH_MAX))
    }

    private fun onReset(): IndigotineState {
        pigment = PIGMENT_MIN
        vat = VAT_MIN
        pigmentKnown = false
        vatKnown = false
        greyed = false
        depth = 0f
        rawPigment = null
        rawVat = null
        degraded = false
        stage = InkindigotineStage.Empty
        reason = null
        lastMark = InkindigotineMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkindigotineStage.Failed) {
            return
        }
        stage = when {
            !pigmentKnown -> InkindigotineStage.Empty
            degraded -> InkindigotineStage.Degraded
            else -> InkindigotineStage.Ready
        }
    }

    private fun reject(): IndigotineState {
        lastMark = InkindigotineMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkindigotineStage.Failed
        lastMark = InkindigotineMark.INVALID
    }

    private fun publish(): IndigotineState {
        state = IndigotineState(
            spec = IndigotineSpec(pigmentRatio = pigment, vatAlkalinity = vat),
            depth = depth,
            greyed = greyed,
        )
        return state
    }
}
