package io.legado.app.core.host.inkblot

import io.legado.app.core.host.inkblot.BlotSpec
import io.legado.app.core.host.inkblot.BlotState
import io.legado.app.core.host.inkblot.InkblotEvent
import io.legado.app.core.host.inkblot.InkblotMark
import io.legado.app.core.host.inkblot.InkblotStage
import io.legado.app.core.host.inkblot.InkblotStats
import kotlin.math.abs
import kotlin.math.min

/**
 * 墨点状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，点径 / 墨浓钳制、
 * 点睛度折算与脏点判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① dotRadiusMm 钳到 [0.2, 8]，越界计 clamped。
 * - ② inkConcentration 钳到 [0, 1]，越界计 clamped。
 * - ③ accent = min(1, (1 − abs(dotRadiusMm − 2)/8) × 0.5 + inkConcentration × 0.5)，钳到 [0, 1]。
 * - ④ dotRadiusMm > 5 且 inkConcentration > 0.8 时 dirty=true，计 dirty。
 * - ⑤ 同径同浓幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / dirty）/ Empty（未设点径）/ Failed。
 */
class InkblotHost {

    private companion object {
        /** 点径下限（毫米，判据①）。 */
        const val RADIUS_MIN = 0.2f

        /** 点径上限（毫米，判据①）。 */
        const val RADIUS_MAX = 8f

        /** 墨浓下限（判据②）。 */
        const val CONC_MIN = 0f

        /** 墨浓上限（判据②）。 */
        const val CONC_MAX = 1f

        /** 点径点睛基准径：2mm 时居中项为 1（判据③）。 */
        const val RADIUS_CENTER = 2f

        /** 点径跨度基准：与居中径之差按 8mm 归一（判据③）。 */
        const val RADIUS_SPAN = 8f

        /** 点径项权重（判据③）。 */
        const val RADIUS_WEIGHT = 0.5f

        /** 墨浓项权重（判据③）。 */
        const val CONC_WEIGHT = 0.5f

        /** 点睛度下限（判据③）。 */
        const val ACCENT_MIN = 0f

        /** 点睛度上限（判据③）。 */
        const val ACCENT_MAX = 1f

        /** 脏点点径闸门：点径严格大于 5mm 才参与脏点（判据④）。 */
        const val DIRTY_RADIUS_GATE = 5f

        /** 脏点墨浓闸门：墨浓严格大于 0.8 才参与脏点（判据④）。 */
        const val DIRTY_CONC_GATE = 0.8f
    }

    /** 当前墨点快照（不可变，外部只读）。 */
    var state: BlotState = BlotState(
        spec = BlotSpec(dotRadiusMm = RADIUS_MIN, inkConcentration = CONC_MIN),
        accent = 0f,
        dirty = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkblotStage = InkblotStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkblotMark = InkblotMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkblotStats = InkblotStats.Empty
        private set

    /** 当前点径（已钳制）。 */
    private var radiusMm: Float = RADIUS_MIN

    /** 当前墨浓（已钳制）。 */
    private var concentration: Float = CONC_MIN

    /** 是否已设点径（判据⑥ Empty 口径）。 */
    private var radiusKnown: Boolean = false

    /** 是否已设墨浓；未设前不触发脏点标记，避免空数据误报。 */
    private var concKnown: Boolean = false

    /** 当前脏点标记（快照回读）。 */
    private var dirty: Boolean = false

    /** 当前点睛度（快照回读）。 */
    private var accent: Float = 0f

    /** 上一条原始点径；用于判据⑤幂等比对。 */
    private var rawRadius: Float? = null

    /** 上一条原始墨浓；用于判据⑤幂等比对。 */
    private var rawConcentration: Float? = null

    /** 降级置位：发生过 clamped / dirty 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkblotEvent): BlotState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkblotEvent.SetRadius -> onSetRadius(event.r)
            is InkblotEvent.SetConcentration -> onSetConcentration(event.c)
            InkblotEvent.Reset -> onReset()
        }
    }

    private fun onSetRadius(r: Float): BlotState {
        if (stage == InkblotStage.Failed) {
            return reject()
        }
        if (r.isNaN() || r.isInfinite()) {
            fail("点径非有限值：$r")
            return state
        }
        radiusKnown = true

        // 判据⑤：连续同径同浓幂等，早退不改状态，避免重复累加脏点 / 钳制计数。
        val idempotent = rawRadius != null && rawRadius == r && rawConcentration != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkblotMark.IDEMPOTENT
            return publish()
        }

        val clamped = r < RADIUS_MIN || r > RADIUS_MAX
        radiusMm = r.coerceIn(RADIUS_MIN, RADIUS_MAX)
        rawRadius = r

        recomputeAccent()
        // 脏点由墨浓闸门共同判定：点径事件只回读快照标记，不重复累计脏点计数，避免同态双计。
        dirty = concKnown && radiusMm > DIRTY_RADIUS_GATE && concentration > DIRTY_CONC_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InkblotMark.CLAMPED
        } else {
            lastMark = InkblotMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetConcentration(c: Float): BlotState {
        if (stage == InkblotStage.Failed) {
            return reject()
        }
        if (c.isNaN() || c.isInfinite()) {
            fail("墨浓非有限值：$c")
            return state
        }
        // 判据⑥：未设点径时墨浓上报被拒，快照保持 Empty。
        if (!radiusKnown) {
            return reject()
        }
        concKnown = true

        // 判据⑤：连续同浓同径幂等，早退不改状态。
        val idempotent = rawRadius != null && rawConcentration != null && rawConcentration == c
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkblotMark.IDEMPOTENT
            return publish()
        }

        val clamped = c < CONC_MIN || c > CONC_MAX
        concentration = c.coerceIn(CONC_MIN, CONC_MAX)
        rawConcentration = c

        recomputeAccent()
        dirty = radiusMm > DIRTY_RADIUS_GATE && concentration > DIRTY_CONC_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkblotMark.CLAMPED
            }
            dirty -> {
                degraded = true
                stats = stats.copy(dirtyCount = stats.dirtyCount + 1)
                lastMark = InkblotMark.DIRTY
            }
            else -> lastMark = InkblotMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：点睛度 = min(1, (1 − |径−2|/8)×0.5 + 浓×0.5)，再钳到 [0, 1]。 */
    private fun recomputeAccent() {
        val radiusPart = (1f - abs(radiusMm - RADIUS_CENTER) / RADIUS_SPAN) * RADIUS_WEIGHT
        val concPart = concentration * CONC_WEIGHT
        val rawAccent = radiusPart + concPart
        accent = min(ACCENT_MAX, rawAccent.coerceIn(ACCENT_MIN, ACCENT_MAX))
    }

    private fun onReset(): BlotState {
        radiusMm = RADIUS_MIN
        concentration = CONC_MIN
        radiusKnown = false
        concKnown = false
        dirty = false
        accent = 0f
        rawRadius = null
        rawConcentration = null
        degraded = false
        stage = InkblotStage.Empty
        reason = null
        lastMark = InkblotMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InkblotStage.Failed) {
            return
        }
        stage = when {
            !radiusKnown -> InkblotStage.Empty
            degraded -> InkblotStage.Degraded
            else -> InkblotStage.Ready
        }
    }

    private fun reject(): BlotState {
        lastMark = InkblotMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InkblotStage.Failed
        lastMark = InkblotMark.INVALID
    }

    private fun publish(): BlotState {
        state = BlotState(
            spec = BlotSpec(dotRadiusMm = radiusMm, inkConcentration = concentration),
            accent = accent,
            dirty = dirty,
        )
        return state
    }
}
