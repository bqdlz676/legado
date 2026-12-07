package io.legado.app.core.host.readingchartarium3

import kotlin.math.floor

/**
 * 图表厅宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * latch 口径：packed 一旦为 true，后续任何事件都保持 true，仅 Reset 清零；
 * wideMargin 不 latch，随边距档可真可假。score 只由数值决定，不受 latch 影响。
 */
class SheetHost {

    private var model: SheetModel = SheetModel()
    private val stats: SheetStats = SheetStats()

    /** 对外只读快照；键序与 Model 字段声明顺序一致，scorePermille 收尾。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "sheet" to model.sheet,
        "margin" to model.margin,
        "packed" to if (model.packed) 1 else 0,
        "wideMargin" to if (model.wideMargin) 1 else 0,
        "scorePermille" to scorePermille(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "rejectedCount" to stats.rejectedCount,
        "clampedCount" to stats.clampedCount,
        "packedCount" to stats.packedCount,
        "wideMarginCount" to stats.wideMarginCount,
        "idempotentCount" to stats.idempotentCount,
        "successCount" to stats.successCount,
    )

    /** 综合厅型分：图板权重 0.65，边距权重 0.35。 */
    fun score(): Double = 0.65 * (model.sheet / 48.0) + 0.35 * (model.margin / 16.0)

    /** 当前不可变状态。 */
    fun state(): SheetModel = model

    /** 投递一个事件；eventTotal 先记，拒绝路径只再加 rejectedCount。 */
    fun dispatch(event: SheetEvent) {
        stats.eventTotal++
        when (event) {
            is SheetEvent.Stock -> onStock(event.sheet, event.margin)
            is SheetEvent.Add -> onAdd(event.delta)
            is SheetEvent.Inset -> onInset(event.delta)
            SheetEvent.Reset -> onReset()
        }
    }

    private fun onStock(rawSheet: Int, rawMargin: Int) {
        if (rawSheet < 0 || rawMargin < 0) {
            stats.rejectedCount++
            return
        }
        val newSheet = rawSheet.coerceIn(0, 48)
        val newMargin = rawMargin.coerceIn(0, 16)
        val clamped = newSheet != rawSheet || newMargin != rawMargin
        // 守卫口径：sheet/margin 本次都被改写，才回读对应派生判定。
        // latch：旧 packed 为真则保持真；否则取本次 sheet 派生值。
        val packed = model.packed || newSheet >= 40
        val wideMargin = newMargin >= 12
        commit(SheetModel(newSheet, newMargin, packed, wideMargin), clamped)
    }

    private fun onAdd(delta: Int) {
        val rawSheet = model.sheet + delta
        val newSheet = rawSheet.coerceIn(0, 48)
        val clamped = newSheet != rawSheet
        // 守卫：sheet 本次改写才参与 packed 派生；margin 未改写，wideMargin 保留旧值。
        val packed = model.packed || newSheet >= 40
        val wideMargin = model.wideMargin
        commit(SheetModel(newSheet, model.margin, packed, wideMargin), clamped)
    }

    private fun onInset(delta: Int) {
        val rawMargin = model.margin + delta
        val newMargin = rawMargin.coerceIn(0, 16)
        val clamped = newMargin != rawMargin
        // 守卫：margin 本次改写才回读 wideMargin；sheet 未改写，packed 走 latch 保留。
        val packed = model.packed
        val wideMargin = newMargin >= 12
        commit(SheetModel(model.sheet, newMargin, packed, wideMargin), clamped)
    }

    private fun onReset() {
        commit(SheetModel(0, 0, false, false), false)
    }

    private fun commit(next: SheetModel, clamped: Boolean) {
        val unchanged = next == model
        if (unchanged && !clamped) {
            stats.idempotentCount++
            return
        }
        stats.successCount++
        if (clamped) {
            stats.clampedCount++
        }
        // packedCount 只记 latch 由 false 转 true 的那一事件；后续保持真不再重复计。
        if (next.packed && !model.packed) {
            stats.packedCount++
        }
        if (next.wideMargin) {
            stats.wideMarginCount++
        }
        model = next
    }

    private fun scorePermille(): Int = floor(score() * 10000.0 + 0.5).toInt()

    companion object {
        /** 空基线宿主。 */
        val Empty = SheetHost()
    }
}
