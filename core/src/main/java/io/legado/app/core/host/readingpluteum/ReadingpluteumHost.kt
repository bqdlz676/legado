package io.legado.app.core.host.readingpluteum

import io.legado.app.core.host.readingpluteum.PluteumSpec
import io.legado.app.core.host.readingpluteum.PluteumState
import io.legado.app.core.host.readingpluteum.ReadingpluteumEvent
import io.legado.app.core.host.readingpluteum.ReadingpluteumMark
import io.legado.app.core.host.readingpluteum.ReadingpluteumStage
import io.legado.app.core.host.readingpluteum.ReadingpluteumStats

/**
 * 书架隔板状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，进深 / 板厚钳制与
 * 过薄判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① depthMm 钳到 [150, 600]，越界计 clamped。
 * - ② boardMm 钳到 [8, 40]，越界计 clamped。
 * - ③ support = min(1, (600−进深)/450×0.4 + 板厚/40×0.6)，再钳到 [0,1]。
 * - ④ boardMm < 14 时 thin=true，计 thin（14 不判）。
 * - ⑤ 同进深同板厚重复下发幂等，计 idempotent，不改状态。
 * - ⑥ 四态 Ready / Degraded（clamped / thin）/ Empty（未设进深）/ Failed。
 */
class ReadingpluteumHost {

    private companion object {
        /** 进深下限（判据①）。 */
        const val DEPTH_MIN = 150

        /** 进深上限（判据①）。 */
        const val DEPTH_MAX = 600

        /** 进深归一跨距：上限减下限（判据③）。 */
        const val DEPTH_SPAN = 450f

        /** 进深项权重（判据③）。 */
        const val DEPTH_WEIGHT = 0.4f

        /** 板厚下限（判据②）。 */
        const val BOARD_MIN = 8

        /** 板厚上限（判据②）。 */
        const val BOARD_MAX = 40

        /** 板厚项权重（判据③）。 */
        const val BOARD_WEIGHT = 0.6f

        /** 过薄闸门：板厚严格小于此值判 thin（判据④）。 */
        const val THIN_GATE = 14

        /** 承托度下限（判据③）。 */
        const val SUPPORT_MIN = 0f

        /** 承托度上限（判据③）。 */
        const val SUPPORT_MAX = 1f
    }

    /** 当前隔板快照（不可变，外部只读）；未设进深时规格为零值。 */
    var state: PluteumState = PluteumState(
        spec = PluteumSpec(depthMm = DEPTH_MIN, boardMm = BOARD_MIN),
        support = 0f,
        thin = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingpluteumStage = ReadingpluteumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingpluteumMark = ReadingpluteumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingpluteumStats = ReadingpluteumStats.Empty
        private set

    /** 当前进深（已钳制）。 */
    private var depth: Int = DEPTH_MIN

    /** 当前板厚（已钳制）。 */
    private var board: Int = BOARD_MIN

    /** 是否已设进深（判据⑥ Empty 口径）。 */
    private var depthKnown: Boolean = false

    /** 是否已设板厚；未设前不触发过薄回读，避免空数据误报。 */
    private var boardKnown: Boolean = false

    /** 当前过薄标记（快照回读）。 */
    private var thin: Boolean = false

    /** 当前承托度（快照回读）。 */
    private var support: Float = 0f

    /** 上一条原始进深；用于判据⑤幂等比对。 */
    private var rawDepth: Int? = null

    /** 上一条原始板厚；用于判据⑤幂等比对。 */
    private var rawBoard: Int? = null

    /** 降级置位：发生过 clamped / thin 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingpluteumEvent): PluteumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingpluteumEvent.SetDepth -> onSetDepth(event.mm)
            is ReadingpluteumEvent.SetBoard -> onSetBoard(event.mm)
            ReadingpluteumEvent.Reset -> onReset()
        }
    }

    private fun onSetDepth(n: Int): PluteumState {
        if (stage == ReadingpluteumStage.Failed) {
            return reject()
        }

        // 判据⑤：两值均已设且进深未变才幂等，早退不改状态，避免重复累加钳制 / 过薄计数。
        val idempotent = rawDepth != null && rawDepth == n && boardKnown
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingpluteumMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < DEPTH_MIN || n > DEPTH_MAX
        depth = n.coerceIn(DEPTH_MIN, DEPTH_MAX)
        rawDepth = n
        depthKnown = true

        recomputeSupport()
        // 判据④：过薄归属板厚维度；进深事件只回读已设板厚，板厚未设不得按默认最小值误判（空维度豁免）。
        val wasThin = thin
        val thinNow = boardKnown && board < THIN_GATE
        thin = thinNow

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingpluteumMark.CLAMPED
            }
            thinNow -> {
                degraded = true
                if (!wasThin) {
                    stats = stats.copy(thinCount = stats.thinCount + 1)
                }
                lastMark = ReadingpluteumMark.THIN
            }
            else -> lastMark = ReadingpluteumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetBoard(n: Int): PluteumState {
        if (stage == ReadingpluteumStage.Failed) {
            return reject()
        }
        // 判据⑥：未设进深时板厚上报被拒，快照保持 Empty（板厚先于进深判 rejected）。
        if (!depthKnown) {
            return reject()
        }

        val idempotent = rawDepth != null && rawBoard != null && rawBoard == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingpluteumMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < BOARD_MIN || n > BOARD_MAX
        board = n.coerceIn(BOARD_MIN, BOARD_MAX)
        rawBoard = n
        boardKnown = true

        recomputeSupport()
        val wasThin = thin
        val thinNow = board < THIN_GATE
        thin = thinNow

        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingpluteumMark.CLAMPED
            }
            thinNow -> {
                degraded = true
                if (!wasThin) {
                    stats = stats.copy(thinCount = stats.thinCount + 1)
                }
                lastMark = ReadingpluteumMark.THIN
            }
            else -> lastMark = ReadingpluteumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：承托度 = min(1, (600−进深)/450×0.4 + 板厚/40×0.6)，再钳到 [0, 1]。 */
    private fun recomputeSupport() {
        val depthPart = (DEPTH_MAX - depth).toFloat() / DEPTH_SPAN * DEPTH_WEIGHT
        val boardPart = board.toFloat() / BOARD_MAX.toFloat() * BOARD_WEIGHT
        val rawSupport = depthPart + boardPart
        support = minOf(SUPPORT_MAX, rawSupport.coerceIn(SUPPORT_MIN, SUPPORT_MAX))
    }

    private fun onReset(): PluteumState {
        depth = DEPTH_MIN
        board = BOARD_MIN
        depthKnown = false
        boardKnown = false
        thin = false
        support = 0f
        rawDepth = null
        rawBoard = null
        degraded = false
        stage = ReadingpluteumStage.Empty
        reason = null
        lastMark = ReadingpluteumMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingpluteumStage.Failed) {
            return
        }
        stage = when {
            !depthKnown -> ReadingpluteumStage.Empty
            degraded -> ReadingpluteumStage.Degraded
            else -> ReadingpluteumStage.Ready
        }
    }

    private fun reject(): PluteumState {
        lastMark = ReadingpluteumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 本包入参均为 Int，无非有限浮点入口；该分支为契约对齐保留，运行期不可达。
        reason = reasonText
        stage = ReadingpluteumStage.Failed
        lastMark = ReadingpluteumMark.INVALID
    }

    private fun publish(): PluteumState {
        state = PluteumState(
            spec = PluteumSpec(depthMm = depth, boardMm = board),
            support = support,
            thin = thin,
        )
        return state
    }
}
