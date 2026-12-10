package io.legado.app.core.host.bookseal

import io.legado.app.core.host.bookseal.BooksealEvent
import io.legado.app.core.host.bookseal.BooksealRole
import io.legado.app.core.host.bookseal.BooksealStage
import io.legado.app.core.host.bookseal.BooksealState
import io.legado.app.core.host.bookseal.BooksealStats
import io.legado.app.core.host.bookseal.SealImpression

/**
 * 藏书印状态机迁移器（纯 JVM，可单测）。
 * 为什么这样做：事件进、快照出，印面归一与落印规则收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型，非有限浮点输入进 Failed，快照内不出现 NaN。
 *
 * 迁移要点（对应派单判据）：
 * - ① sizeMm 钳到 [8, 40] mm，越界计 clamped。
 * - ② inkKind 只允许 "朱砂" / "花青" / "墨"，其他回落 "朱砂" 计 invalid。
 * - ③ chipped 由 sizeMm < 12 自动置 true（小印易残），计 chipped。
 * - ④ [BooksealEvent.Stamp] 在未设尺寸时被拒，计 rejected。
 * - ⑤ anchor 由 sizeMm 决定："右下"（≤20）/ "右下偏内"（>20）。
 * - ⑥ 四态 Ready / Degraded（clamped / invalid / chipped）/ Empty（未落印）/ Failed。
 */
class BooksealHost {

    private companion object {
        /** 印面尺寸下限 mm（判据①）。 */
        const val SIZE_MIN = 8f

        /** 印面尺寸上限 mm（判据①）。 */
        const val SIZE_MAX = 40f

        /** 小印残缺阈值 mm（判据③）。 */
        const val CHIPPED_BELOW = 12f

        /** 落印位置分界 mm：≤20 落右下，>20 落右下偏内（判据⑤）。 */
        const val ANCHOR_SMALL_MAX = 20f

        /** 兜底泥色（判据②回落值）。 */
        const val DEFAULT_INK = "朱砂"

        /** 合法泥色白名单（判据②）。 */
        val INK_WHITELIST = setOf("朱砂", "花青", "墨")
    }

    /** 当前藏书印快照（不可变，外部只读）。 */
    var state: BooksealState = BooksealState(impression = null, anchor = "右下")
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: BooksealStage = BooksealStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BooksealRole = BooksealRole.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: BooksealStats = BooksealStats.Empty
        private set

    /** 当前印面尺寸；null 表示未设置（判据④）。 */
    private var sizeMm: Float? = null

    /** 当前泥色，默认朱砂。 */
    private var inkKind: String = DEFAULT_INK

    /** 当前残缺标记。 */
    private var chipped: Boolean = false

    /** 是否已落印（判据⑥ Empty 口径）。 */
    private var stamped: Boolean = false

    /** 降级置位：发生过 clamped / invalid / chipped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发；统一收口分派，外部不直接改内部印面，钳制与泥色回落口径只此一处。 */
    fun dispatch(event: BooksealEvent): BooksealState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BooksealEvent.SetSize -> onSetSize(event.mm)
            is BooksealEvent.SetInk -> onSetInk(event.kind)
            is BooksealEvent.Stamp -> onStamp()
            is BooksealEvent.Reset -> onReset()
        }
    }

    private fun onSetSize(mm: Float): BooksealState {
        if (stage == BooksealStage.Failed) {
            return reject()
        }
        // 非有限值进 Failed，不产生 NaN 快照。
        if (mm.isNaN() || mm.isInfinite()) {
            fail("印面尺寸非有限值：$mm")
            return state
        }
        val clamped = mm < SIZE_MIN || mm > SIZE_MAX
        val nextSize = mm.coerceIn(SIZE_MIN, SIZE_MAX)
        // 判据③：小印易残，<12mm 自动置残缺。
        val nextChipped = nextSize < CHIPPED_BELOW
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (nextChipped) {
            degraded = true
            stats = stats.copy(chippedCount = stats.chippedCount + 1)
        }
        sizeMm = nextSize
        chipped = nextChipped
        lastMark = when {
            clamped -> BooksealRole.CLAMPED
            nextChipped -> BooksealRole.CHIPPED
            isLocked(lastMark) -> lastMark
            else -> BooksealRole.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetInk(kind: String): BooksealState {
        if (stage == BooksealStage.Failed) {
            return reject()
        }
        val valid = INK_WHITELIST.contains(kind)
        val normalized = if (valid) kind else DEFAULT_INK
        if (!valid) {
            degraded = true
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BooksealRole.INVALID
        } else if (!isLocked(lastMark)) {
            lastMark = BooksealRole.PLAIN
        }
        inkKind = normalized
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onStamp(): BooksealState {
        if (stage == BooksealStage.Failed) {
            return reject()
        }
        // 判据④：未设尺寸落印被拒。
        if (sizeMm == null) {
            return reject()
        }
        stamped = true
        // 负向标记（钳制 / 非法 / 残缺 / 拒入）由归属事件落账；落印动作只回读快照，不覆写既有标记。
        if (!isLocked(lastMark)) {
            lastMark = BooksealRole.STAMPED
        }
        stats = stats.copy(stampedCount = stats.stampedCount + 1)
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): BooksealState {
        sizeMm = null
        inkKind = DEFAULT_INK
        chipped = false
        stamped = false
        degraded = false
        stage = BooksealStage.Empty
        reason = null
        lastMark = BooksealRole.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == BooksealStage.Failed) {
            return
        }
        stage = when {
            !stamped -> BooksealStage.Empty
            degraded -> BooksealStage.Degraded
            else -> BooksealStage.Ready
        }
    }

    /** 负向 / 专项标记锁定集：非归属维度事件回读快照时不得覆写。 */
    private fun isLocked(role: BooksealRole): Boolean =
        role == BooksealRole.CLAMPED ||
            role == BooksealRole.INVALID ||
            role == BooksealRole.CHIPPED ||
            role == BooksealRole.REJECTED

    private fun reject(): BooksealState {
        lastMark = BooksealRole.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = BooksealStage.Failed
        lastMark = BooksealRole.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    /** 判据⑤：按印面尺寸选落印位置。 */
    private fun anchorFor(size: Float): String =
        if (size <= ANCHOR_SMALL_MAX) "右下" else "右下偏内"

    private fun publish(): BooksealState {
        val current = sizeMm
        val impression = if (current == null) {
            null
        } else {
            SealImpression(sizeMm = current, inkKind = inkKind, chipped = chipped)
        }
        val anchor = if (current == null) "右下" else anchorFor(current)
        state = BooksealState(impression = impression, anchor = anchor)
        return state
    }
}
