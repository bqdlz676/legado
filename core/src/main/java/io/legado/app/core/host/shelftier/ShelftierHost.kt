package io.legado.app.core.host.shelftier

import io.legado.app.core.host.shelftier.ShelftierEvent
import io.legado.app.core.host.shelftier.ShelftierMark
import io.legado.app.core.host.shelftier.ShelftierStage
import io.legado.app.core.host.shelftier.ShelftierStats
import io.legado.app.core.host.shelftier.TierSpec
import io.legado.app.core.host.shelftier.TierState
import kotlin.math.max
import kotlin.math.min

/**
 * 书架层档状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，适配率折算与
 * 书脊挤压判定、钳制回落规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不
 * 依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① tierHeightMm 钳到 [150,450] 毫米，越界计 clamped。
 * - ② tallestBookMm 钳到 [80,420] 毫米，越界计 clamped。
 * - ③ fitRatio = min(1, (层档高 - 最高书高) / max(层档高,1) × 2)，钳到 [0,1]。
 * - ④ fitRatio < 0.1 时 squeezed = true，计 squeezed。
 * - ⑤ 同一 (tierHeightMm, tallestBookMm) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / squeezed）/ Empty（未设层高）/ Failed。
 */
class ShelftierHost {

    private companion object {
        /** 层档高下限（毫米，判据①）。 */
        const val TIER_MIN = 150f

        /** 层档高上限（毫米，判据①）。 */
        const val TIER_MAX = 450f

        /** 最高书高下限（毫米，判据②）。 */
        const val BOOK_MIN = 80f

        /** 最高书高上限（毫米，判据②）。 */
        const val BOOK_MAX = 420f

        /** 适配率放大系数（判据③）。 */
        const val RATIO_GAIN = 2f

        /** 适配率下限（判据③）。 */
        const val RATIO_MIN = 0f

        /** 适配率上限（判据③）。 */
        const val RATIO_MAX = 1f

        /** 书脊挤压触发适配率阈值（判据④）。 */
        const val SQUEEZE_THRESHOLD = 0.1f
    }

    /** 当前书架层档快照（不可变，外部只读）。 */
    var state: TierState = TierState(
        spec = TierSpec(tierHeightMm = 0f, tallestBookMm = 0f),
        fitRatio = 0f,
        squeezed = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelftierStage = ShelftierStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelftierMark = ShelftierMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelftierStats = ShelftierStats.Empty
        private set

    /** 层档高是否已设置；未设置落 Empty（判据⑥）。 */
    private var tierSet: Boolean = false

    /** 当前归一后的层档高（毫米）。 */
    private var tierHeightMm: Float = 0f

    /** 当前归一后的最高书高（毫米）。 */
    private var tallestBookMm: Float = 0f

    /** 当前适配率。 */
    private var fitRatio: Float = 0f

    /** 当前是否挤压书脊。 */
    private var squeezed: Boolean = false

    /** 降级置位：发生过 clamped / squeezed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelftierEvent): TierState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelftierEvent.SetTier -> onSetTier(event.mm)
            is ShelftierEvent.SetBook -> onSetBook(event.mm)
            ShelftierEvent.Reset -> onReset()
        }
    }

    private fun onSetTier(mm: Float): TierState {
        if (stage == ShelftierStage.Failed) {
            return reject()
        }
        if (mm.isNaN() || mm.isInfinite()) {
            fail("层档高含非有限浮点：$mm")
            return state
        }

        val clamped = mm < TIER_MIN || mm > TIER_MAX
        val tier = mm.coerceIn(TIER_MIN, TIER_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (tierSet && tier == tierHeightMm && tallestBookMm == this.tallestBookMm) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelftierMark.IDEMPOTENT
            return publish()
        }

        tierHeightMm = tier
        tierSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (squeezed) {
            degraded = true
            stats = stats.copy(squeezedCount = stats.squeezedCount + 1)
        }
        lastMark = when {
            clamped -> ShelftierMark.CLAMPED
            squeezed -> ShelftierMark.SQUEEZED
            else -> ShelftierMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetBook(mm: Float): TierState {
        if (stage == ShelftierStage.Failed) {
            return reject()
        }
        if (mm.isNaN() || mm.isInfinite()) {
            fail("最高书高含非有限浮点：$mm")
            return state
        }

        val clamped = mm < BOOK_MIN || mm > BOOK_MAX
        val book = mm.coerceIn(BOOK_MIN, BOOK_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (tierSet && book == tallestBookMm && tierHeightMm == this.tierHeightMm) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelftierMark.IDEMPOTENT
            return publish()
        }

        tallestBookMm = book
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (squeezed) {
            degraded = true
            stats = stats.copy(squeezedCount = stats.squeezedCount + 1)
        }
        lastMark = when {
            clamped -> ShelftierMark.CLAMPED
            squeezed -> ShelftierMark.SQUEEZED
            else -> ShelftierMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 适配率 = (层档高 - 最高书高) / max(层档高,1) × 2（钳到 [0,1]）；挤压 = 适配率 < 0.1（判据③④）。 */
    private fun recompute() {
        val denom = max(tierHeightMm, 1f)
        val raw = (tierHeightMm - tallestBookMm) / denom * RATIO_GAIN
        fitRatio = min(RATIO_MAX, raw.coerceIn(RATIO_MIN, RATIO_MAX))
        squeezed = fitRatio < SQUEEZE_THRESHOLD
    }

    private fun onReset(): TierState {
        tierSet = false
        tierHeightMm = 0f
        tallestBookMm = 0f
        fitRatio = 0f
        squeezed = false
        degraded = false
        stage = ShelftierStage.Empty
        reason = null
        lastMark = ShelftierMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelftierStage.Failed) {
            return
        }
        stage = when {
            !tierSet -> ShelftierStage.Empty
            degraded -> ShelftierStage.Degraded
            else -> ShelftierStage.Ready
        }
    }

    private fun reject(): TierState {
        lastMark = ShelftierMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelftierStage.Failed
        lastMark = ShelftierMark.FAILED_INPUT
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): TierState {
        state = TierState(
            spec = TierSpec(tierHeightMm = tierHeightMm, tallestBookMm = tallestBookMm),
            fitRatio = fitRatio,
            squeezed = squeezed,
        )
        return state
    }
}
