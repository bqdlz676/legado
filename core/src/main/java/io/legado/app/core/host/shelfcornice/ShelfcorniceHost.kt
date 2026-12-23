package io.legado.app.core.host.shelfcornice

import io.legado.app.core.host.shelfcornice.ShelfcorniceEvent
import io.legado.app.core.host.shelfcornice.ShelfcorniceMark
import io.legado.app.core.host.shelfcornice.ShelfcorniceStage
import io.legado.app.core.host.shelfcornice.ShelfcorniceStats
import io.legado.app.core.host.shelfcornice.CorniceSpec
import io.legado.app.core.host.shelfcornice.CorniceState
import kotlin.math.min

/**
 * 书架檐口线脚状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，层数 / 出挑钳制、
 * 层次韵律折算与积尘判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① mouldingCount 钳到 [1, 7]，越界计 clamped。
 * - ② projectionMm 钳到 [10, 90]，越界计 clamped。
 * - ③ rhythm = min(1, 层数/7×0.6 + 出挑/90×0.4)，钳到 [0, 1]。
 * - ④ 出挑深 > 70mm 时 dusty=true，计 dusty。
 * - ⑤ 同层同挑幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / dusty）/ Empty（未设层数）/ Failed。
 *
 * Host 不取系统时钟、不碰平台类型；非有限浮点输入进 Failed，不产生 NaN 状态。
 */
class ShelfcorniceHost {

    private companion object {
        /** 层数下限（判据①）。 */
        const val MOULD_MIN = 1

        /** 层数上限（判据①）。 */
        const val MOULD_MAX = 7

        /** 层数折算基准：7 层时层项为 1（判据③）。 */
        const val MOULD_BASE = 7

        /** 出挑下限（毫米，判据②）。 */
        const val PROJ_MIN = 10f

        /** 出挑上限（毫米，判据②）。 */
        const val PROJ_MAX = 90f

        /** 出挑折算基准：90mm 时挑项为 1（判据③）。 */
        const val PROJ_BASE = 90f

        /** 层项权重（判据③）。 */
        const val MOULD_WEIGHT = 0.6f

        /** 挑项权重（判据③）。 */
        const val PROJ_WEIGHT = 0.4f

        /** 韵律下限（判据③）。 */
        const val RHYTHM_MIN = 0f

        /** 韵律上限（判据③）。 */
        const val RHYTHM_MAX = 1f

        /** 积尘闸门：出挑深严格大于 70mm 才计入（判据④）。 */
        const val DUSTY_GATE = 70f
    }

    /** 当前檐口快照（不可变，外部只读）。 */
    var state: CorniceState = CorniceState(
        spec = CorniceSpec(mouldingCount = MOULD_MIN, projectionMm = PROJ_MIN),
        rhythm = 0f,
        dusty = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfcorniceStage = ShelfcorniceStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfcorniceMark = ShelfcorniceMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfcorniceStats = ShelfcorniceStats.Empty
        private set

    /** 当前层数（已钳制）。 */
    private var moulding: Int = MOULD_MIN

    /** 当前出挑深（已钳制）。 */
    private var projection: Float = PROJ_MIN

    /** 是否已设层数（判据⑥ Empty 口径）。 */
    private var mouldKnown: Boolean = false

    /** 是否已设出挑；未设前不触发积尘标记，避免空数据误报。 */
    private var projKnown: Boolean = false

    /** 当前积尘标记（快照回读）。 */
    private var dusty: Boolean = false

    /** 当前层次韵律（快照回读）。 */
    private var rhythm: Float = 0f

    /** 上一条原始层数；用于判据⑤幂等比对。 */
    private var rawMould: Int? = null

    /** 上一条原始出挑；用于判据⑤幂等比对。 */
    private var rawProj: Float? = null

    /** 降级置位：发生过 clamped / dusty 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfcorniceEvent): CorniceState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfcorniceEvent.SetMouldings -> onSetMouldings(event.n)
            is ShelfcorniceEvent.SetProjection -> onSetProjection(event.p)
            ShelfcorniceEvent.Reset -> onReset()
        }
    }

    private fun onSetMouldings(n: Int): CorniceState {
        if (stage == ShelfcorniceStage.Failed) {
            return reject()
        }
        mouldKnown = true

        // 判据⑤：连续同层同挑幂等，早退不改状态，避免重复累加积尘 / 钳制计数。
        val idempotent = rawMould != null && rawMould == n && rawProj != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfcorniceMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < MOULD_MIN || n > MOULD_MAX
        moulding = n.coerceIn(MOULD_MIN, MOULD_MAX)
        rawMould = n

        recomputeRhythm()
        // 积尘由出挑闸门共同判定：层数事件只回读快照标记，不重复累计积尘计数，避免同态双计。
        dusty = projKnown && projection > DUSTY_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ShelfcorniceMark.CLAMPED
        } else {
            lastMark = ShelfcorniceMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetProjection(p: Float): CorniceState {
        if (stage == ShelfcorniceStage.Failed) {
            return reject()
        }
        // 判据⑥：未设层数时出挑上报被拒，快照保持 Empty。
        if (!mouldKnown) {
            return reject()
        }
        if (!p.isFinite()) {
            fail("出挑深含非有限浮点值：$p")
            return publish()
        }
        projKnown = true

        // 判据⑤：连续同挑同层幂等，早退不改状态。
        val idempotent = rawMould != null && rawProj != null && rawProj == p
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfcorniceMark.IDEMPOTENT
            return publish()
        }

        val clamped = p < PROJ_MIN || p > PROJ_MAX
        projection = p.coerceIn(PROJ_MIN, PROJ_MAX)
        rawProj = p

        recomputeRhythm()
        dusty = projection > DUSTY_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfcorniceMark.CLAMPED
            }
            dusty -> {
                degraded = true
                stats = stats.copy(dustyCount = stats.dustyCount + 1)
                lastMark = ShelfcorniceMark.DUSTY
            }
            else -> lastMark = ShelfcorniceMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：韵律 = min(1, 层数/7×0.6 + 出挑/90×0.4)，再钳到 [0, 1]。 */
    private fun recomputeRhythm() {
        val mouldPart = moulding.toFloat() / MOULD_BASE * MOULD_WEIGHT
        val projPart = projection / PROJ_BASE * PROJ_WEIGHT
        val rawRhythm = mouldPart + projPart
        rhythm = min(RHYTHM_MAX, rawRhythm.coerceIn(RHYTHM_MIN, RHYTHM_MAX))
    }

    private fun onReset(): CorniceState {
        moulding = MOULD_MIN
        projection = PROJ_MIN
        mouldKnown = false
        projKnown = false
        dusty = false
        rhythm = 0f
        rawMould = null
        rawProj = null
        degraded = false
        stage = ShelfcorniceStage.Empty
        reason = null
        lastMark = ShelfcorniceMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfcorniceStage.Failed) {
            return
        }
        stage = when {
            !mouldKnown -> ShelfcorniceStage.Empty
            degraded -> ShelfcorniceStage.Degraded
            else -> ShelfcorniceStage.Ready
        }
    }

    private fun reject(): CorniceState {
        lastMark = ShelfcorniceMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfcorniceStage.Failed
        lastMark = ShelfcorniceMark.INVALID
    }

    private fun publish(): CorniceState {
        val next = CorniceState(
            spec = CorniceSpec(mouldingCount = moulding, projectionMm = projection),
            rhythm = rhythm,
            dusty = dusty,
        )
        state = next
        return next
    }
}
