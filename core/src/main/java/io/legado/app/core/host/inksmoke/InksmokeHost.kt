package io.legado.app.core.host.inksmoke

import io.legado.app.core.host.inksmoke.InksmokeEvent
import io.legado.app.core.host.inksmoke.InksmokeMark
import io.legado.app.core.host.inksmoke.InksmokeStage
import io.legado.app.core.host.inksmoke.InksmokeStats
import io.legado.app.core.host.inksmoke.SmokeSpec
import io.legado.app.core.host.inksmoke.SmokeState
import kotlin.math.min

/**
 * 墨烟状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，缕数 / 散度钳制、
 * 袅绕折算与浊塞判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① wispCount 钳到 [1, 12]，越界计 clamped。
 * - ② inkDispersion 钳到 [0, 1]，越界计 clamped。
 * - ③ curling = min(1, wispCount/12 × 0.5 + inkDispersion × 0.5)，钳到 [0, 1]。
 * - ④ inkDispersion > 0.9 时 turbid=true，计 turbid。
 * - ⑤ 同缕同散幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / turbid）/ Empty（未设烟缕）/ Failed。
 */
class InksmokeHost {

    private companion object {
        /** 烟缕数下限（判据①）。 */
        const val WISP_MIN = 1

        /** 烟缕数上限（判据①）。 */
        const val WISP_MAX = 12

        /** 散度下限（判据②）。 */
        const val DISP_MIN = 0f

        /** 散度上限（判据②）。 */
        const val DISP_MAX = 1f

        /** 烟缕满档除数（判据③）。 */
        const val WISP_DIV = 12f

        /** 烟缕项权重（判据③）。 */
        const val WISP_WEIGHT = 0.5f

        /** 散度项权重（判据③）。 */
        const val DISP_WEIGHT = 0.5f

        /** 袅绕度下限（判据③）。 */
        const val CURL_MIN = 0f

        /** 袅绕度上限（判据③）。 */
        const val CURL_MAX = 1f

        /** 浊塞闸门：严格大于才浊塞（判据④）。 */
        const val TURBID_GATE = 0.9f
    }

    /** 当前墨烟快照（不可变，外部只读）。 */
    var state: SmokeState = SmokeState(
        spec = SmokeSpec(wispCount = 0, inkDispersion = 0f),
        curling = 0f,
        turbid = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InksmokeStage = InksmokeStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InksmokeMark = InksmokeMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InksmokeStats = InksmokeStats.Empty
        private set

    /** 当前烟缕数（已钳制）。 */
    private var wisps: Int = 0

    /** 当前散度（已钳制）。 */
    private var dispersion: Float = 0f

    /** 是否已设烟缕（判据⑥ Empty 口径）。 */
    private var wispKnown: Boolean = false

    /** 当前浊塞标记（快照回读）。 */
    private var turbid: Boolean = false

    /** 当前袅绕度（快照回读）。 */
    private var curling: Float = 0f

    /** 上一条原始烟缕数；用于判据⑤幂等比对。 */
    private var rawWisps: Int? = null

    /** 上一条原始散度；用于判据⑤幂等比对。 */
    private var rawDisp: Float? = null

    /** 降级置位：发生过 clamped / turbid 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InksmokeEvent): SmokeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InksmokeEvent.SetWisps -> onSetWisps(event.n)
            is InksmokeEvent.SetDispersion -> onSetDispersion(event.d)
            InksmokeEvent.Reset -> onReset()
        }
    }

    private fun onSetWisps(n: Int): SmokeState {
        if (stage == InksmokeStage.Failed) {
            return reject()
        }
        wispKnown = true

        // 判据⑤：连续同缕同散幂等，早退不改状态，避免重复累加浊塞 / 钳制计数。
        val idempotent = rawWisps != null && rawWisps == n && rawDisp != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InksmokeMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < WISP_MIN || n > WISP_MAX
        wisps = n.coerceIn(WISP_MIN, WISP_MAX)
        rawWisps = n

        recomputeCurling()
        turbid = dispersion > TURBID_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InksmokeMark.CLAMPED
            }
            turbid -> {
                degraded = true
                stats = stats.copy(turbidCount = stats.turbidCount + 1)
                lastMark = InksmokeMark.TURBID
            }
            else -> lastMark = InksmokeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetDispersion(d: Float): SmokeState {
        if (stage == InksmokeStage.Failed) {
            return reject()
        }
        // 判据⑥：未设烟缕时散度上报被拒，快照保持 Empty。
        if (!wispKnown) {
            return reject()
        }
        if (d.isNaN() || d.isInfinite()) {
            fail("墨散度非有限值：$d")
            return state
        }

        // 判据⑤：连续同散同缕幂等，早退不改状态。
        val idempotent = rawWisps != null && rawDisp != null && rawDisp == d
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InksmokeMark.IDEMPOTENT
            return publish()
        }

        val clamped = d < DISP_MIN || d > DISP_MAX
        dispersion = d.coerceIn(DISP_MIN, DISP_MAX)
        rawDisp = d

        recomputeCurling()
        turbid = dispersion > TURBID_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InksmokeMark.CLAMPED
            }
            turbid -> {
                degraded = true
                stats = stats.copy(turbidCount = stats.turbidCount + 1)
                lastMark = InksmokeMark.TURBID
            }
            else -> lastMark = InksmokeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): SmokeState {
        wisps = 0
        dispersion = 0f
        wispKnown = false
        turbid = false
        curling = 0f
        rawWisps = null
        rawDisp = null
        degraded = false
        stage = InksmokeStage.Empty
        reason = null
        lastMark = InksmokeMark.PLAIN
        return publish()
    }

    /** 判据③：缕数项 ×0.5 + 散度项 ×0.5，再 min(1, …) 并钳到 [0, 1]。 */
    private fun recomputeCurling() {
        val wispPart = wisps.toFloat() / WISP_DIV * WISP_WEIGHT
        val dispPart = dispersion * DISP_WEIGHT
        val rawCurling = wispPart + dispPart
        curling = min(CURL_MAX, rawCurling.coerceIn(CURL_MIN, CURL_MAX))
    }

    private fun refreshStage() {
        if (stage == InksmokeStage.Failed) {
            return
        }
        stage = when {
            !wispKnown -> InksmokeStage.Empty
            degraded -> InksmokeStage.Degraded
            else -> InksmokeStage.Ready
        }
    }

    private fun reject(): SmokeState {
        lastMark = InksmokeMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InksmokeStage.Failed
        lastMark = InksmokeMark.INVALID
    }

    private fun publish(): SmokeState {
        state = SmokeState(
            spec = SmokeSpec(wispCount = wisps, inkDispersion = dispersion),
            curling = curling,
            turbid = turbid,
        )
        return state
    }
}
