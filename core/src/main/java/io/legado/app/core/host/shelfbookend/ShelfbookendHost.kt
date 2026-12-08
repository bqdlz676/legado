package io.legado.app.core.host.shelfbookend

import io.legado.app.core.host.shelfbookend.BookendSpec
import io.legado.app.core.host.shelfbookend.BookendState
import io.legado.app.core.host.shelfbookend.ShelfbookendEvent
import io.legado.app.core.host.shelfbookend.ShelfbookendMark
import io.legado.app.core.host.shelfbookend.ShelfbookendStage
import io.legado.app.core.host.shelfbookend.ShelfbookendStats

/**
 * 书挡状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，钳厚与落挡规则
 * 收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 书厚序列为空不放书挡，计 rejected，落 Empty。
 * - ② 每本书厚钳到 [3, 60] mm，越界计 clamped。
 * - ③ 段内累计厚度越过 300mm 时在该处落一个书挡，计 placed；落挡后段累计从本书重新起算。
 * - ④ tilt = 0.02 × (1 − position/300)，position 为落挡前一段累计厚度，钳到 [0, 0.02]。
 * - ⑤ 书挡最多 4 个，超出只保留末端 4 个，计 trimmed。
 * - ⑥ 四态 Ready / Degraded（有 clamped / trimmed）/ Empty（无书）/ Failed。
 */
class ShelfbookendHost {

    private companion object {
        /** 书厚下限 mm（判据②）。 */
        const val THICK_MIN = 3f

        /** 书厚上限 mm（判据②）。 */
        const val THICK_MAX = 60f

        /** 单段累计厚度上限 mm（判据③④）。 */
        const val MAX_TOTAL = 300f

        /** 倾角上限（判据④）。 */
        const val TILT_MAX = 0.02f

        /** 倾角下限（判据④）。 */
        const val TILT_MIN = 0f

        /** 书挡数量上限（判据⑤）。 */
        const val MAX_BOOKENDS = 4
    }

    /** 当前书挡快照（不可变，外部只读）。 */
    var state: BookendState = BookendState(specs = emptyList(), totalThickness = 0f)
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfbookendStage = ShelfbookendStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfbookendMark = ShelfbookendMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfbookendStats = ShelfbookendStats.Empty
        private set

    /** 当前归一书挡序列。 */
    private var specs: List<BookendSpec> = emptyList()

    /** 钳厚之后的全书累计厚度。 */
    private var totalThickness: Float = 0f

    /** 当前在册书本数；0 即 Empty，与是否落挡无关。 */
    private var bookCount: Int = 0

    /** 降级置位：发生过 clamped / trimmed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfbookendEvent): BookendState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfbookendEvent.DataReady -> onDataReady(event.thicknessList)
            is ShelfbookendEvent.Reset -> onReset()
        }
    }

    private fun onDataReady(rawList: List<Float>): BookendState {
        if (stage == ShelfbookendStage.Failed) {
            return reject()
        }
        for (raw in rawList) {
            if (raw.isNaN() || raw.isInfinite()) {
                fail("书厚含非有限浮点值：$raw")
                return state
            }
        }
        if (rawList.isEmpty()) {
            specs = emptyList()
            totalThickness = 0f
            bookCount = 0
            lastMark = ShelfbookendMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            refreshStage()
            return publish()
        }

        var clamped = 0
        var acc = 0f
        var total = 0f
        val placed = mutableListOf<BookendSpec>()
        rawList.forEachIndexed { index, rawT ->
            val t = rawT.coerceIn(THICK_MIN, THICK_MAX)
            if (rawT < THICK_MIN || rawT > THICK_MAX) {
                clamped += 1
            }
            // 总厚按钳后值累计；落挡段累计按原始厚度（判据③④），二者口径分离。
            total += t
            val positionBefore = acc
            acc += rawT
            if (acc > MAX_TOTAL) {
                val rawTilt = TILT_MAX * (1f - positionBefore / MAX_TOTAL)
                val tilt = rawTilt.coerceIn(TILT_MIN, TILT_MAX)
                placed.add(BookendSpec(afterBook = index, tilt = tilt))
                acc = rawT
            }
        }

        val trimmed = if (placed.size > MAX_BOOKENDS) {
            placed.size - MAX_BOOKENDS
        } else {
            0
        }
        specs = if (trimmed > 0) {
            placed.takeLast(MAX_BOOKENDS)
        } else {
            placed.toList()
        }
        totalThickness = total
        bookCount = rawList.size

        if (clamped > 0) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + clamped)
        }
        if (placed.isNotEmpty()) {
            stats = stats.copy(placedCount = stats.placedCount + placed.size)
        }
        if (trimmed > 0) {
            degraded = true
            stats = stats.copy(trimmedCount = stats.trimmedCount + trimmed)
        }
        lastMark = when {
            trimmed > 0 -> ShelfbookendMark.TRIMMED
            placed.isNotEmpty() -> ShelfbookendMark.PLACED
            clamped > 0 -> ShelfbookendMark.CLAMPED
            else -> ShelfbookendMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): BookendState {
        specs = emptyList()
        totalThickness = 0f
        bookCount = 0
        degraded = false
        stage = ShelfbookendStage.Empty
        reason = null
        lastMark = ShelfbookendMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfbookendStage.Failed) {
            return
        }
        stage = when {
            bookCount == 0 -> ShelfbookendStage.Empty
            degraded -> ShelfbookendStage.Degraded
            else -> ShelfbookendStage.Ready
        }
    }

    private fun reject(): BookendState {
        lastMark = ShelfbookendMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfbookendStage.Failed
        lastMark = ShelfbookendMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun publish(): BookendState {
        state = BookendState(specs = specs, totalThickness = totalThickness)
        return state
    }
}
