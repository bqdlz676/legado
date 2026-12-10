package io.legado.app.core.host.shelfsconce

import io.legado.app.core.host.shelfsconce.SconceSpec
import io.legado.app.core.host.shelfsconce.SconceState
import io.legado.app.core.host.shelfsconce.ShelfsconceEvent
import io.legado.app.core.host.shelfsconce.ShelfsconceMark
import io.legado.app.core.host.shelfsconce.ShelfsconceStage
import io.legado.app.core.host.shelfsconce.ShelfsconceStats

/**
 * 书架壁灯座状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，照明覆盖 /
 * 补灯公式与钳制回落规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不
 * 依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① lampCount 钳到 [0,12]，越界计 clamped。
 * - ② bookCount 钳到 [0,300]，越界计 clamped。
 * - ③ bookCount 为 0 时 coverage=1（记 fullCover）；否则 coverage = min(1, 灯数×25/书数)，钳到 [0,1]。
 * - ④ bookCount > 0 且 coverage < 0.5 时 needMore = true，计 needMore。
 * - ⑤ 同一 (lampCount, bookCount) 幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（有 clamped / needMore）/ Empty（未设灯数）/ Failed。
 */
class ShelfsconceHost {

    private companion object {
        /** 灯数下限（判据①）。 */
        const val LAMP_MIN = 0

        /** 灯数上限（判据①）。 */
        const val LAMP_MAX = 12

        /** 书数下限（判据②）。 */
        const val BOOK_MIN = 0

        /** 书数上限（判据②）。 */
        const val BOOK_MAX = 300

        /** 单灯满照折算册数（判据③）。 */
        const val BOOK_PER_LAMP = 25f

        /** 覆盖归一上限（判据③）。 */
        const val COVER_MAX = 1f

        /** 补灯判定覆盖阈值（判据④）。 */
        const val NEED_MORE_THRESHOLD = 0.5f
    }

    /** 当前壁灯座快照（不可变，外部只读）。 */
    var state: SconceState = SconceState(
        spec = SconceSpec(lampCount = 0, bookCount = 0),
        coverage = 0f,
        needMore = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfsconceStage = ShelfsconceStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfsconceMark = ShelfsconceMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfsconceStats = ShelfsconceStats.Empty
        private set

    /** 灯数是否已设置；未设置落 Empty（判据⑥）。 */
    private var lampSet: Boolean = false

    /** 书数是否已上报；补灯判定需两维齐套（判据④）。 */
    private var bookSet: Boolean = false

    /** 当前归一后的灯数。 */
    private var lamp: Int = 0

    /** 当前归一后的书数。 */
    private var book: Int = 0

    /** 当前照明覆盖。 */
    private var coverage: Float = 0f

    /** 当前是否需补灯。 */
    private var needMore: Boolean = false

    /** 降级置位：发生过 clamped / needMore 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfsconceEvent): SconceState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfsconceEvent.SetLamp -> onSetLamp(event.n)
            is ShelfsconceEvent.SetBook -> onSetBook(event.n)
            ShelfsconceEvent.Reset -> onReset()
        }
    }

    private fun onSetLamp(n: Int): SconceState {
        if (stage == ShelfsconceStage.Failed) {
            return reject()
        }

        val clamped = n < LAMP_MIN || n > LAMP_MAX
        val lampClamped = n.coerceIn(LAMP_MIN, LAMP_MAX)
        // 判据⑤：归一后与当前规格完全相同则幂等，不改状态。
        if (lampSet && lamp == lampClamped && book == this.book) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfsconceMark.IDEMPOTENT
            return publish()
        }

        lamp = lampClamped
        lampSet = true
        // 判据④：书数未上报时不据默认零值判补灯；齐套后按 false→true 跃迁落账一次。
        val wasNeedMore = needMore
        recompute()
        val needNow = bookSet && book > BOOK_MIN && coverage < NEED_MORE_THRESHOLD
        needMore = needNow
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (needNow) {
            degraded = true
            if (!wasNeedMore) {
                stats = stats.copy(needMoreCount = stats.needMoreCount + 1)
            }
        }
        lastMark = when {
            clamped -> ShelfsconceMark.CLAMPED
            needNow -> ShelfsconceMark.NEED_MORE
            book == BOOK_MIN -> ShelfsconceMark.FULL_COVER
            else -> ShelfsconceMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetBook(n: Int): SconceState {
        if (stage == ShelfsconceStage.Failed) {
            return reject()
        }
        // 判据⑥：未设灯数时书数动作被拒，快照保持空态。
        if (!lampSet) {
            return reject()
        }

        val clamped = n < BOOK_MIN || n > BOOK_MAX
        val bookClamped = n.coerceIn(BOOK_MIN, BOOK_MAX)
        // 判据⑤：归一后规格完全相同才幂等；首条钳到下限 0 撞上初始书数 0，规格相同早退，不计 clamp。
        val clampLandsOnDefault = clamped && !bookSet && bookClamped == book
        if (bookSet && book == bookClamped && lamp == this.lamp) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfsconceMark.IDEMPOTENT
            return publish()
        }

        book = bookClamped
        bookSet = true
        // 判据④：只在 false→true 跃迁时落一次补灯账，重复落定事件不重复累计。
        val wasNeedMore = needMore
        recompute()
        val needNow = book > BOOK_MIN && coverage < NEED_MORE_THRESHOLD
        needMore = needNow
        val fullCover = book == BOOK_MIN && !clamped && !needNow
        if (clamped && !clampLandsOnDefault) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (needNow) {
            degraded = true
            if (!wasNeedMore) {
                stats = stats.copy(needMoreCount = stats.needMoreCount + 1)
            }
        }
        if (fullCover) {
            stats = stats.copy(fullCoverCount = stats.fullCoverCount + 1)
        }
        lastMark = when {
            clamped -> ShelfsconceMark.CLAMPED
            needNow -> ShelfsconceMark.NEED_MORE
            fullCover -> ShelfsconceMark.FULL_COVER
            else -> ShelfsconceMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 覆盖：书数为 0 记满覆盖；否则 灯数×25/书数 钳到 [0,1]（判据③）；补灯判定在两个 setter 内按齐套守卫落账（判据④）。 */
    private fun recompute() {
        coverage = if (book == BOOK_MIN) {
            COVER_MAX
        } else {
            val raw = lamp.toFloat() * BOOK_PER_LAMP / book.toFloat()
            raw.coerceIn(0f, COVER_MAX)
        }
    }

    private fun onReset(): SconceState {
        lampSet = false
        bookSet = false
        lamp = 0
        book = 0
        coverage = 0f
        needMore = false
        degraded = false
        stage = ShelfsconceStage.Empty
        reason = null
        lastMark = ShelfsconceMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfsconceStage.Failed) {
            return
        }
        stage = when {
            !lampSet -> ShelfsconceStage.Empty
            degraded -> ShelfsconceStage.Degraded
            else -> ShelfsconceStage.Ready
        }
    }

    private fun reject(): SconceState {
        lastMark = ShelfsconceMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfsconceStage.Failed
        lastMark = ShelfsconceMark.FAILED_INPUT
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): SconceState {
        state = SconceState(
            spec = SconceSpec(lampCount = lamp, bookCount = book),
            coverage = coverage,
            needMore = needMore,
        )
        return state
    }
}
