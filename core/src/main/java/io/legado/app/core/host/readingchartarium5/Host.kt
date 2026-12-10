package io.legado.app.core.host.readingchartarium5

import kotlin.math.floor

/**
 * 图表厅宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * packed 为 latch：sheets>=30 一旦置真不回落；dense 为乘积 sheets*margin>=300，
 * 可随字段回落，守卫 sheetsSet || marginSet。回读用新值与未改写字段的当前值。
 * score 只由两个数值决定。
 */
class SheetDensityHost {

    private var model: SheetDensityModel = SheetDensityModel()
    private val stats: SheetDensityStats = SheetDensityStats()

    /** 对外只读快照；键序与 Model 字段声明顺序一致，scorePermille 收尾。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "sheets" to model.sheets,
        "margin" to model.margin,
        "packed" to if (model.packed) 1 else 0,
        "dense" to if (model.dense) 1 else 0,
        "scorePermille" to scorePermille(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "rejectedCount" to stats.rejectedCount,
        "clampedCount" to stats.clampedCount,
        "packedCount" to stats.packedCount,
        "denseCount" to stats.denseCount,
        "idempotentCount" to stats.idempotentCount,
        "successCount" to stats.successCount,
    )

    /** 综合密排分：图版 0.5，边距 0.5。 */
    fun score(): Double =
        0.5 * (model.sheets / 40.0) + 0.5 * (model.margin / 12.0)

    /** 当前不可变状态。 */
    fun state(): SheetDensityModel = model

    /** 投递一个事件；eventTotal 先记，拒绝路径只再加 rejectedCount。 */
    fun dispatch(event: SheetDensityEvent) {
        stats.eventTotal++
        when (event) {
            is SheetDensityEvent.Stock -> onStock(event.sheets, event.margin)
            is SheetDensityEvent.Add -> onAdd(event.delta)
            is SheetDensityEvent.Inset -> onInset(event.delta)
            SheetDensityEvent.Reset -> onReset()
        }
    }

    private fun onStock(rawSheets: Int, rawMargin: Int) {
        if (rawSheets < 0 || rawMargin < 0) {
            stats.rejectedCount++
            return
        }
        val newSheets = rawSheets.coerceIn(SHEETS_MIN, SHEETS_MAX)
        val newMargin = rawMargin.coerceIn(MARGIN_MIN, MARGIN_MAX)
        val clamped = newSheets != rawSheets || newMargin != rawMargin
        // latch：保留旧 packed，达到阈值才置真；dense 按新值乘积回读。
        val packed = model.packed || newSheets >= PACKED_THRESHOLD
        val dense = newSheets * newMargin >= DENSE_THRESHOLD
        commit(
            SheetDensityModel(newSheets, newMargin, packed, dense),
            clamped,
            sheetsSet = true,
            marginSet = true,
        )
    }

    private fun onAdd(delta: Int) {
        val rawSheets = model.sheets + delta
        val newSheets = rawSheets.coerceIn(SHEETS_MIN, SHEETS_MAX)
        val clamped = newSheets != rawSheets
        // 守卫：sheets 改写即回读 dense；margin 未改写，沿用当前 margin 参与乘积。
        val packed = model.packed || newSheets >= PACKED_THRESHOLD
        val dense = newSheets * model.margin >= DENSE_THRESHOLD
        commit(
            SheetDensityModel(newSheets, model.margin, packed, dense),
            clamped,
            sheetsSet = true,
            marginSet = false,
        )
    }

    private fun onInset(delta: Int) {
        val rawMargin = model.margin + delta
        val newMargin = rawMargin.coerceIn(MARGIN_MIN, MARGIN_MAX)
        val clamped = newMargin != rawMargin
        // 守卫：margin 改写即回读 dense；sheets 未改写，沿用当前 sheets 参与乘积。
        val dense = model.sheets * newMargin >= DENSE_THRESHOLD
        commit(
            SheetDensityModel(model.sheets, newMargin, model.packed, dense),
            clamped,
            sheetsSet = false,
            marginSet = true,
        )
    }

    private fun onReset() {
        commit(SheetDensityModel(), clamped = false, sheetsSet = false, marginSet = false)
    }

    private fun commit(
        next: SheetDensityModel,
        clamped: Boolean,
        sheetsSet: Boolean,
        marginSet: Boolean,
    ) {
        val unchanged = next == model
        if (unchanged && !clamped) {
            stats.idempotentCount++
            return
        }
        stats.successCount++
        if (clamped) {
            stats.clampedCount++
        }
        // packed 只在 latch 由假置真那一次计数；保持为真不重复计。
        if (next.packed && !model.packed) {
            stats.packedCount++
        }
        if ((sheetsSet || marginSet) && next.dense) {
            stats.denseCount++
        }
        model = next
    }

    private fun scorePermille(): Int = floor(score() * 10000.0 + 0.5).toInt()

    companion object {
        /** 空基线宿主。 */
        val Empty = SheetDensityHost()

        // 为什么放在 companion：const 只允许顶层/命名对象/companion，类体实例属性不能加 const；
        // 这些是编译期边界常量，不随实例变化，收敛到 companion 既合法又不重复建字段。
        /** 图版读数区间下界。 */
        private const val SHEETS_MIN: Int = 0
        /** 图版读数区间上界。 */
        private const val SHEETS_MAX: Int = 40
        /** 边距读数区间下界。 */
        private const val MARGIN_MIN: Int = 0
        /** 边距读数区间上界。 */
        private const val MARGIN_MAX: Int = 12
        /** 满版判定线：sheets >= 30 置 packed（latch）。 */
        private const val PACKED_THRESHOLD: Int = 30
        /** 密排判定线：sheets * margin >= 300 置 dense（乘积，可回落）。 */
        private const val DENSE_THRESHOLD: Int = 300
    }
}
