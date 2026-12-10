package io.legado.app.core.host.readingshadow

import io.legado.app.core.host.readingshadow.ShadowSpec
import io.legado.app.core.host.readingshadow.ShadowState
import io.legado.app.core.host.readingshadow.ReadingshadowEvent
import io.legado.app.core.host.readingshadow.ReadingshadowMark
import io.legado.app.core.host.readingshadow.ReadingshadowStage
import io.legado.app.core.host.readingshadow.ReadingshadowStats
import kotlin.math.min

/**
 * 阅读阴影状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，投影钳制、
 * 阴影深度折算与过暗判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① castLengthDp 钳到 [0, 800]，越界计 clamped。
 * - ② lightElevationDeg 钳到 [10, 90]，越界计 clamped。
 * - ③ shadeDepth = min(1, cast/800 × 0.6 + (1 − elev/90) × 0.4)，钳到 [0,1]。
 * - ④ shadeDepth > 0.75 时 tooDark=true，计 tooDark。
 * - ⑤ 同投影同高角幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / tooDark）/ Empty（未设投影）/ Failed。
 */
class ReadingshadowHost {

    private companion object {
        /** 投影下限（判据①）。 */
        const val CAST_MIN = 0f

        /** 投影上限（判据①）。 */
        const val CAST_MAX = 800f

        /** 高角下限（判据②）。 */
        const val ELEV_MIN = 10f

        /** 高角上限（判据②）。 */
        const val ELEV_MAX = 90f

        /** 过暗阈值：阴影深度高于该值判过暗（判据④）。 */
        const val TOO_DARK = 0.75f
    }

    /** 当前阴影快照（不可变，外部只读）。 */
    var state: ShadowState = ShadowState(
        spec = ShadowSpec(castLengthDp = 0f, lightElevationDeg = ELEV_MAX),
        shadeDepth = 0f,
        tooDark = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingshadowStage = ReadingshadowStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingshadowMark = ReadingshadowMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingshadowStats = ReadingshadowStats.Empty
        private set

    /** 当前投影（已钳制）。 */
    private var cast: Float = CAST_MIN

    /** 当前高角（已钳制）。 */
    private var elevation: Float = ELEV_MAX

    /** 是否已设投影（判据⑥ Empty 口径）。 */
    private var castKnown: Boolean = false

    /** 当前过暗标记（快照回读）。 */
    private var tooDark: Boolean = false

    /** 当前阴影深度（快照回读）。 */
    private var shadeDepth: Float = 0f

    /** 上一条原始投影；用于判据⑤幂等比对。 */
    private var rawCast: Float? = null

    /** 上一条原始高角；用于判据⑤幂等比对。 */
    private var rawElevation: Float? = null

    /** 降级置位：发生过 clamped / tooDark 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingshadowEvent): ShadowState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingshadowEvent.SetCast -> onSetCast(event.l)
            is ReadingshadowEvent.SetElevation -> onSetElevation(event.e)
            ReadingshadowEvent.Reset -> onReset()
        }
    }

    private fun onSetCast(l: Float): ShadowState {
        if (stage == ReadingshadowStage.Failed) {
            return reject()
        }
        if (l.isNaN() || l.isInfinite()) {
            fail("投影非有限值：$l")
            return state
        }
        castKnown = true

        // 判据⑤：连续同投影同高角幂等，早退不改状态，避免重复累加过暗 / 钳制计数。
        val idempotent = rawCast != null && rawCast == l && rawElevation != null && rawElevation == elevation
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingshadowMark.IDEMPOTENT
            return publish()
        }

        val clamped = l < CAST_MIN || l > CAST_MAX
        cast = l.coerceIn(CAST_MIN, CAST_MAX)
        rawCast = l
        rawElevation = elevation

        recomputeShade()
        val wasTooDark = tooDark
        tooDark = shadeDepth > TOO_DARK
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingshadowMark.CLAMPED
            }
            tooDark && !wasTooDark -> {
                degraded = true
                stats = stats.copy(tooDarkCount = stats.tooDarkCount + 1)
                lastMark = ReadingshadowMark.TOO_DARK
            }
            tooDark -> {
                degraded = true
                lastMark = ReadingshadowMark.TOO_DARK
            }
            else -> lastMark = ReadingshadowMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetElevation(e: Float): ShadowState {
        if (stage == ReadingshadowStage.Failed) {
            return reject()
        }
        // 判据⑥：未设投影时高角上报被拒，快照保持 Empty。
        if (!castKnown) {
            return reject()
        }
        if (e.isNaN() || e.isInfinite()) {
            fail("高角非有限值：$e")
            return state
        }

        // 判据⑤：连续同高角同投影幂等，早退不改状态。
        val idempotent = rawCast != null && rawElevation != null && rawElevation == e
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingshadowMark.IDEMPOTENT
            return publish()
        }

        val clamped = e < ELEV_MIN || e > ELEV_MAX
        elevation = e.coerceIn(ELEV_MIN, ELEV_MAX)
        rawElevation = e

        recomputeShade()
        val wasTooDark = tooDark
        tooDark = shadeDepth > TOO_DARK
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingshadowMark.CLAMPED
            }
            tooDark && !wasTooDark -> {
                degraded = true
                stats = stats.copy(tooDarkCount = stats.tooDarkCount + 1)
                lastMark = ReadingshadowMark.TOO_DARK
            }
            tooDark -> {
                degraded = true
                lastMark = ReadingshadowMark.TOO_DARK
            }
            else -> lastMark = ReadingshadowMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): ShadowState {
        cast = CAST_MIN
        elevation = ELEV_MAX
        castKnown = false
        tooDark = false
        shadeDepth = 0f
        rawCast = null
        rawElevation = null
        degraded = false
        stage = ReadingshadowStage.Empty
        reason = null
        lastMark = ReadingshadowMark.PLAIN
        return publish()
    }

    /** 判据③：阴影深度 = min(1, 投影/800 × 0.6 + (1 − 高角/90) × 0.4)，再钳到 [0,1]。 */
    private fun recomputeShade() {
        val castPart = cast / CAST_MAX * 0.6f
        val elevPart = (1f - elevation / ELEV_MAX) * 0.4f
        shadeDepth = min(1f, castPart + elevPart).coerceIn(0f, 1f)
    }

    private fun refreshStage() {
        if (stage == ReadingshadowStage.Failed) {
            return
        }
        stage = when {
            !castKnown -> ReadingshadowStage.Empty
            degraded -> ReadingshadowStage.Degraded
            else -> ReadingshadowStage.Ready
        }
    }

    private fun reject(): ShadowState {
        lastMark = ReadingshadowMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingshadowStage.Failed
        lastMark = ReadingshadowMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): ShadowState {
        state = ShadowState(
            spec = ShadowSpec(castLengthDp = cast, lightElevationDeg = elevation),
            shadeDepth = shadeDepth,
            tooDark = tooDark,
        )
        return state
    }
}
