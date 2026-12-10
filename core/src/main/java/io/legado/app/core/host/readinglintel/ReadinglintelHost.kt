package io.legado.app.core.host.readinglintel

import io.legado.app.core.host.readinglintel.LintelSpec
import io.legado.app.core.host.readinglintel.LintelState
import io.legado.app.core.host.readinglintel.ReadinglintelEvent
import io.legado.app.core.host.readinglintel.ReadinglintelMark
import io.legado.app.core.host.readinglintel.ReadinglintelStage
import io.legado.app.core.host.readinglintel.ReadinglintelStats

/**
 * 阅读门楣状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，净空 / 调整
 * 公式与钳制回落规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不
 * 依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① lintelHeightDp 钳到 [120,400]，越界计 clamped。
 * - ② bookHeightDp 钳到 [60,320]，越界计 clamped。
 * - ③ clearance = (楣高-书高)/楣高，钳到 [0,1]，负数钳 0。
 * - ④ clearance < 0.2 时 adjust = true，计 adjust。
 * - ⑤ 同一 (lintelHeightDp, bookHeightDp) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / adjust）/ Empty（未设楣高）/ Failed。
 */
class ReadinglintelHost {

    private companion object {
        /** 楣高下限（判据①）。 */
        const val LINTEL_MIN = 120f

        /** 楣高上限（判据①）。 */
        const val LINTEL_MAX = 400f

        /** 书高下限（判据②）。 */
        const val BOOK_MIN = 60f

        /** 书高上限（判据②）。 */
        const val BOOK_MAX = 320f

        /** 净空归一上限（判据③）。 */
        const val CLEAR_MAX = 1f

        /** 调整判定净空阈值（判据④）。 */
        const val ADJUST_THRESHOLD = 0.2f
    }

    /** 当前门楣快照（不可变，外部只读）。 */
    var state: LintelState = LintelState(
        spec = LintelSpec(lintelHeightDp = 0f, bookHeightDp = 0f),
        clearance = 0f,
        adjust = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadinglintelStage = ReadinglintelStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadinglintelMark = ReadinglintelMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadinglintelStats = ReadinglintelStats.Empty
        private set

    /** 楣高是否已设置；未设置落 Empty（判据⑥）。 */
    private var lintelSet: Boolean = false

    /** 书高是否已设置；未设前调整标记不按默认 0 误判（次维齐套守卫）。 */
    private var bookSet: Boolean = false

    /** 当前归一后的楣高（dp）。 */
    private var lintel: Float = 0f

    /** 当前归一后的书高（dp）。 */
    private var book: Float = 0f

    /** 当前净空。 */
    private var clearance: Float = 0f

    /** 当前是否需调整。 */
    private var adjust: Boolean = false

    /** 降级置位：发生过 clamped / adjust 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadinglintelEvent): LintelState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadinglintelEvent.SetLintel -> onSetLintel(event.h)
            is ReadinglintelEvent.SetBook -> onSetBook(event.h)
            ReadinglintelEvent.Reset -> onReset()
        }
    }

    private fun onSetLintel(h: Float): LintelState {
        if (stage == ReadinglintelStage.Failed) {
            return reject()
        }
        if (h.isNaN() || h.isInfinite()) {
            fail("楣高含非有限浮点：$h")
            return state
        }

        val clamped = h < LINTEL_MIN || h > LINTEL_MAX
        val lintelClamped = h.coerceIn(LINTEL_MIN, LINTEL_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等；幂等不抢先于钳制 / 调整判定。
        val idempotent = lintelSet && lintel == lintelClamped && book == this.book

        lintel = lintelClamped
        lintelSet = true
        val wasAdjust = adjust
        recompute()
        // 判据④：书高维未上报时不按默认零值复合误判需调整；齐套后按 false→true 跃迁落账一次。
        val adjustNow = bookSet && clearance < ADJUST_THRESHOLD
        adjust = adjustNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadinglintelMark.CLAMPED
            }
            adjustNow -> {
                degraded = true
                if (!wasAdjust) {
                    stats = stats.copy(adjustCount = stats.adjustCount + 1)
                }
                lastMark = ReadinglintelMark.ADJUST
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ReadinglintelMark.IDEMPOTENT
            }
            else -> lastMark = ReadinglintelMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onSetBook(h: Float): LintelState {
        if (stage == ReadinglintelStage.Failed) {
            return reject()
        }
        if (h.isNaN() || h.isInfinite()) {
            fail("书高含非有限浮点：$h")
            return state
        }
        // 判据⑥：未设楣高时书高动作被拒，快照保持空态。
        if (!lintelSet) {
            return reject()
        }

        val clamped = h < BOOK_MIN || h > BOOK_MAX
        val bookClamped = h.coerceIn(BOOK_MIN, BOOK_MAX)
        // 判据⑤：归一后规格完全相同才幂等；幂等不抢先于钳制 / 调整判定。
        val idempotent = lintelSet && book == bookClamped && lintel == this.lintel

        book = bookClamped
        bookSet = true
        val wasAdjust = adjust
        recompute()
        val adjustNow = clearance < ADJUST_THRESHOLD
        adjust = adjustNow
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadinglintelMark.CLAMPED
            }
            adjustNow -> {
                degraded = true
                if (!wasAdjust) {
                    stats = stats.copy(adjustCount = stats.adjustCount + 1)
                }
                lastMark = ReadinglintelMark.ADJUST
            }
            idempotent -> {
                stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
                lastMark = ReadinglintelMark.IDEMPOTENT
            }
            else -> lastMark = ReadinglintelMark.PLAIN
        }
        if (!idempotent) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    /** 净空 = (楣高-书高)/楣高，钳到 [0,1]，负数钳 0；楣高钳后 ≥120，不除零（判据③）。 */
    private fun recompute() {
        val raw = (lintel - book) / lintel
        clearance = raw.coerceIn(0f, CLEAR_MAX)
        adjust = clearance < ADJUST_THRESHOLD
    }

    private fun onReset(): LintelState {
        lintelSet = false
        lintel = 0f
        book = 0f
        bookSet = false
        clearance = 0f
        adjust = false
        degraded = false
        stage = ReadinglintelStage.Empty
        reason = null
        lastMark = ReadinglintelMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadinglintelStage.Failed) {
            return
        }
        stage = when {
            !lintelSet -> ReadinglintelStage.Empty
            degraded -> ReadinglintelStage.Degraded
            else -> ReadinglintelStage.Ready
        }
    }

    private fun reject(): LintelState {
        lastMark = ReadinglintelMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadinglintelStage.Failed
        lastMark = ReadinglintelMark.FAILED_INPUT
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): LintelState {
        state = LintelState(
            spec = LintelSpec(lintelHeightDp = lintel, bookHeightDp = book),
            clearance = clearance,
            adjust = adjust,
        )
        return state
    }
}
