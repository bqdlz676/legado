package io.legado.app.core.host.readingchartarium8

import kotlin.math.round

/** 说明：类体属性初始化要用它，const 只能放顶层。 */
private const val SHEETS_MIN: Int = 0
private const val SHEETS_MAX: Int = 40
private const val BAND_MIN: Int = 16
private const val BAND_MAX: Int = 36

/**
 * 笺册闭区间命中率宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * 判据口径：读数落在 [16, 36]（含两端）记命中，否则记不命中；
 * 命中段与不命中段各自连续累加，另一侧连续段归零。
 * ratioMilli = round(10000.0 * inBandCount / 总数)，总数为 0 时取 0；
 * scoreMilli 直接等于 ratioMilli。越界入参钳到域内并计 sheetsClampCount，不算命中。
 */
class SheetBandRatioHost {

    private var model: SheetBandRatioModel = SheetBandRatioModel()
    private val stats: SheetBandRatioStats = SheetBandRatioStats()

    /** 对外只读快照；键序固定为命中数、不命中数、千分比、命中连续段、不命中连续段、得分。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "inBandCount" to stats.inBandCount,
        "outCount" to stats.outCount,
        "ratioMilli" to ratioMilli(),
        "streakIn" to stats.streakIn,
        "streakOut" to stats.streakOut,
        "scoreMilli" to scoreMilli(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "sheetsClampCount" to stats.sheetsClampCount,
    )

    /** 当前不可变状态。 */
    fun state(): SheetBandRatioModel = model

    /** 投递一个事件；eventTotal 先记，再按事件类型迁移。 */
    fun dispatch(event: SheetBandRatioEvent) {
        stats.eventTotal++
        when (event) {
            is SheetBandRatioEvent.Push -> onPush(event.v)
            SheetBandRatioEvent.Reset -> onReset()
        }
    }

    private fun onPush(raw: Int) {
        val newSheets = raw.coerceIn(SHEETS_MIN, SHEETS_MAX)
        val clamped = newSheets != raw
        if (clamped) {
            // 守卫：越界值钳制后不算命中，按不命中入账，连续段记到 streakOut。
            stats.sheetsClampCount++
            stats.outCount++
            stats.streakOut++
            stats.streakIn = 0
            model = model.copy(sheets = newSheets)
            return
        }
        if (newSheets >= BAND_MIN && newSheets <= BAND_MAX) {
            stats.inBandCount++
            stats.streakIn++
            stats.streakOut = 0
        } else {
            stats.outCount++
            stats.streakOut++
            stats.streakIn = 0
        }
        model = model.copy(sheets = newSheets)
    }

    private fun onReset() {
        stats.inBandCount = 0
        stats.outCount = 0
        stats.streakIn = 0
        stats.streakOut = 0
        model = SheetBandRatioModel()
    }

    private fun ratioMilli(): Int {
        val total = stats.inBandCount + stats.outCount
        if (total == 0) {
            return 0
        }
        return round(10000.0 * stats.inBandCount / total).toInt()
    }

    private fun scoreMilli(): Int = ratioMilli()

    companion object {
        /** 空基线宿主。 */
        val Empty = SheetBandRatioHost()
    }
}
