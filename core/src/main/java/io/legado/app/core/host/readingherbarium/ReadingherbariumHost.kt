package io.legado.app.core.host.readingherbarium

import io.legado.app.core.host.readingherbarium.HerbariumSpec
import io.legado.app.core.host.readingherbarium.HerbariumState
import io.legado.app.core.host.readingherbarium.ReadingherbariumEvent
import io.legado.app.core.host.readingherbarium.ReadingherbariumMark
import io.legado.app.core.host.readingherbarium.ReadingherbariumStage
import io.legado.app.core.host.readingherbarium.ReadingherbariumStats
import kotlin.math.min

/**
 * 标本室状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，册数 / 干湿度钳制、
 * 保存年限折算与虫蛀判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① specimenBookCount 钳到 [1, 200]，越界计 clamped。
 * - ② drynessRatio 钳到 [0, 1]，越界计 clamped。
 * - ③ preservation = min(1, 册数/200×0.3 + 干湿度×0.7)，钳到 [0, 1]。
 * - ④ drynessRatio < 0.3 时 infested=true，计 infested。
 * - ⑤ 同册同干幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / infested）/ Empty（未设册数）/ Failed。
 */
class ReadingherbariumHost {

    private companion object {
        /** 标本册数下限（判据①）。 */
        const val BOOK_MIN = 1

        /** 标本册数上限（判据①）。 */
        const val BOOK_MAX = 200

        /** 册数折算基准：200 册时册数项为 1（判据③）。 */
        const val BOOK_BASE = 200f

        /** 干湿度比下限（判据②）。 */
        const val DRY_MIN = 0f

        /** 干湿度比上限（判据②）。 */
        const val DRY_MAX = 1f

        /** 册数项权重（判据③）。 */
        const val BOOK_WEIGHT = 0.3f

        /** 干湿度项权重（判据③）。 */
        const val DRY_WEIGHT = 0.7f

        /** 保存年限下限（判据③）。 */
        const val PRES_MIN = 0f

        /** 保存年限上限（判据③）。 */
        const val PRES_MAX = 1f

        /** 虫蛀闸门：干湿度比严格小于 0.3 才计入（判据④）。 */
        const val INFEST_GATE = 0.3f
    }

    /** 当前标本室快照（不可变，外部只读）。 */
    var state: HerbariumState = HerbariumState(
        spec = HerbariumSpec(specimenBookCount = BOOK_MIN, drynessRatio = DRY_MIN),
        preservation = 0f,
        infested = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingherbariumStage = ReadingherbariumStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingherbariumMark = ReadingherbariumMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingherbariumStats = ReadingherbariumStats.Empty
        private set

    /** 当前标本册数（已钳制）。 */
    private var books: Int = BOOK_MIN

    /** 当前干湿度比（已钳制）。 */
    private var dryness: Float = DRY_MIN

    /** 是否已设册数（判据⑥ Empty 口径）。 */
    private var booksKnown: Boolean = false

    /** 当前虫蛀标记（快照回读）。 */
    private var infested: Boolean = false

    /** 当前保存年限（快照回读）。 */
    private var preservation: Float = 0f

    /** 上一条原始册数；用于判据⑤幂等比对。 */
    private var rawBooks: Int? = null

    /** 上一条原始干湿度比；用于判据⑤幂等比对。 */
    private var rawDryness: Float? = null

    /** 降级置位：发生过 clamped / infested 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingherbariumEvent): HerbariumState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingherbariumEvent.SetBooks -> onSetBooks(event.n)
            is ReadingherbariumEvent.SetDryness -> onSetDryness(event.r)
            ReadingherbariumEvent.Reset -> onReset()
        }
    }

    private fun onSetBooks(n: Int): HerbariumState {
        if (stage == ReadingherbariumStage.Failed) {
            return reject()
        }
        booksKnown = true

        // 判据⑤：连续同册同干幂等，早退不改状态，避免重复累加虫蛀 / 钳制计数。
        val idempotent = rawBooks != null && rawBooks == n && rawDryness != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingherbariumMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < BOOK_MIN || n > BOOK_MAX
        books = n.coerceIn(BOOK_MIN, BOOK_MAX)
        rawBooks = n

        recomputePreservation()
        // 虫蛀由干湿度闸门决定：册数事件只回读快照标记，不重复累计虫蛀计数，避免同态双计。
        infested = dryness < INFEST_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadingherbariumMark.CLAMPED
        } else {
            lastMark = ReadingherbariumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetDryness(r: Float): HerbariumState {
        if (stage == ReadingherbariumStage.Failed) {
            return reject()
        }
        if (r.isNaN() || r.isInfinite()) {
            fail("干湿度比非有限值：$r")
            return state
        }
        // 判据⑥：未设册数时干湿度上报被拒，快照保持 Empty。
        if (!booksKnown) {
            return reject()
        }

        // 判据⑤：连续同干同册幂等，早退不改状态。
        val idempotent = rawBooks != null && rawDryness != null && rawDryness == r
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingherbariumMark.IDEMPOTENT
            return publish()
        }

        val clamped = r < DRY_MIN || r > DRY_MAX
        dryness = r.coerceIn(DRY_MIN, DRY_MAX)
        rawDryness = r

        recomputePreservation()
        infested = dryness < INFEST_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingherbariumMark.CLAMPED
            }
            infested -> {
                degraded = true
                stats = stats.copy(infestedCount = stats.infestedCount + 1)
                lastMark = ReadingherbariumMark.INFESTED
            }
            else -> lastMark = ReadingherbariumMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：保存年限 = min(1, 册数/200×0.3 + 干湿度×0.7)，再钳到 [0, 1]。 */
    private fun recomputePreservation() {
        val bookPart = books.toFloat() / BOOK_BASE * BOOK_WEIGHT
        val dryPart = dryness * DRY_WEIGHT
        val rawPreservation = bookPart + dryPart
        preservation = min(PRES_MAX, rawPreservation.coerceIn(PRES_MIN, PRES_MAX))
    }

    private fun onReset(): HerbariumState {
        books = BOOK_MIN
        dryness = DRY_MIN
        booksKnown = false
        infested = false
        preservation = 0f
        rawBooks = null
        rawDryness = null
        degraded = false
        stage = ReadingherbariumStage.Empty
        reason = null
        lastMark = ReadingherbariumMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ReadingherbariumStage.Failed) {
            return
        }
        stage = when {
            !booksKnown -> ReadingherbariumStage.Empty
            degraded -> ReadingherbariumStage.Degraded
            else -> ReadingherbariumStage.Ready
        }
    }

    private fun reject(): HerbariumState {
        lastMark = ReadingherbariumMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ReadingherbariumStage.Failed
        lastMark = ReadingherbariumMark.INVALID
    }

    private fun publish(): HerbariumState {
        state = HerbariumState(
            spec = HerbariumSpec(specimenBookCount = books, drynessRatio = dryness),
            preservation = preservation,
            infested = infested,
        )
        return state
    }
}
