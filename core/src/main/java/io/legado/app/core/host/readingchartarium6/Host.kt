package io.legado.app.core.host.readingchartarium6

import kotlin.math.floor

/** 说明：类体属性初始化要用它，const 只能放顶层。 */
private const val SHEETS_MIN: Int = 0
private const val SHEETS_MAX: Int = 40
private const val MARGIN_MIN: Int = 0
private const val MARGIN_MAX: Int = 14
private const val PACKED_ON: Int = 30
private const val PACKED_OFF: Int = 24
private const val DENSE_ON: Int = 320
private const val DENSE_OFF: Int = 260

/**
 * 纸页边距滞回宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * 机制为滞回开关：每个 flag 记忆上一状态。当前为真且命中回落条件才转假；
 * 当前为假且命中置真条件才转真；落在两条阈值之间则保持原状态不变。
 * 越界入参钳制到域内并分别累加 sheetsClampCount / marginClampCount，不抛异常。
 */
class SheetMarginHysteresisHost {

    private var model: SheetMarginHysteresisModel = SheetMarginHysteresisModel()
    private val stats: SheetMarginHysteresisStats = SheetMarginHysteresisStats()

    /** 对外只读快照；键序与 Model 字段声明顺序一致，scoreMilli 收尾。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "sheetsMilli" to model.sheets,
        "marginMilli" to model.margin,
        "packedFlag" to if (model.packed) 1 else 0,
        "denseFlag" to if (model.dense) 1 else 0,
        "scoreMilli" to scoreMilli(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "sheetsClampCount" to stats.sheetsClampCount,
        "marginClampCount" to stats.marginClampCount,
        "packedCount" to stats.packedCount,
        "denseCount" to stats.denseCount,
        "idempotentCount" to stats.idempotentCount,
        "successCount" to stats.successCount,
    )

    /** 综合纸页边距分：纸页 4500、边距 3500，两个滞回 flag 各 1000。 */
    fun score(): Double =
        4500.0 * (model.sheets / 40.0) + 3500.0 * (model.margin / 14.0) +
            1000.0 * (if (model.packed) 1.0 else 0.0) +
            1000.0 * (if (model.dense) 1.0 else 0.0)

    /** 当前不可变状态。 */
    fun state(): SheetMarginHysteresisModel = model

    /** 投递一组纸页/边距读数；先钳制域内，再按滞回规则迁移两个 flag。 */
    fun push(sheets: Int, margin: Int) {
        stats.eventTotal++
        val newSheets = sheets.coerceIn(SHEETS_MIN, SHEETS_MAX)
        val newMargin = margin.coerceIn(MARGIN_MIN, MARGIN_MAX)
        if (newSheets != sheets) {
            stats.sheetsClampCount++
        }
        if (newMargin != margin) {
            stats.marginClampCount++
        }
        val packed = nextFlag(
            current = model.packed,
            onHit = newSheets >= PACKED_ON,
            offHit = newSheets < PACKED_OFF,
        )
        val denseProduct = newSheets * newMargin
        val dense = nextFlag(
            current = model.dense,
            onHit = denseProduct >= DENSE_ON,
            offHit = denseProduct < DENSE_OFF,
        )
        commit(
            SheetMarginHysteresisModel(newSheets, newMargin, packed, dense),
            clamped = newSheets != sheets || newMargin != margin,
        )
    }

    /** 回到全零初始态：两个 flag 一并清零，全部计数归零。 */
    fun reset() {
        model = SheetMarginHysteresisModel()
        stats.eventTotal = 0
        stats.sheetsClampCount = 0
        stats.marginClampCount = 0
        stats.packedCount = 0
        stats.denseCount = 0
        stats.idempotentCount = 0
        stats.successCount = 0
    }

    private fun commit(next: SheetMarginHysteresisModel, clamped: Boolean) {
        val unchanged = next == model && !clamped
        if (unchanged) {
            stats.idempotentCount++
            return
        }
        stats.successCount++
        if (next.packed) {
            stats.packedCount++
        }
        if (next.dense) {
            stats.denseCount++
        }
        model = next
    }

    private fun nextFlag(current: Boolean, onHit: Boolean, offHit: Boolean): Boolean =
        when {
            current && offHit -> false
            !current && onHit -> true
            else -> current
        }

    private fun scoreMilli(): Int = floor(score() + 0.5).toInt()

    companion object {
        /** 空基线宿主。 */
        val Empty = SheetMarginHysteresisHost()
    }
}
