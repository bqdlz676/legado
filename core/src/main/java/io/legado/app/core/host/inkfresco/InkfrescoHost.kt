package io.legado.app.core.host.inkfresco

import io.legado.app.core.host.inkfresco.FrescoMark
import io.legado.app.core.host.inkfresco.FrescoSpec
import io.legado.app.core.host.inkfresco.FrescoStage
import io.legado.app.core.host.inkfresco.FrescoState
import io.legado.app.core.host.inkfresco.InkfrescoEvent
import io.legado.app.core.host.inkfresco.InkfrescoStats
import kotlin.math.min

/**
 * 墨壁画状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，画面数 / 颜料厚度钳制、
 * 层次感折算与剥落判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① panelCount 钳到 [1, 12]，越界计 clamped。
 * - ② pigmentDepthMm 钳到 [0.1, 3.0]，越界计 clamped。
 * - ③ layering = min(1, 画面数/12×0.5 + 厚度/3.0×0.5)，钳到 [0, 1]。
 * - ④ pigmentDepthMm < 0.5 时 peeling=true，计 peeling。
 * - ⑤ 同 panels+pigment 重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / peeling）/ Empty（未设画面数）/ Failed。
 */
class InkfrescoHost {

    private companion object {
        /** 画面数下限（判据①）。 */
        const val PANEL_MIN = 1

        /** 画面数上限（判据①）。 */
        const val PANEL_MAX = 12

        /** 颜料厚度下限（判据②）。 */
        const val DEPTH_MIN = 0.1f

        /** 颜料厚度上限（判据②）。 */
        const val DEPTH_MAX = 3.0f

        /** 层次感下限（判据③）。 */
        const val LAYER_MIN = 0f

        /** 层次感上限（判据③）。 */
        const val LAYER_MAX = 1f

        /** 剥落闸门：颜料厚度严格小于 0.5 才判剥落（判据④）。 */
        const val PEEL_GATE = 0.5f
    }

    /** 当前壁画快照（不可变，外部只读）。 */
    var state: FrescoState = FrescoState(
        spec = FrescoSpec(panelCount = PANEL_MIN, pigmentDepthMm = DEPTH_MIN),
        layering = 0f,
        peeling = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: FrescoStage = FrescoStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: FrescoMark = FrescoMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkfrescoStats = InkfrescoStats.Empty
        private set

    /** 当前画面数（已钳制）。 */
    private var panels: Int = PANEL_MIN

    /** 当前颜料厚度（已钳制）。 */
    private var depth: Float = DEPTH_MIN

    /** 是否已设画面数（判据⑥ Empty 口径）。 */
    private var panelsKnown: Boolean = false

    /** 是否已设颜料厚度；未设前不触发剥落标记，避免空数据误报。 */
    private var depthKnown: Boolean = false

    /** 当前剥落标记（快照回读）。 */
    private var peeling: Boolean = false

    /** 当前层次感（快照回读）。 */
    private var layering: Float = 0f

    /** 上一条原始画面数；用于判据⑤幂等比对。 */
    private var rawPanels: Int? = null

    /** 上一条原始颜料厚度；用于判据⑤幂等比对。 */
    private var rawDepth: Float? = null

    /** 降级置位：发生过 clamped / peeling 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkfrescoEvent): FrescoState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkfrescoEvent.SetPanels -> onSetPanels(event.n)
            is InkfrescoEvent.SetPigment -> onSetPigment(event.d)
            InkfrescoEvent.Reset -> onReset()
        }
    }

    private fun onSetPanels(n: Int): FrescoState {
        if (stage == FrescoStage.Failed) {
            return reject()
        }
        panelsKnown = true

        // 判据⑤：连续同块同厚幂等，早退不改状态，避免重复累加剥落 / 钳制计数。
        val idempotent = rawPanels != null && rawPanels == n && rawDepth != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = FrescoMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < PANEL_MIN || n > PANEL_MAX
        panels = n.coerceIn(PANEL_MIN, PANEL_MAX)
        rawPanels = n

        recomputeLayering()
        // 剥落由厚度闸门共同判定：画面数事件只回读快照标记，不重复累计剥落计数，避免同态双计。
        peeling = depthKnown && depth < PEEL_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = FrescoMark.CLAMPED
        } else {
            lastMark = FrescoMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetPigment(d: Float): FrescoState {
        if (stage == FrescoStage.Failed) {
            return reject()
        }
        // 判据⑥：未设画面数时厚度上报被拒，快照保持 Empty。
        if (!panelsKnown) {
            return reject()
        }
        if (d.isNaN() || d.isInfinite()) {
            fail("颜料厚度非有限值：$d")
            return state
        }
        depthKnown = true

        // 判据⑤：连续同厚同块幂等，早退不改状态。
        val idempotent = rawPanels != null && rawDepth != null && rawDepth == d
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = FrescoMark.IDEMPOTENT
            return publish()
        }

        val clamped = d < DEPTH_MIN || d > DEPTH_MAX
        depth = d.coerceIn(DEPTH_MIN, DEPTH_MAX)
        rawDepth = d

        recomputeLayering()
        peeling = depth < PEEL_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = FrescoMark.CLAMPED
            }
            peeling -> {
                degraded = true
                stats = stats.copy(peelingCount = stats.peelingCount + 1)
                lastMark = FrescoMark.PEELING
            }
            else -> lastMark = FrescoMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：层次感 = min(1, 画面数/12×0.5 + 厚度/3.0×0.5)，再钳到 [0, 1]。 */
    private fun recomputeLayering() {
        val panelPart = panels.toFloat() / PANEL_MAX * 0.5f
        val depthPart = depth / DEPTH_MAX * 0.5f
        val rawLayering = panelPart + depthPart
        layering = min(LAYER_MAX, rawLayering.coerceIn(LAYER_MIN, LAYER_MAX))
    }

    private fun onReset(): FrescoState {
        panels = PANEL_MIN
        depth = DEPTH_MIN
        panelsKnown = false
        depthKnown = false
        peeling = false
        layering = 0f
        rawPanels = null
        rawDepth = null
        degraded = false
        stage = FrescoStage.Empty
        reason = null
        lastMark = FrescoMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == FrescoStage.Failed) {
            return
        }
        stage = when {
            !panelsKnown -> FrescoStage.Empty
            degraded -> FrescoStage.Degraded
            else -> FrescoStage.Ready
        }
    }

    private fun reject(): FrescoState {
        lastMark = FrescoMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = FrescoStage.Failed
        lastMark = FrescoMark.INVALID
    }

    private fun publish(): FrescoState {
        state = FrescoState(
            spec = FrescoSpec(panelCount = panels, pigmentDepthMm = depth),
            layering = layering,
            peeling = peeling,
        )
        return state
    }
}
