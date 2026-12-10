package io.legado.app.core.host.readingatrium5

import kotlin.math.floor

/**
 * 中庭柱网宿主：纯 JVM 纯函数式状态机。
 * 为什么无时钟无随机：状态迁移完全由事件序列决定，确定性可复算；
 * 不依赖 android、java.io、反射、线程与协程。
 */
class ColumnHost {

    private var model: ColumnModel = ColumnModel()
    private var stats: ColumnStats = ColumnStats()

    /** 对外只读快照；键序与 Model 字段声明顺序一致，scorePermille 收尾。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "columns" to model.columns,
        "span" to model.span,
        "hall" to if (model.hall) 1 else 0,
        "airy" to if (model.airy) 1 else 0,
        "scorePermille" to scorePermille(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "rejectedCount" to stats.rejectedCount,
        "clampedCount" to stats.clampedCount,
        "hallCount" to stats.hallCount,
        "airyCount" to stats.airyCount,
        "idempotentCount" to stats.idempotentCount,
        "successCount" to stats.successCount,
    )

    /** 综合柱网分：柱列占 0.7，开间占 0.3（不受 latch 影响）。 */
    fun score(): Double = 0.7 * (model.columns / 20.0) + 0.3 * (model.span / 12.0)

    /** 当前不可变状态。 */
    fun state(): ColumnModel = model

    /** 投递一个事件；eventTotal 先记，拒绝路径只再加 rejectedCount。 */
    fun dispatch(event: ColumnEvent) {
        stats.eventTotal++
        when (event) {
            is ColumnEvent.Plan -> onPlan(event.columns, event.span)
            is ColumnEvent.Raise -> onRaise(event.delta)
            is ColumnEvent.Widen -> onWiden(event.delta)
            ColumnEvent.Reset -> onReset()
        }
    }

    private fun onPlan(rawColumns: Int, rawSpan: Int) {
        // 任一为负即拒绝，状态与其余计数不变。
        if (rawColumns < 0 || rawSpan < 0) {
            stats.rejectedCount++
            return
        }
        val newColumns = rawColumns.coerceIn(COLUMNS_MIN, COLUMNS_MAX)
        val newSpan = rawSpan.coerceIn(SPAN_MIN, SPAN_MAX)
        val clamped = newColumns != rawColumns || newSpan != rawSpan
        // 守卫口径：columns/span 本次都被改写；hall 走 latch 保留旧真，airy 本次重算可回落。
        val columnsSet = true
        val spanSet = true
        val hall = model.hall || newColumns >= HALL_FLAG
        val airy = newSpan >= AIRY_FLAG
        commit(ColumnModel(newColumns, newSpan, hall, airy), clamped, columnsSet, spanSet)
    }

    private fun onRaise(delta: Int) {
        val rawColumns = model.columns + delta
        val newColumns = rawColumns.coerceIn(COLUMNS_MIN, COLUMNS_MAX)
        val clamped = newColumns != rawColumns
        // span 本次未改写，airy 必须保留旧值；columns 改写后 hall 走 latch 跃迁。
        val columnsSet = true
        val spanSet = false
        val hall = model.hall || newColumns >= HALL_FLAG
        val airy = model.airy
        commit(ColumnModel(newColumns, model.span, hall, airy), clamped, columnsSet, spanSet)
    }

    private fun onWiden(delta: Int) {
        val rawSpan = model.span + delta
        val newSpan = rawSpan.coerceIn(SPAN_MIN, SPAN_MAX)
        val clamped = newSpan != rawSpan
        // columns 本次未改写，hall 必须保留 latch 旧值；span 改写后 airy 本次重算。
        val columnsSet = false
        val spanSet = true
        val hall = model.hall
        val airy = newSpan >= AIRY_FLAG
        commit(ColumnModel(model.columns, newSpan, hall, airy), clamped, columnsSet, spanSet)
    }

    private fun onReset() {
        commit(ColumnModel(), false, false, false)
    }

    private fun commit(next: ColumnModel, clamped: Boolean, columnsSet: Boolean, spanSet: Boolean) {
        val unchanged = next == model
        if (unchanged && !clamped) {
            stats.idempotentCount++
            return
        }
        stats.successCount++
        if (clamped) {
            stats.clampedCount++
        }
        // hallCount 只计 latch 从 false 跃迁到 true 的那一次；保留旧真不再重复计。
        if (columnsSet && next.hall && !model.hall) {
            stats.hallCount++
        }
        if (spanSet && next.airy) {
            stats.airyCount++
        }
        model = next
    }

    private fun scorePermille(): Int = floor(score() * 10000.0 + 0.5).toInt()

    companion object {
        /** 空基线宿主。 */
        val Empty = ColumnHost()

        // 为什么放在 companion：const 只允许顶层/命名对象/companion，类体实例属性不能加 const；
        // 这些是编译期边界常量，不随实例变化，收敛到 companion 既合法又不重复建字段。
        /** 柱列数区间下界。 */
        private const val COLUMNS_MIN: Int = 0
        /** 柱列数区间上界。 */
        private const val COLUMNS_MAX: Int = 20
        /** 开间跨度区间下界。 */
        private const val SPAN_MIN: Int = 0
        /** 开间跨度区间上界。 */
        private const val SPAN_MAX: Int = 12
        /** 通高厅堂判定线：columns >= 15 置 hall（latch）。 */
        private const val HALL_FLAG: Int = 15
        /** 通透判定线：span >= 9 置 airy。 */
        private const val AIRY_FLAG: Int = 9
    }
}
