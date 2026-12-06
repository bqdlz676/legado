package io.legado.app.core.host.shelfalure

import io.legado.app.core.host.shelfalure.AlureMark
import io.legado.app.core.host.shelfalure.AlureSpec
import io.legado.app.core.host.shelfalure.AlureStage
import io.legado.app.core.host.shelfalure.AlureState
import io.legado.app.core.host.shelfalure.ShelfalureEvent
import io.legado.app.core.host.shelfalure.ShelfalureStats
import kotlin.math.min

/**
 * 书架廊道状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，廊宽 / 人流密度钳制、
 * 顺畅度折算与壅塞判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① aileWidthCm 钳到 [60, 200]，越界计 clamped。
 * - ② trafficDensity 钳到 [0, 1]，越界计 clamped。
 * - ③ flow = min(1, 廊宽/200×0.6 + (1 − 密度)×0.4)，钳到 [0, 1]。
 * - ④ flow < 0.3 时 congested=true，计 congested。
 * - ⑤ 同 width+density 重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / congested）/ Empty（未设廊宽）/ Failed。
 */
class ShelfalureHost {

    private companion object {
        /** 廊宽下限（判据①）。 */
        const val WIDTH_MIN = 60f

        /** 廊宽上限（判据①）。 */
        const val WIDTH_MAX = 200f

        /** 人流密度下限（判据②）。 */
        const val DENSITY_MIN = 0f

        /** 人流密度上限（判据②）。 */
        const val DENSITY_MAX = 1f

        /** 顺畅度下限（判据③）。 */
        const val FLOW_MIN = 0f

        /** 顺畅度上限（判据③）。 */
        const val FLOW_MAX = 1f

        /** 壅塞闸门：顺畅度严格小于 0.3 才判壅塞（判据④）。 */
        const val CONGEST_GATE = 0.3f
    }

    /** 当前廊道快照（不可变，外部只读）。 */
    var state: AlureState = AlureState(
        spec = AlureSpec(aileWidthCm = WIDTH_MIN, trafficDensity = DENSITY_MIN),
        flow = 0f,
        congested = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: AlureStage = AlureStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: AlureMark = AlureMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfalureStats = ShelfalureStats.Empty
        private set

    /** 当前廊宽（已钳制）。 */
    private var width: Float = WIDTH_MIN

    /** 当前人流密度（已钳制）。 */
    private var density: Float = DENSITY_MIN

    /** 是否已设廊宽（判据⑥ Empty 口径）。 */
    private var widthKnown: Boolean = false

    /** 是否已设人流密度；未设前不触发壅塞标记，避免空数据误报。 */
    private var densityKnown: Boolean = false

    /** 当前壅塞标记（快照回读）。 */
    private var congested: Boolean = false

    /** 当前顺畅度（快照回读）。 */
    private var flow: Float = 0f

    /** 上一条原始廊宽；用于判据⑤幂等比对。 */
    private var rawWidth: Float? = null

    /** 上一条原始人流密度；用于判据⑤幂等比对。 */
    private var rawDensity: Float? = null

    /** 降级置位：发生过 clamped / congested 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfalureEvent): AlureState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfalureEvent.SetWidth -> onSetWidth(event.w)
            is ShelfalureEvent.SetDensity -> onSetDensity(event.d)
            ShelfalureEvent.Reset -> onReset()
        }
    }

    private fun onSetWidth(w: Float): AlureState {
        if (stage == AlureStage.Failed) {
            return reject()
        }
        if (w.isNaN() || w.isInfinite()) {
            fail("廊宽非有限值：$w")
            return state
        }
        widthKnown = true

        // 判据⑤：连续同宽同密度幂等，早退不改状态，避免重复累加壅塞 / 钳制计数。
        val idempotent = rawWidth != null && rawWidth == w && rawDensity != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = AlureMark.IDEMPOTENT
            return publish()
        }

        val clamped = w < WIDTH_MIN || w > WIDTH_MAX
        width = w.coerceIn(WIDTH_MIN, WIDTH_MAX)
        rawWidth = w

        recomputeFlow()
        // 壅塞由密度共同判定：廊宽事件只回读快照标记，不重复累计壅塞计数，避免同态双计。
        congested = densityKnown && flow < CONGEST_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = AlureMark.CLAMPED
        } else {
            lastMark = AlureMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetDensity(d: Float): AlureState {
        if (stage == AlureStage.Failed) {
            return reject()
        }
        // 判据⑥：未设廊宽时密度上报被拒，快照保持 Empty。
        if (!widthKnown) {
            return reject()
        }
        if (d.isNaN() || d.isInfinite()) {
            fail("人流密度非有限值：$d")
            return state
        }
        densityKnown = true

        // 判据⑤：连续同宽同密度幂等，早退不改状态。
        val idempotent = rawWidth != null && rawDensity != null && rawDensity == d
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = AlureMark.IDEMPOTENT
            return publish()
        }

        val clamped = d < DENSITY_MIN || d > DENSITY_MAX
        density = d.coerceIn(DENSITY_MIN, DENSITY_MAX)
        rawDensity = d

        recomputeFlow()
        congested = flow < CONGEST_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = AlureMark.CLAMPED
            }
            congested -> {
                degraded = true
                stats = stats.copy(congestedCount = stats.congestedCount + 1)
                lastMark = AlureMark.CONGESTED
            }
            else -> lastMark = AlureMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：顺畅度 = min(1, 廊宽/200×0.6 + (1 − 密度)×0.4)，再钳到 [0, 1]。 */
    private fun recomputeFlow() {
        val widthPart = width / WIDTH_MAX * 0.6f
        val densityPart = (1f - density) * 0.4f
        val rawFlow = widthPart + densityPart
        flow = min(FLOW_MAX, rawFlow.coerceIn(FLOW_MIN, FLOW_MAX))
    }

    private fun onReset(): AlureState {
        width = WIDTH_MIN
        density = DENSITY_MIN
        widthKnown = false
        densityKnown = false
        congested = false
        flow = 0f
        rawWidth = null
        rawDensity = null
        degraded = false
        stage = AlureStage.Empty
        reason = null
        lastMark = AlureMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == AlureStage.Failed) {
            return
        }
        stage = when {
            !widthKnown -> AlureStage.Empty
            degraded -> AlureStage.Degraded
            else -> AlureStage.Ready
        }
    }

    private fun reject(): AlureState {
        lastMark = AlureMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = AlureStage.Failed
        lastMark = AlureMark.INVALID
    }

    private fun publish(): AlureState {
        state = AlureState(
            spec = AlureSpec(aileWidthCm = width, trafficDensity = density),
            flow = flow,
            congested = congested,
        )
        return state
    }
}
