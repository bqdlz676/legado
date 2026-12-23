package io.legado.app.core.host.inkcarmine

import io.legado.app.core.host.inkcarmine.CarmineSpec
import io.legado.app.core.host.inkcarmine.CarmineState
import io.legado.app.core.host.inkcarmine.InkcarmineEvent
import io.legado.app.core.host.inkcarmine.InkcarmineMark
import io.legado.app.core.host.inkcarmine.InkcarmineStage
import io.legado.app.core.host.inkcarmine.InkcarmineStats
import kotlin.math.min

/**
 * 洋红墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，酸浓度 / 媒染剂比例钳制、
 * 饱和指数折算与渗化判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① acidRatio 钳到 [0, 1]，越界计 clamped。
 * - ② mordantRatio 钳到 [0, 0.8]，越界计 clamped。
 * - ③ saturation = min(1, 酸×0.7 + 媒染剂/0.8×0.3)，钳到 [0, 1]。
 * - ④ mordantRatio < 0.1 时 bled=true，计 bled。
 * - ⑤ 同酸同媒染剂幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / bled）/ Empty（未设胭脂酸）/ Failed。
 */
class InkcarmineHost {

    private companion object {
        /** 酸浓度下限（判据①）。 */
        const val ACID_MIN = 0f

        /** 酸浓度上限（判据①）。 */
        const val ACID_MAX = 1f

        /** 媒染剂比例下限（判据②）。 */
        const val MORDANT_MIN = 0f

        /** 媒染剂比例上限（判据②）。 */
        const val MORDANT_MAX = 0.8f

        /** 酸项权重（判据③）。 */
        const val ACID_WEIGHT = 0.7f

        /** 媒染剂折算基准：0.8 时媒染剂项为 1（判据③）。 */
        const val MORDANT_BASE = 0.8f

        /** 媒染剂项权重（判据③）。 */
        const val MORDANT_WEIGHT = 0.3f

        /** 饱和指数下限（判据③）。 */
        const val SAT_MIN = 0f

        /** 饱和指数上限（判据③）。 */
        const val SAT_MAX = 1f

        /** 渗化闸门：媒染剂比严格小于 0.1 才计入（判据④）。 */
        const val BLED_GATE = 0.1f
    }

    /** 当前洋红墨快照（不可变，外部只读）。 */
    var state: CarmineState = CarmineState(
        spec = CarmineSpec(acidRatio = ACID_MIN, mordantRatio = MORDANT_MIN),
        saturation = 0f,
        bled = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkcarmineStage = InkcarmineStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkcarmineMark = InkcarmineMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkcarmineStats = InkcarmineStats.Empty
        private set

    /** 当前酸浓度（已钳制）。 */
    private var acid: Float = ACID_MIN

    /** 当前媒染剂比例（已钳制）。 */
    private var mordant: Float = MORDANT_MIN

    /** 是否已设胭脂酸（判据⑥ Empty 口径）。 */
    private var acidKnown: Boolean = false

    /** 是否已设媒染剂；未显式设过前不按默认值判渗化，避免占位值误触坏标记。 */
    private var mordantKnown: Boolean = false

    /** 当前渗化标记（快照回读）。 */
    private var bled: Boolean = false

    /** 当前饱和指数（快照回读）。 */
    private var saturation: Float = 0f

    /** 上一条原始酸浓度；用于判据⑤幂等比对。 */
    private var rawAcid: Float? = null

    /** 上一条原始媒染剂比例；用于判据⑤幂等比对。 */
    private var rawMordant: Float? = null

    /** 降级置位：发生过 clamped / bled 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkcarmineEvent): CarmineState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkcarmineEvent.SetAcid -> onSetAcid(event.v)
            is InkcarmineEvent.SetMordant -> onSetMordant(event.v)
            InkcarmineEvent.Reset -> onReset()
        }
    }

    private fun onSetAcid(v: Float): CarmineState {
        if (stage == InkcarmineStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("胭脂酸浓度非有限值：$v")
            return state
        }
        acidKnown = true

        // 判据⑤：连续同酸同媒染剂幂等，早退不改状态，避免重复累加渗化 / 钳制计数。
        val idempotent = rawAcid != null && rawAcid == v && rawMordant != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkcarmineMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < ACID_MIN || v > ACID_MAX
        acid = v.coerceIn(ACID_MIN, ACID_MAX)
        rawAcid = v

        recomputeSaturation()
        bled = mordantKnown && mordant < BLED_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InkcarmineMark.CLAMPED
        } else {
            lastMark = InkcarmineMark.PLAIN
        }
        if (bled) {
            degraded = true
            stats = stats.copy(bledCount = stats.bledCount + 1)
            if (!clamped) {
                lastMark = InkcarmineMark.BLED
            }
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetMordant(v: Float): CarmineState {
        if (stage == InkcarmineStage.Failed) {
            return reject()
        }
        // 判据⑥：未设胭脂酸时媒染剂上报被拒，快照保持 Empty。
        if (!acidKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("媒染剂比例非有限值：$v")
            return state
        }

        // 判据⑤：连续同媒染剂同酸幂等，早退不改状态。
        val idempotent = rawAcid != null && rawMordant != null && rawMordant == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkcarmineMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < MORDANT_MIN || v > MORDANT_MAX
        mordant = v.coerceIn(MORDANT_MIN, MORDANT_MAX)
        rawMordant = v
        mordantKnown = true

        recomputeSaturation()
        bled = mordant < BLED_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkcarmineMark.CLAMPED
            }
            bled -> {
                degraded = true
                stats = stats.copy(bledCount = stats.bledCount + 1)
                lastMark = InkcarmineMark.BLED
            }
            else -> lastMark = InkcarmineMark.PLAIN
        }
        if (bled && clamped) {
            stats = stats.copy(bledCount = stats.bledCount + 1)
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：saturation = min(1, 酸×0.7 + 媒染剂/0.8×0.3)，再钳到 [0, 1]。 */
    private fun recomputeSaturation() {
        val acidPart = acid * ACID_WEIGHT
        val mordantPart = mordant / MORDANT_BASE * MORDANT_WEIGHT
        val rawSaturation = acidPart + mordantPart
        saturation = min(SAT_MAX, rawSaturation.coerceIn(SAT_MIN, SAT_MAX))
    }

    private fun onReset(): CarmineState {
        acid = ACID_MIN
        mordant = MORDANT_MIN
        acidKnown = false
        mordantKnown = false
        bled = false
        saturation = 0f
        rawAcid = null
        rawMordant = null
        degraded = false
        stage = InkcarmineStage.Empty
        reason = null
        lastMark = InkcarmineMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkcarmineStage.Failed) {
            return
        }
        stage = when {
            !acidKnown -> InkcarmineStage.Empty
            degraded -> InkcarmineStage.Degraded
            else -> InkcarmineStage.Ready
        }
    }

    private fun reject(): CarmineState {
        lastMark = InkcarmineMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkcarmineStage.Failed
        lastMark = InkcarmineMark.INVALID
    }

    private fun publish(): CarmineState {
        state = CarmineState(
            spec = CarmineSpec(acidRatio = acid, mordantRatio = mordant),
            saturation = saturation,
            bled = bled,
        )
        return state
    }
}
