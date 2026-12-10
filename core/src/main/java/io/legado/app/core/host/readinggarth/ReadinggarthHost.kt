package io.legado.app.core.host.readinggarth

import io.legado.app.core.host.readinggarth.GarthSpec
import io.legado.app.core.host.readinggarth.GarthState
import io.legado.app.core.host.readinggarth.ReadinggarthEvent
import io.legado.app.core.host.readinggarth.ReadinggarthMark
import io.legado.app.core.host.readinggarth.ReadinggarthStage
import io.legado.app.core.host.readinggarth.ReadinggarthStats

/**
 * 阅读庭院状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，围合比 / 盖度钳制、
 * 围静度折算与暴露判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① enclosureRatio 钳到 [0, 1]，越界计 clamped。
 * - ② canopyCover 钳到 [0, 1]，越界计 clamped。
 * - ③ calm = min(1, enclosureRatio × 0.6 + canopyCover × 0.4)，钳到 [0, 1]。
 * - ④ calm < 0.3 时 exposed=true，计 exposed。
 * - ⑤ 同 enclosure+canopy 幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / exposed）/ Empty（未设围合比）/ Failed。
 */
class ReadinggarthHost {

    private companion object {
        /** 围合比下限（判据①）。 */
        const val RATIO_MIN = 0f

        /** 围合比上限（判据①）。 */
        const val RATIO_MAX = 1f

        /** 盖度下限（判据②）。 */
        const val CANOPY_MIN = 0f

        /** 盖度上限（判据②）。 */
        const val CANOPY_MAX = 1f

        /** 围合比折算权重（判据③）。 */
        const val RATIO_WEIGHT = 0.6f

        /** 盖度折算权重（判据③）。 */
        const val CANOPY_WEIGHT = 0.4f

        /** 围静度下限（判据③）。 */
        const val CALM_MIN = 0f

        /** 围静度上限（判据③）。 */
        const val CALM_MAX = 1f

        /** 暴露阈值：围静度严格小于该值判暴露（判据④）。 */
        const val EXPOSED_THRESHOLD = 0.3f
    }

    /** 当前庭院快照（不可变，外部只读）。 */
    var state: GarthState = GarthState(
        spec = GarthSpec(enclosureRatio = 0f, canopyCover = 0f),
        calm = 0f,
        exposed = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadinggarthStage = ReadinggarthStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadinggarthMark = ReadinggarthMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadinggarthStats = ReadinggarthStats.Empty
        private set

    /** 当前围合比（已钳制）。 */
    private var enclosureRatio: Float = 0f

    /** 当前树荫盖度（已钳制）。 */
    private var canopyCover: Float = 0f

    /** 是否已设围合比（判据⑥ Empty 口径）。 */
    private var enclosureKnown: Boolean = false

    /** 是否已设盖度；未设前不触发暴露标记，避免空数据误报。 */
    private var canopyKnown: Boolean = false

    /** 当前暴露标记（快照回读）。 */
    private var exposed: Boolean = false

    /** 当前围静度（快照回读）。 */
    private var calm: Float = 0f

    /** 上一条原始围合比；用于判据⑤幂等比对。 */
    private var rawEnclosure: Float? = null

    /** 上一条原始盖度；用于判据⑤幂等比对。 */
    private var rawCanopy: Float? = null

    /** 降级置位：发生过 clamped / exposed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadinggarthEvent): GarthState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadinggarthEvent.SetEnclosure -> onSetEnclosure(event.e)
            is ReadinggarthEvent.SetCanopy -> onSetCanopy(event.c)
            ReadinggarthEvent.Reset -> onReset()
        }
    }

    private fun onSetEnclosure(e: Float): GarthState {
        if (stage == ReadinggarthStage.Failed) {
            return reject()
        }
        if (e.isNaN() || e.isInfinite()) {
            fail("围合比非有限值：$e")
            return state
        }
        enclosureKnown = true

        // 判据⑤：连续同围合幂等，早退不改状态，避免重复累加暴露 / 钳制计数。
        val idempotent = rawEnclosure != null && rawEnclosure == e
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadinggarthMark.IDEMPOTENT
            return publish()
        }

        val clamped = e < RATIO_MIN || e > RATIO_MAX
        enclosureRatio = e.coerceIn(RATIO_MIN, RATIO_MAX)
        rawEnclosure = e
        // 次维（盖度）首次投递前不得用默认零值播种其原始入参，避免首条盖度被误判同参重复（R02）。

        recomputeCalm()
        // 暴露归属盖度维度：围合事件只回读快照标记，不重复累计暴露计数，避免同态双计。
        exposed = canopyKnown && calm < EXPOSED_THRESHOLD
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadinggarthMark.CLAMPED
        } else {
            lastMark = ReadinggarthMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetCanopy(c: Float): GarthState {
        if (stage == ReadinggarthStage.Failed) {
            return reject()
        }
        // 判据⑥：未设围合比时盖度上报被拒，快照保持 Empty。
        if (!enclosureKnown) {
            return reject()
        }
        if (c.isNaN() || c.isInfinite()) {
            fail("盖度非有限值：$c")
            return state
        }

        // 判据⑤：连续同盖度幂等，早退不改状态；首条盖度投递（盖度尚未设）不得判重复（R02）。
        val idempotent = canopyKnown && rawCanopy != null && rawCanopy == c
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadinggarthMark.IDEMPOTENT
            return publish()
        }

        val clamped = c < CANOPY_MIN || c > CANOPY_MAX
        canopyCover = c.coerceIn(CANOPY_MIN, CANOPY_MAX)
        canopyKnown = true
        rawCanopy = c
        rawEnclosure = enclosureRatio

        recomputeCalm()
        exposed = calm < EXPOSED_THRESHOLD
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadinggarthMark.CLAMPED
            }
            exposed -> {
                degraded = true
                stats = stats.copy(exposedCount = stats.exposedCount + 1)
                lastMark = ReadinggarthMark.EXPOSED
            }
            else -> lastMark = ReadinggarthMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): GarthState {
        enclosureRatio = 0f
        canopyCover = 0f
        enclosureKnown = false
        canopyKnown = false
        exposed = false
        calm = 0f
        rawEnclosure = null
        rawCanopy = null
        degraded = false
        stage = ReadinggarthStage.Empty
        reason = null
        lastMark = ReadinggarthMark.PLAIN
        return publish()
    }

    /** 判据③：围静度 = min(1, 围合比×0.6 + 盖度×0.4)，再钳到 [0, 1]。 */
    private fun recomputeCalm() {
        val ratioPart = enclosureRatio * RATIO_WEIGHT
        val canopyPart = canopyCover * CANOPY_WEIGHT
        val rawValue = ratioPart + canopyPart
        calm = rawValue.coerceIn(CALM_MIN, CALM_MAX)
    }

    private fun refreshStage() {
        if (stage == ReadinggarthStage.Failed) {
            return
        }
        stage = when {
            !enclosureKnown -> ReadinggarthStage.Empty
            degraded -> ReadinggarthStage.Degraded
            else -> ReadinggarthStage.Ready
        }
    }

    private fun reject(): GarthState {
        lastMark = ReadinggarthMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadinggarthStage.Failed
        lastMark = ReadinggarthMark.INVALID
    }

    private fun publish(): GarthState {
        state = GarthState(
            spec = GarthSpec(enclosureRatio = enclosureRatio, canopyCover = canopyCover),
            calm = calm,
            exposed = exposed,
        )
        return state
    }
}
