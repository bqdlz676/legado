package io.legado.app.core.host.readingchartarium4

import kotlin.math.floor

/**
 * 图表厅宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * latch 口径：packed 一旦为 true，后续任何事件都保持 true，仅 Reset 清零；
 * wideMargin 与 sealed 不 latch，随对应档位可真可假。score 只由数值决定，不受 latch 影响。
 */
class SheetSealHost {

    private var model: SheetSealModel = SheetSealModel()
    private val stats: SheetSealStats = SheetSealStats()

    /** 对外只读快照；键序与 Model 字段声明顺序一致，scorePermille 收尾。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "sheets" to model.sheets,
        "margin" to model.margin,
        "seal" to model.seal,
        "packed" to if (model.packed) 1 else 0,
        "wideMargin" to if (model.wideMargin) 1 else 0,
        "sealed" to if (model.sealed) 1 else 0,
        "scorePermille" to scorePermille(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "rejectedCount" to stats.rejectedCount,
        "clampedCount" to stats.clampedCount,
        "packedCount" to stats.packedCount,
        "wideMarginCount" to stats.wideMarginCount,
        "sealedCount" to stats.sealedCount,
        "idempotentCount" to stats.idempotentCount,
        "successCount" to stats.successCount,
    )

    /** 综合厅型分：册页 0.5，边距 0.3，封印 0.2；不受 latch 影响。 */
    fun score(): Double =
        0.5 * (model.sheets / 42.0) + 0.3 * (model.margin / 14.0) + 0.2 * (model.seal / 6.0)

    /** 当前不可变状态。 */
    fun state(): SheetSealModel = model

    /** 投递一个事件；eventTotal 先记，拒绝路径只再加 rejectedCount。 */
    fun dispatch(event: SheetSealEvent) {
        stats.eventTotal++
        when (event) {
            is SheetSealEvent.Stock -> onStock(event.sheets, event.margin, event.seal)
            is SheetSealEvent.Add -> onAdd(event.delta)
            is SheetSealEvent.Inset -> onInset(event.delta)
            is SheetSealEvent.Press -> onPress(event.delta)
            SheetSealEvent.Reset -> onReset()
        }
    }

    private fun onStock(rawSheets: Int, rawMargin: Int, rawSeal: Int) {
        if (rawSheets < 0 || rawMargin < 0 || rawSeal < 0) {
            stats.rejectedCount++
            return
        }
        val newSheets = rawSheets.coerceIn(SHEETS_MIN, SHEETS_MAX)
        val newMargin = rawMargin.coerceIn(MARGIN_MIN, MARGIN_MAX)
        val newSeal = rawSeal.coerceIn(SEAL_MIN, SEAL_MAX)
        val clamped = newSheets != rawSheets || newMargin != rawMargin || newSeal != rawSeal
        // latch：旧 packed 为真则保持真；否则取本次 sheets 派生值。
        val packed = model.packed || newSheets >= PACKED_FLAG
        val wideMargin = newMargin >= WIDE_MARGIN_FLAG
        val sealed = newSeal >= SEALED_FLAG
        commit(
            SheetSealModel(newSheets, newMargin, newSeal, packed, wideMargin, sealed),
            clamped,
            sheetsSet = true,
            marginSet = true,
            sealSet = true,
        )
    }

    private fun onAdd(delta: Int) {
        val rawSheets = model.sheets + delta
        val newSheets = rawSheets.coerceIn(SHEETS_MIN, SHEETS_MAX)
        val clamped = newSheets != rawSheets
        // 守卫：sheets 改写才参与 packed 派生；margin/seal 未改写，对应 flag 保留旧值。
        val packed = model.packed || newSheets >= PACKED_FLAG
        commit(
            SheetSealModel(newSheets, model.margin, model.seal, packed, model.wideMargin, model.sealed),
            clamped,
            sheetsSet = true,
            marginSet = false,
            sealSet = false,
        )
    }

    private fun onInset(delta: Int) {
        val rawMargin = model.margin + delta
        val newMargin = rawMargin.coerceIn(MARGIN_MIN, MARGIN_MAX)
        val clamped = newMargin != rawMargin
        // 守卫：margin 改写才回读 wideMargin；sheets/seal 未改写，对应 flag 保留旧值。
        val wideMargin = newMargin >= WIDE_MARGIN_FLAG
        commit(
            SheetSealModel(model.sheets, newMargin, model.seal, model.packed, wideMargin, model.sealed),
            clamped,
            sheetsSet = false,
            marginSet = true,
            sealSet = false,
        )
    }

    private fun onPress(delta: Int) {
        val rawSeal = model.seal + delta
        val newSeal = rawSeal.coerceIn(SEAL_MIN, SEAL_MAX)
        val clamped = newSeal != rawSeal
        // 守卫：seal 改写才回读 sealed；sheets/margin 未改写，对应 flag 保留旧值。
        val sealed = newSeal >= SEALED_FLAG
        commit(
            SheetSealModel(model.sheets, model.margin, newSeal, model.packed, model.wideMargin, sealed),
            clamped,
            sheetsSet = false,
            marginSet = false,
            sealSet = true,
        )
    }

    private fun onReset() {
        commit(SheetSealModel(), false, sheetsSet = false, marginSet = false, sealSet = false)
    }

    private fun commit(
        next: SheetSealModel,
        clamped: Boolean,
        sheetsSet: Boolean,
        marginSet: Boolean,
        sealSet: Boolean,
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
        // packedCount 只记 latch 由 false 转 true 的那一事件；后续保持真不再重复计。
        if (next.packed && !model.packed) {
            stats.packedCount++
        }
        if (marginSet && next.wideMargin) {
            stats.wideMarginCount++
        }
        if (sealSet && next.sealed) {
            stats.sealedCount++
        }
        model = next
    }

    private fun scorePermille(): Int = floor(score() * 10000.0 + 0.5).toInt()

    companion object {
        /** 空基线宿主。 */
        val Empty = SheetSealHost()

        // 区间与判定阈值：Kotlin 只允许 const val 出现在顶层/命名对象/companion，
        // 类实例成员不能挂 const；这些均为不可变整数字面量，仅本类内部消费。
        private const val SHEETS_MIN: Int = 0
        private const val SHEETS_MAX: Int = 42
        private const val MARGIN_MIN: Int = 0
        private const val MARGIN_MAX: Int = 14
        private const val SEAL_MIN: Int = 0
        private const val SEAL_MAX: Int = 6
        private const val PACKED_FLAG: Int = 34
        private const val WIDE_MARGIN_FLAG: Int = 10
        private const val SEALED_FLAG: Int = 4
    }
}
