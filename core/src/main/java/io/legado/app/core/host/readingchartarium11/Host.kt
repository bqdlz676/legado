package io.legado.app.core.host.readingchartarium11

import kotlin.math.abs

// 域界、采样系数与门限：const 只允许出现在顶层 / 命名对象 / companion，
// 不能挂在类实例作用域；这些常量仅此文件使用，故提为顶层 private const。
private const val SHEETS_MIN: Int = 0
private const val SHEETS_MAX: Int = 40
private const val SAMPLE_FACTOR: Int = 250
private const val GATE_MILLI: Int = 1000

/**
 * 纸页门限采样保持宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * 保持口径：held 记住上一次被接受的值；首次 Push 无条件接受；之后仅当
 * |sample-held| >= gate 才接受新值（acceptCount +1 并更新 held），
 * 不足门限则沿用旧值（holdCount +1）。scoreMilli 即当前 held。
 * 越界 sheets 钳到 [0,40]，并用钳后值计算 sampleMilli。
 */
class SheetHoldHost {

    private var model: SheetHoldModel = SheetHoldModel()
    private val stats: SheetHoldStats = SheetHoldStats()
    private var held: Int? = null

    /** 对外只读快照；键序 sampleMilli / heldMilli / 两个计数 / scoreMilli 收尾。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "sampleMilli" to model.sampleMilli,
        "heldMilli" to model.heldMilli,
        "acceptCount" to stats.acceptCount,
        "holdCount" to stats.holdCount,
        "scoreMilli" to scoreMilli(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "acceptCount" to stats.acceptCount,
        "holdCount" to stats.holdCount,
        "sheetsClampCount" to stats.sheetsClampCount,
    )

    /** 综合分：当前被保持的毫秒；空态为 0。 */
    fun scoreMilli(): Int = held ?: 0

    /** 当前不可变状态。 */
    fun state(): SheetHoldModel = model

    /** 投递一个事件。 */
    fun dispatch(event: SheetHoldEvent) {
        when (event) {
            is SheetHoldEvent.Push -> onPush(event.sheets)
            SheetHoldEvent.Reset -> onReset()
        }
    }

    private fun onPush(rawSheets: Int) {
        val clampedSheets = rawSheets.coerceIn(SHEETS_MIN, SHEETS_MAX)
        if (clampedSheets != rawSheets) {
            stats.sheetsClampCount++
        }
        val sample = sampleMilliOf(clampedSheets)
        val previous = held
        if (previous == null) {
            held = sample
            stats.acceptCount++
        } else if (abs(sample - previous) >= GATE_MILLI) {
            held = sample
            stats.acceptCount++
        } else {
            stats.holdCount++
        }
        model = SheetHoldModel(clampedSheets, sample, held ?: 0)
    }

    private fun onReset() {
        held = null
        stats.acceptCount = 0
        stats.holdCount = 0
        model = SheetHoldModel()
    }

    private fun sampleMilliOf(sheets: Int): Int = sheets * SAMPLE_FACTOR

    companion object {
        /** 空基线宿主。 */
        val Empty = SheetHoldHost()
    }
}
