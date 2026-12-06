package io.legado.app.core.host.shelfjamb

import io.legado.app.core.host.shelfjamb.JambSpec
import io.legado.app.core.host.shelfjamb.JambState
import io.legado.app.core.host.shelfjamb.ShelfjambEvent
import io.legado.app.core.host.shelfjamb.ShelfjambMark
import io.legado.app.core.host.shelfjamb.ShelfjambStage
import io.legado.app.core.host.shelfjamb.ShelfjambStats
import kotlin.math.min

/**
 * 书架侧柱状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，柱宽 / 嵌入深钳制、
 * 冗余度折算与偏薄判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① jambWidthMm 钳到 [40, 160]，越界计 clamped。
 * - ② embedDepthMm 钳到 [20, 120]，越界计 clamped。
 * - ③ redundancy = min(1, 柱宽/160 × 0.5 + 嵌入深/120 × 0.5)，钳到 [0, 1]。
 * - ④ jambWidthMm < 60 时 brittle=true，计 brittle。
 * - ⑤ 同宽同深幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / brittle）/ Empty（未设柱宽）/ Failed。
 */
class ShelfjambHost {

    private companion object {
        /** 柱宽下限（mm，判据①）。 */
        const val WIDTH_MIN = 40f

        /** 柱宽上限（mm，判据①）。 */
        const val WIDTH_MAX = 160f

        /** 嵌入深下限（mm，判据②）。 */
        const val DEPTH_MIN = 20f

        /** 嵌入深上限（mm，判据②）。 */
        const val DEPTH_MAX = 120f

        /** 柱宽满档除数（判据③）。 */
        const val WIDTH_DIV = 160f

        /** 嵌入深满档除数（判据③）。 */
        const val DEPTH_DIV = 120f

        /** 柱宽项权重（判据③）。 */
        const val WIDTH_WEIGHT = 0.5f

        /** 嵌入深项权重（判据③）。 */
        const val DEPTH_WEIGHT = 0.5f

        /** 冗余度下限（判据③）。 */
        const val REDUNDANCY_MIN = 0f

        /** 冗余度上限（判据③）。 */
        const val REDUNDANCY_MAX = 1f

        /** 偏薄闸门：柱宽严格小于 60mm 才判偏薄（判据④）。 */
        const val BRITTLE_GATE = 60f
    }

    /** 当前侧柱快照（不可变，外部只读）。 */
    var state: JambState = JambState(
        spec = JambSpec(jambWidthMm = 0f, embedDepthMm = 0f),
        redundancy = 0f,
        brittle = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfjambStage = ShelfjambStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfjambMark = ShelfjambMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfjambStats = ShelfjambStats.Empty
        private set

    /** 当前柱宽（已钳制）。 */
    private var width: Float = 0f

    /** 当前嵌入深（已钳制）。 */
    private var depth: Float = 0f

    /** 是否已设柱宽（判据⑥ Empty 口径）。 */
    private var widthKnown: Boolean = false

    /** 当前偏薄标记（快照回读）。 */
    private var brittle: Boolean = false

    /** 当前冗余度（快照回读）。 */
    private var redundancy: Float = 0f

    /** 上一条原始柱宽；用于判据⑤幂等比对。 */
    private var rawWidth: Float? = null

    /** 上一条原始嵌入深；用于判据⑤幂等比对。 */
    private var rawDepth: Float? = null

    /** 降级置位：发生过 clamped / brittle 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfjambEvent): JambState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfjambEvent.SetWidth -> onSetWidth(event.w)
            is ShelfjambEvent.SetDepth -> onSetDepth(event.d)
            ShelfjambEvent.Reset -> onReset()
        }
    }

    private fun onSetWidth(w: Float): JambState {
        if (stage == ShelfjambStage.Failed) {
            return reject()
        }
        if (w.isNaN() || w.isInfinite()) {
            fail("柱宽非有限值：$w")
            return state
        }
        widthKnown = true

        // 判据⑤：连续同宽同深幂等，早退不改状态，避免重复累加偏薄 / 钳制计数。
        val idempotent = rawWidth != null && rawWidth == w && rawDepth != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfjambMark.IDEMPOTENT
            return publish()
        }

        val clamped = w < WIDTH_MIN || w > WIDTH_MAX
        width = w.coerceIn(WIDTH_MIN, WIDTH_MAX)
        rawWidth = w

        recomputeRedundancy()
        // 偏薄由柱宽闸门判定：嵌入深事件只回读快照标记，不重复累计偏薄计数，避免同态双计。
        brittle = width < BRITTLE_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfjambMark.CLAMPED
            }
            brittle -> {
                degraded = true
                stats = stats.copy(brittleCount = stats.brittleCount + 1)
                lastMark = ShelfjambMark.BRITTLE
            }
            else -> lastMark = ShelfjambMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetDepth(d: Float): JambState {
        if (stage == ShelfjambStage.Failed) {
            return reject()
        }
        // 判据⑥：未设柱宽时嵌入深上报被拒，快照保持 Empty。
        if (!widthKnown) {
            return reject()
        }
        if (d.isNaN() || d.isInfinite()) {
            fail("嵌入深非有限值：$d")
            return state
        }

        // 判据⑤：连续同深同宽幂等，早退不改状态。
        val idempotent = rawWidth != null && rawDepth != null && rawDepth == d
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfjambMark.IDEMPOTENT
            return publish()
        }

        val clamped = d < DEPTH_MIN || d > DEPTH_MAX
        depth = d.coerceIn(DEPTH_MIN, DEPTH_MAX)
        rawDepth = d

        recomputeRedundancy()
        brittle = width < BRITTLE_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ShelfjambMark.CLAMPED
        } else {
            lastMark = ShelfjambMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：柱宽项 ×0.5 + 嵌入深项 ×0.5，再 min(1, …) 并钳到 [0, 1]。 */
    private fun recomputeRedundancy() {
        val widthPart = width / WIDTH_DIV * WIDTH_WEIGHT
        val depthPart = depth / DEPTH_DIV * DEPTH_WEIGHT
        val rawRedundancy = widthPart + depthPart
        redundancy = min(REDUNDANCY_MAX, rawRedundancy.coerceIn(REDUNDANCY_MIN, REDUNDANCY_MAX))
    }

    private fun onReset(): JambState {
        width = 0f
        depth = 0f
        widthKnown = false
        brittle = false
        redundancy = 0f
        rawWidth = null
        rawDepth = null
        degraded = false
        stage = ShelfjambStage.Empty
        reason = null
        lastMark = ShelfjambMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfjambStage.Failed) {
            return
        }
        stage = when {
            !widthKnown -> ShelfjambStage.Empty
            degraded -> ShelfjambStage.Degraded
            else -> ShelfjambStage.Ready
        }
    }

    private fun reject(): JambState {
        lastMark = ShelfjambMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfjambStage.Failed
        lastMark = ShelfjambMark.INVALID
    }

    private fun publish(): JambState {
        state = JambState(
            spec = JambSpec(jambWidthMm = width, embedDepthMm = depth),
            redundancy = redundancy,
            brittle = brittle,
        )
        return state
    }
}
