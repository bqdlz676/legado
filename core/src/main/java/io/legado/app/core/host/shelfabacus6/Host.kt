package io.legado.app.core.host.shelfabacus6

import kotlin.math.floor

/**
 * 算板珠列布局宿主：纯 JVM 纯函数式状态机。
 * 为什么无时钟无随机：状态迁移完全由事件序列决定，确定性可复算；
 * 不依赖 android、java.io、反射、线程与协程。
 */
class BeadHost {

    private var model: BeadModel = BeadModel()
    private val stats: BeadStats = BeadStats()

    /** 对外只读快照；键序与 Model 字段声明顺序一致，scorePermille 收尾。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "row" to model.row,
        "cols" to model.cols,
        "dense" to if (model.dense) 1 else 0,
        "tall" to if (model.tall) 1 else 0,
        "scorePermille" to scorePermille(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "rejectedCount" to stats.rejectedCount,
        "clampedCount" to stats.clampedCount,
        "denseCount" to stats.denseCount,
        "tallCount" to stats.tallCount,
        "idempotentCount" to stats.idempotentCount,
        "successCount" to stats.successCount,
    )

    /** 综合布局分：行权重 0.3，列权重 0.7。 */
    fun score(): Double = 0.3 * (model.row / 9.0) + 0.7 * (model.cols / 24.0)

    /** 当前不可变状态。 */
    fun state(): BeadModel = model

    /** 投递一个事件；eventTotal 先记，拒绝路径只再加 rejectedCount。 */
    fun dispatch(event: BeadEvent) {
        stats.eventTotal++
        when (event) {
            is BeadEvent.Arrange -> onArrange(event.row, event.cols)
            is BeadEvent.Push -> onPush(event.rightDelta)
            is BeadEvent.Pull -> onPull(event.leftDelta)
            BeadEvent.Reset -> onReset()
        }
    }

    private fun onArrange(rawRow: Int, rawCols: Int) {
        if (rawRow < 0 || rawCols < 0) {
            stats.rejectedCount++
            return
        }
        val newRow = rawRow.coerceIn(0, 9)
        val newCols = rawCols.coerceIn(0, 24)
        val clamped = newRow != rawRow || newCols != rawCols
        // 守卫口径：row / cols 本次都被改写，才各自回读对应 flag；未改写字段保留旧值。
        val rowSet = true
        val colsSet = true
        val tall = if (rowSet) newRow >= ROW_TALL_MIN else model.tall
        val dense = if (colsSet) newCols >= COL_DENSE_MIN else model.dense
        commit(BeadModel(newRow, newCols, dense, tall), clamped, tallSet = rowSet, denseSet = colsSet)
    }

    private fun onPush(delta: Int) {
        if (delta < 0) {
            stats.rejectedCount++
            return
        }
        if (delta == 0) {
            commit(model, false, tallSet = false, denseSet = false)
            return
        }
        val rawCols = model.cols + delta
        val newCols = rawCols.coerceIn(0, 24)
        val clamped = newCols != rawCols
        // row 本次未改写，tall 必须保留旧值；cols 改写后才回读 dense。
        val rowSet = false
        val colsSet = true
        val tall = model.tall
        val dense = if (colsSet) newCols >= COL_DENSE_MIN else model.dense
        commit(BeadModel(model.row, newCols, dense, tall), clamped, tallSet = rowSet, denseSet = colsSet)
    }

    private fun onPull(delta: Int) {
        if (delta < 0) {
            stats.rejectedCount++
            return
        }
        if (delta == 0) {
            commit(model, false, tallSet = false, denseSet = false)
            return
        }
        val rawCols = model.cols - delta
        val newCols = rawCols.coerceIn(0, 24)
        val clamped = newCols != rawCols
        // 同 Push：row 未改写，tall 保留旧值；cols 改写后才回读 dense。
        val rowSet = false
        val colsSet = true
        val tall = model.tall
        val dense = if (colsSet) newCols >= COL_DENSE_MIN else model.dense
        commit(BeadModel(model.row, newCols, dense, tall), clamped, tallSet = rowSet, denseSet = colsSet)
    }

    private fun onReset() {
        commit(BeadModel(0, 0, false, false), false, tallSet = false, denseSet = false)
    }

    private fun commit(next: BeadModel, clamped: Boolean, tallSet: Boolean, denseSet: Boolean) {
        val unchanged = next == model
        if (unchanged && !clamped) {
            stats.idempotentCount++
            return
        }
        stats.successCount++
        if (clamped) {
            stats.clampedCount++
        }
        if (denseSet && next.dense) {
            stats.denseCount++
        }
        if (tallSet && next.tall) {
            stats.tallCount++
        }
        model = next
    }

    private fun scorePermille(): Int = floor(score() * 10000.0 + 0.5).toInt()

    companion object {
        /** 高行门槛：行号达到此值记 tall。 */
        const val ROW_TALL_MIN = 7

        /** 密列门槛：列数达到此值记 dense。 */
        const val COL_DENSE_MIN = 18

        /** 空基线宿主。 */
        val Empty = BeadHost()
    }
}
