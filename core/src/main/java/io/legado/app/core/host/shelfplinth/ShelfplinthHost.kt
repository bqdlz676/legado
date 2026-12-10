package io.legado.app.core.host.shelfplinth

import io.legado.app.core.host.shelfplinth.PlinthSpec
import io.legado.app.core.host.shelfplinth.PlinthState
import io.legado.app.core.host.shelfplinth.ShelfplinthEvent
import io.legado.app.core.host.shelfplinth.ShelfplinthMark
import io.legado.app.core.host.shelfplinth.ShelfplinthStage
import io.legado.app.core.host.shelfplinth.ShelfplinthStats
import kotlin.math.min

/**
 * 书架踢脚状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，防潮裕度折算与
 * 贴墙判定、钳制回落规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不
 * 依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① plinthHeightMm 钳到 [0,150] 毫米，越界计 clamped。
 * - ② wallGapMm 钳到 [0,60] 毫米，越界计 clamped。
 * - ③ dampMargin = min(1, 踢脚高/150 × 0.5 + (1 - 离墙距/60) × 0.5)，钳到 [0,1]。
 * - ④ dampMargin < 0.3 时 snugAgainstWall = true，计 snugAgainstWall。
 * - ⑤ 同一 (plinthHeightMm, wallGapMm) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / snugAgainstWall）/ Empty（未设踢脚高）/ Failed。
 */
class ShelfplinthHost {

    private companion object {
        /** 踢脚高下限（毫米，判据①）。 */
        const val HEIGHT_MIN = 0f

        /** 踢脚高上限（毫米，判据①）。 */
        const val HEIGHT_MAX = 150f

        /** 离墙距下限（毫米，判据②）。 */
        const val GAP_MIN = 0f

        /** 离墙距上限（毫米，判据②）。 */
        const val GAP_MAX = 60f

        /** 踢脚高满档折算分母（判据③）。 */
        const val HEIGHT_FULL = 150f

        /** 离墙距满档折算分母（判据③）。 */
        const val GAP_FULL = 60f

        /** 踢脚高在防潮裕度中的权重（判据③）。 */
        const val HEIGHT_WEIGHT = 0.5f

        /** 贴墙余量在防潮裕度中的权重（判据③）。 */
        const val GAP_WEIGHT = 0.5f

        /** 防潮裕度下限（判据③）。 */
        const val MARGIN_MIN = 0f

        /** 防潮裕度上限（判据③）。 */
        const val MARGIN_MAX = 1f

        /** 贴墙触发防潮裕度阈值（判据④）。 */
        const val SNUG_THRESHOLD = 0.3f
    }

    /** 当前书架踢脚快照（不可变，外部只读）。 */
    var state: PlinthState = PlinthState(
        spec = PlinthSpec(plinthHeightMm = 0f, wallGapMm = 0f),
        dampMargin = 0f,
        snugAgainstWall = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfplinthStage = ShelfplinthStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfplinthMark = ShelfplinthMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfplinthStats = ShelfplinthStats.Empty
        private set

    /** 踢脚高是否已设置；未设置落 Empty（判据⑥）。 */
    private var heightSet: Boolean = false
    private var gapSet: Boolean = false

    /** 当前归一后的踢脚高（毫米）。 */
    private var plinthHeightMm: Float = 0f

    /** 当前归一后的离墙距（毫米）。 */
    private var wallGapMm: Float = 0f

    /** 当前防潮裕度。 */
    private var dampMargin: Float = 0f

    /** 当前是否需贴墙。 */
    private var snugAgainstWall: Boolean = false

    /** 上一帧贴墙状态：用于 false→true 边沿触发，避免同一条记录被两个 setter 重复计次。 */
    private var wasSnug: Boolean = false

    /** 降级置位：发生过 clamped / snugAgainstWall 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfplinthEvent): PlinthState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfplinthEvent.SetHeight -> onSetHeight(event.mm)
            is ShelfplinthEvent.SetGap -> onSetGap(event.mm)
            ShelfplinthEvent.Reset -> onReset()
        }
    }

    private fun onSetHeight(mm: Float): PlinthState {
        if (stage == ShelfplinthStage.Failed) {
            return reject()
        }
        if (mm.isNaN() || mm.isInfinite()) {
            fail("踢脚高含非有限浮点：$mm")
            return state
        }

        val clamped = mm < HEIGHT_MIN || mm > HEIGHT_MAX
        val height = mm.coerceIn(HEIGHT_MIN, HEIGHT_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (heightSet && height == plinthHeightMm && wallGapMm == this.wallGapMm) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfplinthMark.IDEMPOTENT
            return publish()
        }

        plinthHeightMm = height
        heightSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = when {
            clamped -> ShelfplinthMark.CLAMPED
            snugAgainstWall -> ShelfplinthMark.SNUG_AGAINST_WALL
            else -> ShelfplinthMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetGap(mm: Float): PlinthState {
        if (stage == ShelfplinthStage.Failed) {
            return reject()
        }
        if (mm.isNaN() || mm.isInfinite()) {
            fail("离墙距含非有限浮点：$mm")
            return state
        }

        val clamped = mm < GAP_MIN || mm > GAP_MAX
        val gap = mm.coerceIn(GAP_MIN, GAP_MAX)
        // 判据⑤：归一后规格完全相同才幂等。
        if (heightSet && gapSet && gap == wallGapMm && plinthHeightMm == this.plinthHeightMm) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfplinthMark.IDEMPOTENT
            return publish()
        }

        wallGapMm = gap
        gapSet = true
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = when {
            clamped -> ShelfplinthMark.CLAMPED
            snugAgainstWall -> ShelfplinthMark.SNUG_AGAINST_WALL
            else -> ShelfplinthMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 防潮裕度 = 踢脚高/150 × 0.5 + (1 - 离墙距/60) × 0.5（钳到 [0,1]）；贴墙 = 裕度 < 0.3（判据③④）。 */
    private fun recompute() {
        val heightPart = plinthHeightMm / HEIGHT_FULL * HEIGHT_WEIGHT
        val gapPart = (1f - wallGapMm / GAP_FULL) * GAP_WEIGHT
        dampMargin = min(MARGIN_MAX, (heightPart + gapPart).coerceIn(MARGIN_MIN, MARGIN_MAX))
        val nextSnug = dampMargin < SNUG_THRESHOLD
        // 合取从属标记：只在 false→true 边沿累计，两个 setter 共用本段判定，同一条记录不双计。
        if (nextSnug && !wasSnug) {
            degraded = true
            stats = stats.copy(snugAgainstWallCount = stats.snugAgainstWallCount + 1)
        }
        wasSnug = nextSnug
        snugAgainstWall = nextSnug
    }

    private fun onReset(): PlinthState {
        heightSet = false
        gapSet = false
        plinthHeightMm = 0f
        wallGapMm = 0f
        dampMargin = 0f
        snugAgainstWall = false
        wasSnug = false
        degraded = false
        stage = ShelfplinthStage.Empty
        reason = null
        lastMark = ShelfplinthMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfplinthStage.Failed) {
            return
        }
        stage = when {
            !heightSet -> ShelfplinthStage.Empty
            degraded -> ShelfplinthStage.Degraded
            else -> ShelfplinthStage.Ready
        }
    }

    private fun reject(): PlinthState {
        lastMark = ShelfplinthMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfplinthStage.Failed
        lastMark = ShelfplinthMark.FAILED_INPUT
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): PlinthState {
        state = PlinthState(
            spec = PlinthSpec(plinthHeightMm = plinthHeightMm, wallGapMm = wallGapMm),
            dampMargin = dampMargin,
            snugAgainstWall = snugAgainstWall,
        )
        return state
    }
}
