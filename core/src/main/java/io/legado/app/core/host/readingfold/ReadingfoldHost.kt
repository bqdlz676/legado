package io.legado.app.core.host.readingfold

import io.legado.app.core.host.readingfold.FoldSpec
import io.legado.app.core.host.readingfold.FoldState
import io.legado.app.core.host.readingfold.ReadingfoldEvent
import io.legado.app.core.host.readingfold.ReadingfoldMark
import io.legado.app.core.host.readingfold.ReadingfoldStage
import io.legado.app.core.host.readingfold.ReadingfoldStats

/**
 * 折页阅读状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - ① folds 钳到 [1, 4]，越界计 clamped。
 * - ② linesPerFold = 总行数 / folds 向上取整；总行数 ≤0 两栏均 0 计 rejected。
 * - ③ leftLines + rightLines 恒等于采用的总行数。
 * - ④ Flip 交换左右两栏，计 flipped。
 * - ⑤ 总行数变化时两栏按比例重算，计 remapped。
 * - ⑥ 四态 Ready / Degraded(clamped/remapped) / Empty(未设总行数) / Failed。
 *
 * Host 不取系统时钟、不碰平台类型；行数与折位均为整数运算，不出现浮点误差。
 */
class ReadingfoldHost {

    private companion object {
        /** 折位数下限（判据①）。 */
        const val FOLDS_MIN = 1

        /** 折位数上限（判据①）。 */
        const val FOLDS_MAX = 4

        /** 初始折位数。 */
        const val DEFAULT_FOLDS = 1
    }

    /** 当前折页快照（不可变，外部只读）。 */
    var state: FoldState = FoldState(
        spec = FoldSpec(folds = DEFAULT_FOLDS, linesPerFold = 0),
        leftLines = 0,
        rightLines = 0,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingfoldStage = ReadingfoldStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingfoldMark = ReadingfoldMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingfoldStats = ReadingfoldStats.Empty
        private set

    /** 当前折位数。 */
    private var folds: Int = DEFAULT_FOLDS

    /** 当前总行数；null 表示尚未设置（Empty 态）。 */
    private var totalLines: Int? = null

    /** 左栏行数。 */
    private var leftLines: Int = 0

    /** 右栏行数。 */
    private var rightLines: Int = 0

    /** 每折行数（向上取整）。 */
    private var linesPerFold: Int = 0

    /** 降级置位：发生过 clamped / remapped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingfoldEvent): FoldState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingfoldEvent.SetFolds -> onSetFolds(event.folds)
            is ReadingfoldEvent.SetLines -> onSetLines(event.total)
            is ReadingfoldEvent.Flip -> onFlip()
            is ReadingfoldEvent.Reset -> onReset()
        }
    }

    private fun onSetFolds(rawFolds: Int): FoldState {
        if (stage == ReadingfoldStage.Failed) {
            return reject()
        }
        // 判据①：折位数双向钳制到 [1, 4]。
        val clamped = rawFolds < FOLDS_MIN || rawFolds > FOLDS_MAX
        folds = rawFolds.coerceIn(FOLDS_MIN, FOLDS_MAX)
        recompute()
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ReadingfoldMark.CLAMPED
        } else {
            lastMark = ReadingfoldMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetLines(total: Int): FoldState {
        if (stage == ReadingfoldStage.Failed) {
            return reject()
        }
        // 判据②：总行数非正，两栏归零，事件挡回。
        if (total <= 0) {
            totalLines = null
            recompute()
            lastMark = ReadingfoldMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            refreshStage()
            return publish()
        }
        // 判据⑤：与已采用总行数不同才记一次重映射；相同值幂等不改账。
        val remapped = totalLines != null && totalLines != total
        totalLines = total
        recompute()
        if (remapped) {
            degraded = true
            stats = stats.copy(remappedCount = stats.remappedCount + 1)
            lastMark = ReadingfoldMark.REMAPPED
        } else {
            lastMark = ReadingfoldMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onFlip(): FoldState {
        if (stage == ReadingfoldStage.Failed) {
            return reject()
        }
        // 判据④：左右两栏行数整体交换。
        val swap = leftLines
        leftLines = rightLines
        rightLines = swap
        stats = stats.copy(flippedCount = stats.flippedCount + 1)
        lastMark = ReadingfoldMark.FLIPPED
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): FoldState {
        folds = DEFAULT_FOLDS
        totalLines = null
        leftLines = 0
        rightLines = 0
        linesPerFold = 0
        degraded = false
        stage = ReadingfoldStage.Empty
        reason = null
        lastMark = ReadingfoldMark.PLAIN
        return publish()
    }

    /** 按当前折位与总行数重算：每折行数向上取整，两栏对半切，和恒等于总行数（判据③）。 */
    private fun recompute() {
        val total = totalLines
        if (total == null || total <= 0) {
            linesPerFold = 0
            leftLines = 0
            rightLines = 0
            return
        }
        linesPerFold = (total + folds - 1) / folds
        leftLines = (total + 1) / 2
        rightLines = total - leftLines
    }

    private fun refreshStage() {
        if (stage == ReadingfoldStage.Failed) {
            return
        }
        stage = when {
            totalLines == null -> ReadingfoldStage.Empty
            degraded -> ReadingfoldStage.Degraded
            else -> ReadingfoldStage.Ready
        }
    }

    private fun reject(): FoldState {
        lastMark = ReadingfoldMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ReadingfoldStage.Failed
        lastMark = ReadingfoldMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun publish(): FoldState {
        state = FoldState(
            spec = FoldSpec(folds = folds, linesPerFold = linesPerFold),
            leftLines = leftLines,
            rightLines = rightLines,
        )
        return state
    }
}
