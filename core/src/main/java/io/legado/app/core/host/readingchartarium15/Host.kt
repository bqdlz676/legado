package io.legado.app.core.host.readingchartarium15

// 域界与窗口常量：const 只允许出现在顶层 / 命名对象 / companion，
// 不能挂在类实例作用域；这些常量仅此文件使用，故提为顶层 private const。
private const val SHEETS_MIN: Int = 0
private const val SHEETS_MAX: Int = 40
private const val MILLI_PER_SHEETS: Int = 250
private const val WINDOW_MAX: Int = 4
private const val FAST_TAIL: Int = 2
private const val SCORE_BASE: Int = 5000
private const val SCORE_FLOOR: Int = 0
private const val SCORE_CEIL: Int = 10000

/**
 * 快慢双窗宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * 机制：每次样本把 sampleMilli 入窗（最多 4 条，挤最旧）；fastMilli 取最近 2 条
 * 整除均值，slowMilli 取窗口全部整除均值；scoreMilli = clamp(5000 + fast - slow)。
 * 5000 表示持平，快窗高于慢窗表示上行，反之表示回落。reset() 清空窗口。
 */
class SheetDualWindowHost {

    private var model: SheetDualWindowModel = SheetDualWindowModel()
    private val stats: SheetDualWindowStats = SheetDualWindowStats()
    private val window: MutableList<Int> = mutableListOf()

    /** 对外只读快照；键序与 Model 派生口径一致，scoreMilli 收尾。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "sampleMilli" to model.sampleMilli,
        "fastMilli" to model.fastMilli,
        "slowMilli" to model.slowMilli,
        "windowCount" to model.windowCount,
        "scoreMilli" to model.scoreMilli,
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "sheetsClampCount" to stats.sheetsClampCount,
        "pushCount" to stats.pushCount,
        "resetCount" to stats.resetCount,
    )

    /** 当前不可变状态。 */
    fun state(): SheetDualWindowModel = model

    /** 投递一个事件；eventTotal 先记，再走样本或复位分支。 */
    fun dispatch(event: SheetDualWindowEvent) {
        stats.eventTotal++
        when (event) {
            is SheetDualWindowEvent.Sample -> onSample(event.sheets)
            SheetDualWindowEvent.Reset -> onReset()
        }
    }

    private fun onSample(rawSheets: Int) {
        val newSheets = rawSheets.coerceIn(SHEETS_MIN, SHEETS_MAX)
        val clamped = newSheets != rawSheets
        if (clamped) {
            stats.sheetsClampCount++
        }
        val sampleMilli = newSheets * MILLI_PER_SHEETS
        if (window.size == WINDOW_MAX) {
            window.removeAt(0)
        }
        window.add(sampleMilli)
        val fastMilli = fastAverage()
        val slowMilli = slowAverage()
        val scoreMilli = scoreOf(fastMilli, slowMilli)
        stats.pushCount++
        model = SheetDualWindowModel(
            sheets = newSheets,
            sampleMilli = sampleMilli,
            fastMilli = fastMilli,
            slowMilli = slowMilli,
            windowCount = window.size,
            scoreMilli = scoreMilli,
        )
    }

    /** 快窗：最近 FAST_TAIL 条样本之和整除条数；不足按实际条数。 */
    private fun fastAverage(): Int {
        val tail = window.takeLast(FAST_TAIL)
        return tail.sum() / tail.size
    }

    /** 慢窗：窗口全部样本之和整除条数。 */
    private fun slowAverage(): Int = window.sum() / window.size

    /** 差评分：基准 5000，快减慢后截断到 [0,10000]。 */
    private fun scoreOf(fast: Int, slow: Int): Int {
        val raw = SCORE_BASE + fast - slow
        return raw.coerceIn(SCORE_FLOOR, SCORE_CEIL)
    }

    private fun onReset() {
        window.clear()
        stats.resetCount++
        model = SheetDualWindowModel()
    }

    companion object {
        /** 空基线宿主。 */
        val Empty = SheetDualWindowHost()
    }
}
