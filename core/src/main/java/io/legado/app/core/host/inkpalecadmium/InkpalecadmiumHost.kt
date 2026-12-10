package io.legado.app.core.host.inkpalecadmium

import io.legado.app.core.host.inkpalecadmium.InkpalecadmiumEvent
import io.legado.app.core.host.inkpalecadmium.InkpalecadmiumMark
import io.legado.app.core.host.inkpalecadmium.InkpalecadmiumStage
import io.legado.app.core.host.inkpalecadmium.InkpalecadmiumStats
import io.legado.app.core.host.inkpalecadmium.PalecadmiumSpec
import io.legado.app.core.host.inkpalecadmium.PalecadmiumState
import kotlin.math.min

/**
 * 淡镉黄状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，比例 / 调白量钳制、
 * 柔和度折算与发粉判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① cadmiumRatio 钳到 [0, 1]，越界计 clamped。
 * - ② whitening 钳到 [0, 1]，越界计 clamped。
 * - ③ softness = min(1, 镉黄×0.65 + 调白×0.35)，钳到 [0, 1]。
 * - ④ whitening > 0.7 时 pinkening=true，计 pinkening；发粉需调白量齐套，且只在
 *   false→true 跃迁时落一次账，重复落定事件不重复累计。
 * - ⑤ 同比例同调白幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / pinkening）/ Empty（未设镉黄）/ Failed。
 */
class InkpalecadmiumHost {

    private companion object {
        /** 镉黄比例下限（判据①）。 */
        const val RATIO_MIN = 0f

        /** 镉黄比例上限（判据①）。 */
        const val RATIO_MAX = 1f

        /** 调白量下限（判据②）。 */
        const val WHITE_MIN = 0f

        /** 调白量上限（判据②）。 */
        const val WHITE_MAX = 1f

        /** 镉黄比例折算权重（判据③）。 */
        const val RATIO_WEIGHT = 0.65f

        /** 调白量折算权重（判据③）。 */
        const val WHITE_WEIGHT = 0.35f

        /** 柔和度下限（判据③）。 */
        const val SOFT_MIN = 0f

        /** 柔和度上限（判据③）。 */
        const val SOFT_MAX = 1f

        /** 发粉阈值：调白量严格大于该值判发粉（判据④）。 */
        const val PINK_WHITE_GATE = 0.7f
    }

    /** 当前淡镉黄快照（不可变，外部只读）。 */
    var state: PalecadmiumState = PalecadmiumState(
        spec = PalecadmiumSpec(cadmiumRatio = 0f, whitening = 0f),
        softness = 0f,
        pinkening = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkpalecadmiumStage = InkpalecadmiumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkpalecadmiumMark = InkpalecadmiumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkpalecadmiumStats = InkpalecadmiumStats.Empty
        private set

    /** 当前镉黄比例（已钳制）。 */
    private var cadmiumRatio: Float = 0f

    /** 当前调白量（已钳制）。 */
    private var whitening: Float = 0f

    /** 是否已设镉黄比例（判据⑥ Empty 口径）。 */
    private var ratioKnown: Boolean = false

    /** 当前发粉标记（快照回读）。 */
    private var pinkening: Boolean = false

    /** 当前柔和度（快照回读）。 */
    private var softness: Float = 0f

    /** 上一条原始镉黄比例；用于判据⑤幂等比对。 */
    private var rawRatio: Float? = null

    /** 上一条原始调白量；用于判据⑤幂等比对。 */
    private var rawWhite: Float? = null

    /** 降级置位：发生过 clamped / pinkening 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InkpalecadmiumEvent): PalecadmiumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkpalecadmiumEvent.SetCadmium -> onSetCadmium(event.v)
            is InkpalecadmiumEvent.SetWhite -> onSetWhite(event.v)
            InkpalecadmiumEvent.Reset -> onReset()
        }
    }

    private fun onSetCadmium(v: Float): PalecadmiumState {
        if (stage == InkpalecadmiumStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("镉黄比例非有限值：$v")
            return state
        }
        ratioKnown = true

        // 判据⑤：连续同比例同调白幂等；另一维未设前不命中幂等，避免钳制被早退跳过。
        val idempotent = rawRatio != null && rawRatio == v && rawWhite != null && rawWhite == whitening
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkpalecadmiumMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < RATIO_MIN || v > RATIO_MAX
        cadmiumRatio = v.coerceIn(RATIO_MIN, RATIO_MAX)
        rawRatio = v

        recomputeSoftness()
        // 调白量未设时不判发粉：发粉只在调白量已知语境下成立（判据④）；跃迁时才落账。
        val wasPinkening = pinkening
        val pinkeningNow = rawWhite != null && whitening > PINK_WHITE_GATE
        pinkening = pinkeningNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkpalecadmiumMark.CLAMPED
            }
            pinkeningNow -> {
                degraded = true
                if (!wasPinkening) {
                    stats = stats.copy(pinkeningCount = stats.pinkeningCount + 1)
                }
                lastMark = InkpalecadmiumMark.PINKENING
            }
            else -> lastMark = InkpalecadmiumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetWhite(v: Float): PalecadmiumState {
        if (stage == InkpalecadmiumStage.Failed) {
            return reject()
        }
        // 判据⑥：未设镉黄比例时调白上报被拒，快照保持 Empty。
        if (!ratioKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("调白量非有限值：$v")
            return state
        }

        // 判据⑤：连续同调白同比例幂等；另一维未设前不命中幂等。
        val idempotent = rawWhite != null && rawWhite == v && rawRatio != null && rawRatio == cadmiumRatio
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InkpalecadmiumMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < WHITE_MIN || v > WHITE_MAX
        whitening = v.coerceIn(WHITE_MIN, WHITE_MAX)
        rawWhite = v

        recomputeSoftness()
        val wasPinkening = pinkening
        val pinkeningNow = whitening > PINK_WHITE_GATE
        pinkening = pinkeningNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InkpalecadmiumMark.CLAMPED
            }
            pinkeningNow -> {
                degraded = true
                if (!wasPinkening) {
                    stats = stats.copy(pinkeningCount = stats.pinkeningCount + 1)
                }
                lastMark = InkpalecadmiumMark.PINKENING
            }
            else -> lastMark = InkpalecadmiumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): PalecadmiumState {
        cadmiumRatio = 0f
        whitening = 0f
        ratioKnown = false
        pinkening = false
        softness = 0f
        rawRatio = null
        rawWhite = null
        degraded = false
        stage = InkpalecadmiumStage.Empty
        reason = null
        lastMark = InkpalecadmiumMark.PLAIN
        return publish()
    }

    /** 判据③：柔和度 = min(1, 镉黄×0.65 + 调白×0.35)，再钳到 [0, 1]。 */
    private fun recomputeSoftness() {
        val ratioPart = cadmiumRatio * RATIO_WEIGHT
        val whitePart = whitening * WHITE_WEIGHT
        val rawValue = ratioPart + whitePart
        softness = min(1f, rawValue).coerceIn(SOFT_MIN, SOFT_MAX)
    }

    private fun refreshStage() {
        if (stage == InkpalecadmiumStage.Failed) {
            return
        }
        stage = when {
            !ratioKnown -> InkpalecadmiumStage.Empty
            degraded -> InkpalecadmiumStage.Degraded
            else -> InkpalecadmiumStage.Ready
        }
    }

    private fun reject(): PalecadmiumState {
        lastMark = InkpalecadmiumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = InkpalecadmiumStage.Failed
        lastMark = InkpalecadmiumMark.INVALID
    }

    private fun publish(): PalecadmiumState {
        state = PalecadmiumState(
            spec = PalecadmiumSpec(cadmiumRatio = cadmiumRatio, whitening = whitening),
            softness = softness,
            pinkening = pinkening,
        )
        return state
    }
}
