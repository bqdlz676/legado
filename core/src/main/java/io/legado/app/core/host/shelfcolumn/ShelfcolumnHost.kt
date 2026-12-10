package io.legado.app.core.host.shelfcolumn

import io.legado.app.core.host.shelfcolumn.ShelfcolumnEvent
import io.legado.app.core.host.shelfcolumn.ShelfcolumnMark
import io.legado.app.core.host.shelfcolumn.ShelfcolumnStage
import io.legado.app.core.host.shelfcolumn.ShelfcolumnStats
import io.legado.app.core.host.shelfcolumn.ColumnSpec
import io.legado.app.core.host.shelfcolumn.ColumnState
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

/**
 * 书架立柱状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，截面 / 层高钳制、
 * 承重折算与双柱判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① sectionMm 钳到 [30, 200]，越界计 clamped。
 * - ② tierHeightMm 钳到 [200, 450]，越界计 clamped。
 * - ③ capacityKg = sectionMm × sectionMm / 1000 × (450 / max(tierHeightMm, 1))，钳到 [0, 500]，保留 1 位小数。
 * - ④ capacityKg < 60 时 doubleColumn=true，计 doubleColumn。
 * - ⑤ 同 section+tier 幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / doubleColumn）/ Empty（未设截面）/ Failed。
 */
class ShelfcolumnHost {

    private companion object {
        /** 截面下限（判据①）。 */
        const val SECTION_MIN = 30f

        /** 截面上限（判据①）。 */
        const val SECTION_MAX = 200f

        /** 层高下限（判据②）。 */
        const val TIER_MIN = 200f

        /** 层高上限（判据②）。 */
        const val TIER_MAX = 450f

        /** 截面折算分母：截面面积按 mm² 折 kg 荷载（判据③）。 */
        const val SECTION_DIV = 1000f

        /** 层高基准：450mm 时层高比为 1（判据③）。 */
        const val TIER_BASE = 450f

        /** 层高折算分母下限，避免除零（判据③）。 */
        const val TIER_DENOM_FLOOR = 1f

        /** 承重下限（判据③）。 */
        const val CAPACITY_MIN = 0f

        /** 承重上限（判据③）。 */
        const val CAPACITY_MAX = 500f

        /** 双柱阈值：承重严格小于该值判需双柱（判据④）。 */
        const val DOUBLE_THRESHOLD = 60f

        /** 承重保留 1 位小数的倍率（判据③）。 */
        const val ROUND_SCALE = 10f
    }

    /** 当前立柱快照（不可变，外部只读）。 */
    var state: ColumnState = ColumnState(
        spec = ColumnSpec(sectionMm = 0f, tierHeightMm = TIER_BASE),
        capacityKg = 0f,
        doubleColumn = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfcolumnStage = ShelfcolumnStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfcolumnMark = ShelfcolumnMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfcolumnStats = ShelfcolumnStats.Empty
        private set

    /** 当前截面（已钳制）。 */
    private var sectionMm: Float = 0f

    /** 当前层高（已钳制）；未上报前取层高基准 450，避免首截面折算分母异常。 */
    private var tierHeightMm: Float = TIER_BASE

    /** 是否已设截面（判据⑥ Empty 口径）。 */
    private var sectionKnown: Boolean = false

    /** 是否已设层高；未设前双柱标记不按基准默认值误判（次维齐套守卫）。 */
    private var tierKnown: Boolean = false

    /** 当前需双柱标记（快照回读）。 */
    private var doubleColumn: Boolean = false

    /** 当前承重（快照回读）。 */
    private var capacityKg: Float = 0f

    /** 上一条原始截面；用于判据⑤幂等比对。 */
    private var rawSection: Float? = null

    /** 上一条原始层高；用于判据⑤幂等比对。 */
    private var rawTier: Float? = null

    /** 降级置位：发生过 clamped / doubleColumn 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfcolumnEvent): ColumnState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfcolumnEvent.SetSection -> onSetSection(event.mm)
            is ShelfcolumnEvent.SetTier -> onSetTier(event.h)
            ShelfcolumnEvent.Reset -> onReset()
        }
    }

    private fun onSetSection(mm: Float): ColumnState {
        if (stage == ShelfcolumnStage.Failed) {
            return reject()
        }
        if (mm.isNaN() || mm.isInfinite()) {
            fail("截面非有限值：$mm")
            return state
        }
        sectionKnown = true

        // 判据⑤：连续同截面同层高幂等，早退不改状态，避免重复累加双柱 / 钳制计数。
        val idempotent = rawSection != null && rawSection == mm && rawTier != null && rawTier == tierHeightMm
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfcolumnMark.IDEMPOTENT
            return publish()
        }

        val clamped = mm < SECTION_MIN || mm > SECTION_MAX
        sectionMm = mm.coerceIn(SECTION_MIN, SECTION_MAX)
        rawSection = mm
        rawTier = tierHeightMm

        recomputeCapacity()
        // 判据④：层高维未上报时不按基准默认值复合误判需双柱；齐套后按 false→true 跃迁落账一次。
        val wasDouble = doubleColumn
        val doubleNow = tierKnown && capacityKg < DOUBLE_THRESHOLD
        doubleColumn = doubleNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfcolumnMark.CLAMPED
            }
            doubleNow -> {
                degraded = true
                if (!wasDouble) {
                    stats = stats.copy(doubleColumnCount = stats.doubleColumnCount + 1)
                }
                lastMark = ShelfcolumnMark.DOUBLE
            }
            else -> lastMark = ShelfcolumnMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTier(h: Float): ColumnState {
        if (stage == ShelfcolumnStage.Failed) {
            return reject()
        }
        if (h.isNaN() || h.isInfinite()) {
            fail("层高非有限值：$h")
            return state
        }
        // 判据⑥：未设截面时层高上报被拒，快照保持 Empty。
        if (!sectionKnown) {
            return reject()
        }

        // 判据⑤：连续同层高同截面幂等，早退不改状态。
        val idempotent = rawSection != null && rawTier != null && rawTier == h
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfcolumnMark.IDEMPOTENT
            return publish()
        }

        val clamped = h < TIER_MIN || h > TIER_MAX
        tierHeightMm = h.coerceIn(TIER_MIN, TIER_MAX)
        tierKnown = true
        rawTier = h

        recomputeCapacity()
        val wasDouble = doubleColumn
        val doubleNow = capacityKg < DOUBLE_THRESHOLD
        doubleColumn = doubleNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfcolumnMark.CLAMPED
            }
            doubleNow -> {
                degraded = true
                if (!wasDouble) {
                    stats = stats.copy(doubleColumnCount = stats.doubleColumnCount + 1)
                }
                lastMark = ShelfcolumnMark.DOUBLE
            }
            else -> lastMark = ShelfcolumnMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): ColumnState {
        sectionMm = 0f
        tierHeightMm = TIER_BASE
        sectionKnown = false
        tierKnown = false
        doubleColumn = false
        capacityKg = 0f
        rawSection = null
        rawTier = null
        degraded = false
        stage = ShelfcolumnStage.Empty
        reason = null
        lastMark = ShelfcolumnMark.PLAIN
        return publish()
    }

    /** 判据③：承重 = section²/1000 × (450 / max(tier, 1))，钳到 [0, 500] 后保留 1 位小数。 */
    private fun recomputeCapacity() {
        val sectionPart = sectionMm * sectionMm / SECTION_DIV
        val tierPart = TIER_BASE / max(tierHeightMm, TIER_DENOM_FLOOR)
        val rawCapacity = sectionPart * tierPart
        capacityKg = round1(min(CAPACITY_MAX, rawCapacity.coerceIn(CAPACITY_MIN, CAPACITY_MAX)))
    }

    /** 保留 1 位小数：先放大 10 倍四舍五入再缩回，避免浮点尾差直接进快照。 */
    private fun round1(value: Float): Float = round(value * ROUND_SCALE) / ROUND_SCALE

    private fun refreshStage() {
        if (stage == ShelfcolumnStage.Failed) {
            return
        }
        stage = when {
            !sectionKnown -> ShelfcolumnStage.Empty
            degraded -> ShelfcolumnStage.Degraded
            else -> ShelfcolumnStage.Ready
        }
    }

    private fun reject(): ColumnState {
        lastMark = ShelfcolumnMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfcolumnStage.Failed
        lastMark = ShelfcolumnMark.INVALID
    }

    private fun publish(): ColumnState {
        state = ColumnState(
            spec = ColumnSpec(sectionMm = sectionMm, tierHeightMm = tierHeightMm),
            capacityKg = capacityKg,
            doubleColumn = doubleColumn,
        )
        return state
    }
}
