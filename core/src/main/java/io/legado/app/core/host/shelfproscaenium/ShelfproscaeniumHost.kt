package io.legado.app.core.host.shelfproscaenium

import kotlin.math.min

/**
 * 台口状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，台口宽 / 进深钳制、
 * 观演视野折算与过扁判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① stageWidthMm 钳到 [1200, 12000]，越界计 clamped。
 * - ② depthMm 钳到 [400, 9000]，越界计 clamped。
 * - ③ aspect = 宽 / 进深；sight = min(1, 2.4 / aspect)，再钳到 [0, 1]。
 * - ④ aspect > 3.2 时 flat=true，计 flat。
 * - ⑤ 同宽同进深幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / flat）/ Empty（未设台口）/ Failed。
 *
 * 备注：本包两个字段恒为 Int，不存在 NaN / 无穷大入口；`fail()` / `INVALID` / `Failed`
 * 为对齐三包四态契约的预留收口，当前公共事件不可达，后续若接入浮点事件须先补有限值校验。
 */
class ShelfproscaeniumHost {

    private companion object {

        /** 台口宽下限（毫米，判据①）。 */
        const val WIDTH_MIN = 1200

        /** 台口宽上限（毫米，判据①）。 */
        const val WIDTH_MAX = 12000

        /** 进深下限（毫米，判据②）。 */
        const val DEPTH_MIN = 400

        /** 进深上限（毫米，判据②）。 */
        const val DEPTH_MAX = 9000

        /** 视野折算基准比：aspect 为 2.4 时视野取满（判据③）。 */
        const val SIGHT_NOMINAL = 2.4f

        /** 视野下限（判据③）。 */
        const val SIGHT_MIN = 0f

        /** 视野上限（判据③）。 */
        const val SIGHT_MAX = 1f

        /** 过扁闸门：面宽进深比严格大于 3.2 才计入过扁（判据④）。 */
        const val FLAT_GATE = 3.2f
    }

    /** 当前台口快照（不可变，外部只读）。 */
    var state: ProscaeniumState = ProscaeniumState(
        spec = ProscaeniumSpec(stageWidthMm = WIDTH_MIN, depthMm = DEPTH_MIN),
        sight = 0f,
        flat = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfproscaeniumStage = ShelfproscaeniumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfproscaeniumMark = ShelfproscaeniumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfproscaeniumStats = ShelfproscaeniumStats.Empty
        private set

    /** 当前台口宽（已钳制）。 */
    private var width: Int = WIDTH_MIN

    /** 当前进深（已钳制）。 */
    private var depth: Int = DEPTH_MIN

    /** 是否已设台口宽（判据⑥ Empty 口径）。 */
    private var widthKnown: Boolean = false

    /** 是否已设进深；过扁判定需两维齐套（判据④）。 */
    private var depthKnown: Boolean = false

    /** 当前过扁标记（快照回读）。 */
    private var flat: Boolean = false

    /** 当前观演视野（快照回读）。 */
    private var sight: Float = 0f

    /** 上一条原始台口宽；用于判据⑤幂等比对。 */
    private var rawWidth: Int? = null

    /** 上一条原始进深；用于判据⑤幂等比对。 */
    private var rawDepth: Int? = null

    /** 降级置位：发生过 clamped / flat 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfproscaeniumEvent): ProscaeniumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfproscaeniumEvent.SetWidth -> onSetWidth(event.mm)
            is ShelfproscaeniumEvent.SetDepth -> onSetDepth(event.mm)
            ShelfproscaeniumEvent.Reset -> onReset()
        }
    }

    private fun onSetWidth(mm: Int): ProscaeniumState {
        if (stage == ShelfproscaeniumStage.Failed) {
            return reject()
        }
        widthKnown = true

        // 判据⑤：连续同宽同进深幂等，早退不改状态，避免重复累加过扁 / 钳制计数。
        val idempotent = rawWidth != null && rawWidth == mm && rawDepth != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfproscaeniumMark.IDEMPOTENT
            return publish()
        }

        val clamped = mm < WIDTH_MIN || mm > WIDTH_MAX
        width = mm.coerceIn(WIDTH_MIN, WIDTH_MAX)
        rawWidth = mm

        recomputeSight()
        // 判据④：次维进深未上报时不据默认零值判过扁；齐套后按 false→true 跃迁落账一次。
        val wasFlat = flat
        val flatNow = depthKnown && currentAspect() > FLAT_GATE
        flat = flatNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfproscaeniumMark.CLAMPED
            }
            flatNow -> {
                degraded = true
                if (!wasFlat) {
                    stats = stats.copy(flatCount = stats.flatCount + 1)
                }
                lastMark = ShelfproscaeniumMark.FLAT
            }
            else -> lastMark = ShelfproscaeniumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetDepth(mm: Int): ProscaeniumState {
        if (stage == ShelfproscaeniumStage.Failed) {
            return reject()
        }
        // 判据⑥：未设台口宽时进深上报被拒，快照保持 Empty。
        if (!widthKnown) {
            return reject()
        }

        // 判据⑤：连续同进深同宽幂等，早退不改状态。
        val idempotent = rawWidth != null && rawDepth != null && rawDepth == mm
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfproscaeniumMark.IDEMPOTENT
            return publish()
        }

        val clamped = mm < DEPTH_MIN || mm > DEPTH_MAX
        depth = mm.coerceIn(DEPTH_MIN, DEPTH_MAX)
        depthKnown = true
        rawDepth = mm

        recomputeSight()
        val wasFlat = flat
        val flatNow = currentAspect() > FLAT_GATE
        flat = flatNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfproscaeniumMark.CLAMPED
            }
            flatNow -> {
                degraded = true
                if (!wasFlat) {
                    stats = stats.copy(flatCount = stats.flatCount + 1)
                }
                lastMark = ShelfproscaeniumMark.FLAT
            }
            else -> lastMark = ShelfproscaeniumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 当前面宽进深比（宽 / 进深，进深已钳到下限以上，除零不可达）。 */
    private fun currentAspect(): Float = width.toFloat() / depth.toFloat()

    /** 判据③：sight = min(1, 2.4 / aspect)，再钳到 [0, 1]。 */
    private fun recomputeSight() {
        val rawSight = SIGHT_NOMINAL / currentAspect()
        sight = min(SIGHT_MAX, rawSight.coerceIn(SIGHT_MIN, SIGHT_MAX))
    }

    private fun onReset(): ProscaeniumState {
        width = WIDTH_MIN
        depth = DEPTH_MIN
        widthKnown = false
        depthKnown = false
        flat = false
        sight = 0f
        rawWidth = null
        rawDepth = null
        degraded = false
        stage = ShelfproscaeniumStage.Empty
        reason = null
        lastMark = ShelfproscaeniumMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfproscaeniumStage.Failed) {
            return
        }
        stage = when {
            !widthKnown -> ShelfproscaeniumStage.Empty
            degraded -> ShelfproscaeniumStage.Degraded
            else -> ShelfproscaeniumStage.Ready
        }
    }

    private fun reject(): ProscaeniumState {
        lastMark = ShelfproscaeniumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 预留收口：Int 字段恒有限，当前无公共路径触发；激活前须先补有限值校验。
        reason = reasonText
        stage = ShelfproscaeniumStage.Failed
        lastMark = ShelfproscaeniumMark.INVALID
    }

    private fun publish(): ProscaeniumState {
        state = ProscaeniumState(
            spec = ProscaeniumSpec(stageWidthMm = width, depthMm = depth),
            sight = sight,
            flat = flat,
        )
        return state
    }
}
