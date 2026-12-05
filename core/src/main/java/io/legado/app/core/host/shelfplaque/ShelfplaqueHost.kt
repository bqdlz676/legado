package io.legado.app.core.host.shelfplaque

import io.legado.app.core.host.shelfplaque.PlaqueSpec
import io.legado.app.core.host.shelfplaque.PlaqueState
import io.legado.app.core.host.shelfplaque.ShelfplaqueEvent
import io.legado.app.core.host.shelfplaque.ShelfplaqueMark
import io.legado.app.core.host.shelfplaque.ShelfplaqueStage
import io.legado.app.core.host.shelfplaque.ShelfplaqueStats
import kotlin.math.min

/**
 * 书架铭牌状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，归一 / 去重 / 截断
 * 规则收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 分组名空白整条跳过，计 dropped。
 * - ② bookCount 钳到 [0, 500]，越界计 clamped。
 * - ③ 牌宽 = 64 + min(120, bookCount × 0.8)，结果钳到 [64, 184]。
 * - ④ 分组名超 8 字 overflow=true，牌面只显示前 8 字，计 truncated。
 * - ⑤ 同名分组折叠，保留书数多者，计 deduped。
 * - ⑥ 四态 Ready / Degraded（dropped / clamped / truncated / deduped）/ Empty（无分组）/ Failed。
 */
class ShelfplaqueHost {

    private companion object {
        /** 书数下限（判据②）。 */
        const val BOOK_MIN = 0

        /** 书数上限（判据②）。 */
        const val BOOK_MAX = 500

        /** 牌宽基准 dp（判据③）。 */
        const val WIDTH_BASE = 64f

        /** 书数折算的附加宽度封顶 dp（判据③）。 */
        const val WIDTH_EXTRA_MAX = 120f

        /** 每本书折算的附加宽度 dp（判据③）。 */
        const val WIDTH_PER_BOOK = 0.8f

        /** 牌宽下限 dp（判据③）。 */
        const val WIDTH_MIN = 64f

        /** 牌宽上限 dp（判据③）。 */
        const val WIDTH_MAX = 184f

        /** 牌面保留字数上限（判据④）。 */
        const val NAME_MAX_CHARS = 8
    }

    /** 当前铭牌快照（不可变，外部只读）；无分组时为空白占位。 */
    var state: PlaqueState = PlaqueState(PlaqueSpec(group = "", bookCount = 0), plateWidthDp = WIDTH_MIN, overflow = false)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfplaqueStage = ShelfplaqueStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfplaqueMark = ShelfplaqueMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfplaqueStats = ShelfplaqueStats.Empty
        private set

    /** 当前存活的铭牌序列（归一、去重、截断之后）。 */
    private var entries: List<PlaqueState> = emptyList()

    /** 降级置位：发生过 dropped / clamped / truncated / deduped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfplaqueEvent): PlaqueState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfplaqueEvent.DataReady -> onDataReady(event.groups)
            is ShelfplaqueEvent.Reset -> onReset()
        }
    }

    private fun onDataReady(raw: List<PlaqueSpec>): PlaqueState {
        if (stage == ShelfplaqueStage.Failed) {
            return reject()
        }
        var dropped = 0
        var clamped = 0
        var truncated = 0
        var deduped = 0
        val folded = LinkedHashMap<String, PlaqueSpec>()
        for (entry in raw) {
            // 判据①：空白分组整条跳过。
            if (entry.group.isBlank()) {
                dropped += 1
                continue
            }
            // 判据②：书数双向钳制。
            val rawCount = entry.bookCount
            val count = rawCount.coerceIn(BOOK_MIN, BOOK_MAX)
            if (count != rawCount) {
                clamped += 1
            }
            // 判据⑤：同名折叠，保留书数多者。
            val existing = folded[entry.group]
            if (existing != null) {
                deduped += 1
                if (count > existing.bookCount) {
                    folded[entry.group] = entry.copy(bookCount = count)
                }
            } else {
                folded[entry.group] = entry.copy(bookCount = count)
            }
        }

        val built = ArrayList<PlaqueState>(folded.size)
        for ((name, kept) in folded) {
            // 判据④：超 8 字记溢出，牌面只留前 8 字。
            val overflow = name.length > NAME_MAX_CHARS
            if (overflow) {
                truncated += 1
            }
            val rawWidth = WIDTH_BASE + min(WIDTH_EXTRA_MAX, kept.bookCount.toFloat() * WIDTH_PER_BOOK)
            val width = rawWidth.coerceIn(WIDTH_MIN, WIDTH_MAX)
            val displayName = if (overflow) name.take(NAME_MAX_CHARS) else name
            built.add(PlaqueState(PlaqueSpec(group = displayName, bookCount = kept.bookCount), plateWidthDp = width, overflow = overflow))
        }
        entries = built.toList()

        if (dropped > 0) {
            stats = stats.copy(droppedCount = stats.droppedCount + dropped)
        }
        if (clamped > 0) {
            stats = stats.copy(clampedCount = stats.clampedCount + clamped)
        }
        if (truncated > 0) {
            stats = stats.copy(truncatedCount = stats.truncatedCount + truncated)
        }
        if (deduped > 0) {
            stats = stats.copy(dedupedCount = stats.dedupedCount + deduped)
        }
        if (dropped + clamped + truncated + deduped > 0) {
            degraded = true
        }

        lastMark = when {
            truncated > 0 -> ShelfplaqueMark.TRUNCATED
            deduped > 0 -> ShelfplaqueMark.DEDUPED
            clamped > 0 -> ShelfplaqueMark.CLAMPED
            dropped > 0 -> ShelfplaqueMark.DROPPED
            else -> ShelfplaqueMark.PLAIN
        }
        if (entries.isNotEmpty()) {
            stats = stats.copy(successCount = stats.successCount + 1)
        }
        refreshStage()
        return publish()
    }

    private fun onReset(): PlaqueState {
        entries = emptyList()
        degraded = false
        stage = ShelfplaqueStage.Empty
        reason = null
        lastMark = ShelfplaqueMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfplaqueStage.Failed) {
            return
        }
        stage = when {
            entries.isEmpty() -> ShelfplaqueStage.Empty
            degraded -> ShelfplaqueStage.Degraded
            else -> ShelfplaqueStage.Ready
        }
    }

    private fun reject(): PlaqueState {
        lastMark = ShelfplaqueMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun publish(): PlaqueState {
        state = entries.firstOrNull()
            ?: PlaqueState(PlaqueSpec(group = "", bookCount = 0), plateWidthDp = WIDTH_MIN, overflow = false)
        return state
    }
}
