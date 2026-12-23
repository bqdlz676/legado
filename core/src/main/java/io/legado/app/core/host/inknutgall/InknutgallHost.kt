package io.legado.app.core.host.inknutgall

import io.legado.app.core.host.inknutgall.GallnutSpec
import io.legado.app.core.host.inknutgall.GallnutState
import io.legado.app.core.host.inknutgall.InknutgallEvent
import io.legado.app.core.host.inknutgall.InknutgallMark
import io.legado.app.core.host.inknutgall.InknutgallStage
import io.legado.app.core.host.inknutgall.InknutgallStats
import kotlin.math.min

/**
 * 五倍子墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，单宁 / 铁盐钳制、
 * 墨黑坚度折算与沉淀判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① tanninRatio 钳到 [0, 1]，越界计 clamped。
 * - ② ironSaltRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ inkBlack = min(1, 单宁×0.6 + 铁盐×0.4)，钳到 [0, 1]。
 * - ④ ironSaltRatio > 0.75 时 sediment=true，计 sediment。
 * - ⑤ 同单宁同铁盐幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / sediment）/ Empty（未设单宁）/ Failed。
 */
class InknutgallHost {

    private companion object {
        /** 单宁比例下限（判据①）。 */
        const val TANNIN_MIN = 0f

        /** 单宁比例上限（判据①）。 */
        const val TANNIN_MAX = 1f

        /** 铁盐比例下限（判据②）。 */
        const val IRON_MIN = 0f

        /** 铁盐比例上限（判据②）。 */
        const val IRON_MAX = 1f

        /** 单宁项权重（判据③）。 */
        const val TANNIN_WEIGHT = 0.6f

        /** 铁盐项权重（判据③）。 */
        const val IRON_WEIGHT = 0.4f

        /** 墨黑坚度下限（判据③）。 */
        const val BLACK_MIN = 0f

        /** 墨黑坚度上限（判据③）。 */
        const val BLACK_MAX = 1f

        /** 沉淀铁盐闸门：铁盐比严格大于 0.75 才计入（判据④）。 */
        const val SEDIMENT_IRON_GATE = 0.75f
    }

    /** 当前五倍子墨快照（不可变，外部只读）。 */
    var state: GallnutState = GallnutState(
        spec = GallnutSpec(tanninRatio = TANNIN_MIN, ironSaltRatio = IRON_MIN),
        inkBlack = 0f,
        sediment = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InknutgallStage = InknutgallStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InknutgallMark = InknutgallMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InknutgallStats = InknutgallStats.Empty
        private set

    /** 当前单宁比例（已钳制）。 */
    private var tannin: Float = TANNIN_MIN

    /** 当前铁盐比例（已钳制）。 */
    private var iron: Float = IRON_MIN

    /** 是否已设单宁（判据⑥ Empty 口径）。 */
    private var tanninKnown: Boolean = false

    /** 是否已设铁盐；未设前不触发沉淀标记，避免空数据误报。 */
    private var ironKnown: Boolean = false

    /** 当前沉淀标记（快照回读）。 */
    private var sediment: Boolean = false

    /** 当前墨黑坚度（快照回读）。 */
    private var inkBlack: Float = 0f

    /** 上一条原始单宁比例；用于判据⑤幂等比对。 */
    private var rawTannin: Float? = null

    /** 上一条原始铁盐比例；用于判据⑤幂等比对。 */
    private var rawIron: Float? = null

    /** 降级置位：发生过 clamped / sediment 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InknutgallEvent): GallnutState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InknutgallEvent.SetTannin -> onSetTannin(event.v)
            is InknutgallEvent.SetIron -> onSetIron(event.v)
            InknutgallEvent.Reset -> onReset()
        }
    }

    private fun onSetTannin(v: Float): GallnutState {
        if (stage == InknutgallStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("单宁比例非有限值：$v")
            return state
        }
        tanninKnown = true

        // 判据⑤：连续同单宁同铁盐幂等，早退不改状态，避免重复累加沉淀 / 钳制计数。
        val idempotent = rawTannin != null && rawTannin == v && rawIron != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InknutgallMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < TANNIN_MIN || v > TANNIN_MAX
        tannin = v.coerceIn(TANNIN_MIN, TANNIN_MAX)
        rawTannin = v

        recomputeInkBlack()
        // 沉淀由铁盐闸门共同判定：单宁事件只回读快照标记，不重复累计沉淀计数，避免同态双计。
        sediment = ironKnown && iron > SEDIMENT_IRON_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InknutgallMark.CLAMPED
        } else {
            lastMark = InknutgallMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetIron(v: Float): GallnutState {
        if (stage == InknutgallStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("铁盐比例非有限值：$v")
            return state
        }
        // 判据⑥：未设单宁时铁盐上报被拒，快照保持 Empty。
        if (!tanninKnown) {
            return reject()
        }
        ironKnown = true

        // 判据⑤：连续同铁盐同单宁幂等，早退不改状态。
        val idempotent = rawTannin != null && rawIron != null && rawIron == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InknutgallMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < IRON_MIN || v > IRON_MAX
        iron = v.coerceIn(IRON_MIN, IRON_MAX)
        rawIron = v

        recomputeInkBlack()
        sediment = iron > SEDIMENT_IRON_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InknutgallMark.CLAMPED
            }
            sediment -> {
                degraded = true
                stats = stats.copy(sedimentCount = stats.sedimentCount + 1)
                lastMark = InknutgallMark.SEDIMENT
            }
            else -> lastMark = InknutgallMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：inkBlack = min(1, 单宁×0.6 + 铁盐×0.4)，再钳到 [0, 1]。 */
    private fun recomputeInkBlack() {
        val tanninPart = tannin * TANNIN_WEIGHT
        val ironPart = iron * IRON_WEIGHT
        inkBlack = min(BLACK_MAX, (tanninPart + ironPart).coerceIn(BLACK_MIN, BLACK_MAX))
    }

    private fun onReset(): GallnutState {
        tannin = TANNIN_MIN
        iron = IRON_MIN
        tanninKnown = false
        ironKnown = false
        sediment = false
        inkBlack = 0f
        rawTannin = null
        rawIron = null
        degraded = false
        stage = InknutgallStage.Empty
        reason = null
        lastMark = InknutgallMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InknutgallStage.Failed) {
            return
        }
        stage = when {
            !tanninKnown -> InknutgallStage.Empty
            degraded -> InknutgallStage.Degraded
            else -> InknutgallStage.Ready
        }
    }

    private fun reject(): GallnutState {
        lastMark = InknutgallMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InknutgallStage.Failed
        lastMark = InknutgallMark.INVALID
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): GallnutState {
        state = GallnutState(
            spec = GallnutSpec(tanninRatio = tannin, ironSaltRatio = iron),
            inkBlack = inkBlack,
            sediment = sediment,
        )
        return state
    }
}
