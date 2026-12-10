package io.legado.app.core.host.shelfprothyrum

import io.legado.app.core.host.shelfprothyrum.ProthyrumSpec
import io.legado.app.core.host.shelfprothyrum.ProthyrumState
import io.legado.app.core.host.shelfprothyrum.ShelfprothyrumEvent
import io.legado.app.core.host.shelfprothyrum.ShelfprothyrumMark
import io.legado.app.core.host.shelfprothyrum.ShelfprothyrumStage
import io.legado.app.core.host.shelfprothyrum.ShelfprothyrumStats

/**
 * 门廊前柱状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，柱距 / 前挑钳制与
 * 过窄判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① columnSpacingMm 钳到 [300, 4000] mm，越界计 clamped。
 * - ② projectionMm 钳到 [100, 2500] mm，越界计 clamped。
 * - ③ openness = 柱距/4000×0.5 + 前挑/2500×0.5，取 min(1) 后钳到 [0,1]。
 * - ④ columnSpacingMm < 600f 时 cramped=true，计 cramped。
 * - ⑤ 同 spacing / projection 重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / cramped）/ Empty（未设柱距）/ Failed。
 */
class ShelfprothyrumHost {

    private companion object {
        /** 柱距下限 mm（判据①）。 */
        const val SPACING_MIN = 300f

        /** 柱距上限 mm（判据①）。 */
        const val SPACING_MAX = 4000f

        /** 前挑下限 mm（判据②）。 */
        const val PROJECTION_MIN = 100f

        /** 前挑上限 mm（判据②）。 */
        const val PROJECTION_MAX = 2500f

        /** 过窄阈值：柱距严格小于此值判 cramped（判据④）。 */
        const val CRAMPED_BELOW = 600f

        /** 柱距折合开敞度权重（判据③）。 */
        const val WEIGHT_SPACING = 0.5f

        /** 前挑折合开敞度权重（判据③）。 */
        const val WEIGHT_PROJECTION = 0.5f
    }

    /** 当前门廊快照（不可变，外部只读）；未设柱距时规格为零值。 */
    var state: ProthyrumState = ProthyrumState(
        spec = ProthyrumSpec(columnSpacingMm = 0f, projectionMm = 0f),
        openness = 0f,
        cramped = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfprothyrumStage = ShelfprothyrumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfprothyrumMark = ShelfprothyrumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfprothyrumStats = ShelfprothyrumStats.Empty
        private set

    /** 当前柱距 mm；null 表示未设柱距（Empty）。 */
    private var spacing: Float? = null

    /** 当前前挑深度 mm（判据②）。 */
    private var projection: Float = 0f

    /** 是否已设过柱距；未设落 Empty（判据⑥）。 */
    private var spacingSet: Boolean = false

    /** 前挑是否已设过；用于区分首次下发与同值幂等。 */
    private var projectionSet: Boolean = false

    /** 降级置位：发生过 clamped / cramped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfprothyrumEvent): ProthyrumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfprothyrumEvent.SetSpacing -> onSetSpacing(event.v)
            is ShelfprothyrumEvent.SetProjection -> onSetProjection(event.v)
            is ShelfprothyrumEvent.Reset -> onReset()
        }
    }

    private fun onSetSpacing(raw: Float): ProthyrumState {
        if (stage == ShelfprothyrumStage.Failed) {
            return reject()
        }
        if (raw.isNaN() || raw.isInfinite()) {
            fail("柱距含非有限浮点值：$raw")
            return state
        }
        val stored = spacing
        if (spacingSet && stored != null && raw == stored) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfprothyrumMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < SPACING_MIN || raw > SPACING_MAX
        val spacingValue = raw.coerceIn(SPACING_MIN, SPACING_MAX)
        spacing = spacingValue
        spacingSet = true
        val cramped = spacingValue < CRAMPED_BELOW
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (cramped) {
            degraded = true
            stats = stats.copy(crampedCount = stats.crampedCount + 1)
        }
        lastMark = when {
            cramped -> ShelfprothyrumMark.CRAMPED
            clamped -> ShelfprothyrumMark.CLAMPED
            else -> ShelfprothyrumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetProjection(raw: Float): ProthyrumState {
        if (stage == ShelfprothyrumStage.Failed) {
            return reject()
        }
        if (raw.isNaN() || raw.isInfinite()) {
            fail("前挑深度含非有限浮点值：$raw")
            return state
        }
        if (projectionSet && raw == projection) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfprothyrumMark.IDEMPOTENT
            refreshStage()
            return publish()
        }
        val clamped = raw < PROJECTION_MIN || raw > PROJECTION_MAX
        projection = raw.coerceIn(PROJECTION_MIN, PROJECTION_MAX)
        projectionSet = true
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = if (clamped) ShelfprothyrumMark.CLAMPED else ShelfprothyrumMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): ProthyrumState {
        spacing = null
        projection = 0f
        spacingSet = false
        projectionSet = false
        degraded = false
        reason = null
        stage = ShelfprothyrumStage.Empty
        lastMark = ShelfprothyrumMark.PLAIN
        return publish()
    }

    /** 开敞度：柱距/4000×0.5 + 前挑/2500×0.5，取 min(1) 后钳到 [0,1]（判据③）。 */
    private fun opennessOf(): Float {
        val spacingPart = (spacing ?: 0f) / SPACING_MAX * WEIGHT_SPACING
        val projectionPart = projection / PROJECTION_MAX * WEIGHT_PROJECTION
        val raw = minOf(1f, spacingPart + projectionPart)
        return raw.coerceIn(0f, 1f)
    }

    /** 过窄：柱距严格小于 600mm（判据④）。 */
    private fun crampedOf(): Boolean {
        val current = spacing ?: return false
        return current < CRAMPED_BELOW
    }

    private fun refreshStage() {
        if (stage == ShelfprothyrumStage.Failed) {
            return
        }
        stage = when {
            !spacingSet -> ShelfprothyrumStage.Empty
            degraded -> ShelfprothyrumStage.Degraded
            else -> ShelfprothyrumStage.Ready
        }
    }

    private fun reject(): ProthyrumState {
        lastMark = ShelfprothyrumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfprothyrumStage.Failed
        lastMark = ShelfprothyrumMark.INVALID
    }

    private fun publish(): ProthyrumState {
        val spec = ProthyrumSpec(columnSpacingMm = spacing ?: 0f, projectionMm = projection)
        state = ProthyrumState(spec = spec, openness = opennessOf(), cramped = crampedOf())
        return state
    }
}
