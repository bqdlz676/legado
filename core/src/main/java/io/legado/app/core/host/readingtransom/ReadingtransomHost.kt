package io.legado.app.core.host.readingtransom

import io.legado.app.core.host.readingtransom.ReadingtransomEvent
import io.legado.app.core.host.readingtransom.ReadingtransomMark
import io.legado.app.core.host.readingtransom.ReadingtransomStage
import io.legado.app.core.host.readingtransom.ReadingtransomStats
import io.legado.app.core.host.readingtransom.TransomSpec
import io.legado.app.core.host.readingtransom.TransomState
import kotlin.math.min

/**
 * 阅读气窗状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，窗高 / 风力钳制、
 * 通风量折算与吹动判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① ventHeightDp 钳到 [80, 320]，计 clamped。
 * - ② windLevel 钳到 [0, 1]，计 clamped。
 * - ③ draft = min(1, ventHeightDp/320 × windLevel)，钳到 [0, 1]。
 * - ④ draft > 0.6 时 pageFlutter=true，计 pageFlutter。
 * - ⑤ 同窗高同风力幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / pageFlutter）/ Empty（未设窗高）/ Failed。
 */
class ReadingtransomHost {

    private companion object {
        /** 窗高下限 dp（判据①）。 */
        const val VENT_MIN = 80f

        /** 窗高上限 dp（判据①）。 */
        const val VENT_MAX = 320f

        /** 风力下限（判据②）。 */
        const val WIND_MIN = 0f

        /** 风力上限（判据②）。 */
        const val WIND_MAX = 1f

        /** 通风量上限（判据③）。 */
        const val DRAFT_MAX = 1f

        /** 满窗高基准（判据③）。 */
        const val VENT_BASE = 320f

        /** 吹动阈值：通风量严格高于此值判吹动书页（判据④）。 */
        const val FLUTTER_DRAFT = 0.6f
    }

    /** 当前气窗快照（不可变，外部只读）。 */
    var state: TransomState = TransomState(
        spec = TransomSpec(ventHeightDp = 0f, windLevel = 0f),
        draft = 0f,
        pageFlutter = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingtransomStage = ReadingtransomStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingtransomMark = ReadingtransomMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingtransomStats = ReadingtransomStats.Empty
        private set

    /** 当前窗高（已钳制）。 */
    private var ventHeightDp: Float = 0f

    /** 当前风力（已钳制）。 */
    private var windLevel: Float = 0f

    /** 是否已设窗高（判据⑥ Empty 口径）。 */
    private var ventKnown: Boolean = false

    /** 是否已设风力；吹动判定需两维齐套（判据④）。 */
    private var windSet: Boolean = false

    /** 当前吹动标志（快照回读）。 */
    private var pageFlutter: Boolean = false

    /** 当前通风量（快照回读）。 */
    private var draft: Float = 0f

    /** 上一条原始窗高；用于判据⑤幂等比对。 */
    private var rawVent: Float? = null

    /** 上一条原始风力；用于判据⑤幂等比对。 */
    private var rawWind: Float? = null

    /** 降级置位：发生过 clamped / pageFlutter 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingtransomEvent): TransomState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingtransomEvent.SetVent -> onSetVent(event.h)
            is ReadingtransomEvent.SetWind -> onSetWind(event.v)
            ReadingtransomEvent.Reset -> onReset()
        }
    }

    private fun onSetVent(h: Float): TransomState {
        if (stage == ReadingtransomStage.Failed) {
            return reject()
        }
        if (h.isNaN() || h.isInfinite()) {
            fail("窗高非有限值：$h")
            return state
        }
        ventKnown = true

        // 判据⑤：连续同窗高同风力幂等，早退不改状态，避免重复累加吹动 / 钳制计数。
        val idempotent = rawVent != null && rawVent == h && rawWind != null && rawWind == windLevel
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingtransomMark.IDEMPOTENT
            return publish()
        }

        val clamped = h < VENT_MIN || h > VENT_MAX
        ventHeightDp = h.coerceIn(VENT_MIN, VENT_MAX)
        rawVent = h

        recomputeDraft()
        // 判据④：次维风力未上报时不据默认零值判吹动；齐套后按 false→true 跃迁落账一次。
        val wasFlutter = pageFlutter
        val flutterNow = windSet && draft > FLUTTER_DRAFT
        pageFlutter = flutterNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingtransomMark.CLAMPED
            }
            flutterNow -> {
                degraded = true
                if (!wasFlutter) {
                    stats = stats.copy(flutterCount = stats.flutterCount + 1)
                }
                lastMark = ReadingtransomMark.FLUTTER
            }
            else -> lastMark = ReadingtransomMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetWind(v: Float): TransomState {
        if (stage == ReadingtransomStage.Failed) {
            return reject()
        }
        // 判据⑥：未设窗高时风力动作被拒，快照保持 Empty。
        if (!ventKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("风力非有限值：$v")
            return state
        }

        // 判据⑤：连续同风力同窗高幂等，早退不改状态。
        val idempotent = rawWind != null && rawWind == v && rawVent != null && rawVent == ventHeightDp
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingtransomMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < WIND_MIN || v > WIND_MAX
        windLevel = v.coerceIn(WIND_MIN, WIND_MAX)
        windSet = true
        rawWind = v

        recomputeDraft()
        val wasFlutter = pageFlutter
        val flutterNow = draft > FLUTTER_DRAFT
        pageFlutter = flutterNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingtransomMark.CLAMPED
            }
            flutterNow -> {
                degraded = true
                if (!wasFlutter) {
                    stats = stats.copy(flutterCount = stats.flutterCount + 1)
                }
                lastMark = ReadingtransomMark.FLUTTER
            }
            else -> lastMark = ReadingtransomMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): TransomState {
        ventHeightDp = 0f
        windLevel = 0f
        ventKnown = false
        windSet = false
        pageFlutter = false
        draft = 0f
        rawVent = null
        rawWind = null
        degraded = false
        stage = ReadingtransomStage.Empty
        reason = null
        lastMark = ReadingtransomMark.PLAIN
        return publish()
    }

    /** 判据③：通风量 = min(1, 窗高/320 × 风力)，钳到 [0, 1]。 */
    private fun recomputeDraft() {
        val raw = ventHeightDp / VENT_BASE * windLevel
        draft = min(DRAFT_MAX, raw.coerceIn(0f, DRAFT_MAX))
    }

    private fun refreshStage() {
        if (stage == ReadingtransomStage.Failed) {
            return
        }
        stage = when {
            !ventKnown -> ReadingtransomStage.Empty
            degraded -> ReadingtransomStage.Degraded
            else -> ReadingtransomStage.Ready
        }
    }

    private fun reject(): TransomState {
        lastMark = ReadingtransomMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingtransomStage.Failed
        lastMark = ReadingtransomMark.INVALID
    }

    private fun publish(): TransomState {
        state = TransomState(
            spec = TransomSpec(ventHeightDp = ventHeightDp, windLevel = windLevel),
            draft = draft,
            pageFlutter = pageFlutter,
        )
        return state
    }
}
