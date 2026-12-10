package io.legado.app.core.host.readingchartarium13

import kotlin.math.max

// 域内区间与饱和阈值：const 只允许出现在顶层 / 命名对象 / companion，
// 不能挂在类实例作用域；这些常量仅此文件使用，故提为顶层 private const。
private const val SHEETS_MIN: Int = 0
private const val SHEETS_MAX: Int = 40
private const val SAMPLE_FULL: Int = 10000
private const val SAMPLE_MULTIPLIER: Int = 250
private const val SCORE_STEP: Int = 1000

/**
 * 图册饱和宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * 饱和口径：每次 push 先按钳后图册量算 sampleMilli；样本等于 0 或满值 10000
 * 都算一次边界饱和（satCount +1），中间值不计；scoreMilli 随 satCount 线性
 * 下降，低于 0 截到 0。Reset 把 satCount 与 score 一并归零。
 */
class SheetSaturationHost {

    private var model: SheetSaturationModel = SheetSaturationModel()
    private val stats: SheetSaturationStats = SheetSaturationStats()

    /** 对外只读快照；键序固定 sampleMilli、satCount、scoreMilli。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "sampleMilli" to sampleMilli(),
        "satCount" to stats.satCount,
        "scoreMilli" to scoreMilli(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "successCount" to stats.successCount,
        "idempotentCount" to stats.idempotentCount,
        "sheetsClampCount" to stats.sheetsClampCount,
    )

    /** 当前不可变状态。 */
    fun state(): SheetSaturationModel = model

    /** 投递一个事件；eventTotal 先记，饱和判定在接受路径内完成。 */
    fun dispatch(event: SheetSaturationEvent) {
        stats.eventTotal++
        when (event) {
            is SheetSaturationEvent.Fit -> onFit(event.sheets)
            is SheetSaturationEvent.Shift -> onShift(event.delta)
            SheetSaturationEvent.Reset -> onReset()
        }
    }

    private fun onFit(raw: Int) {
        val next = raw.coerceIn(SHEETS_MIN, SHEETS_MAX)
        commit(next, clamped = next != raw)
    }

    private fun onShift(delta: Int) {
        val raw = model.sheets + delta
        val next = raw.coerceIn(SHEETS_MIN, SHEETS_MAX)
        commit(next, clamped = next != raw)
    }

    private fun onReset() {
        val wasEmpty = model.sheets == SHEETS_MIN
        model = SheetSaturationModel()
        stats.satCount = 0
        if (wasEmpty) {
            stats.idempotentCount++
        } else {
            stats.successCount++
        }
    }

    private fun commit(nextSheets: Int, clamped: Boolean) {
        val sample = sampleOf(nextSheets)
        // 两端边界都计饱和：落 0 与顶到满值同属样本贴边。
        if (sample == 0 || sample == SAMPLE_FULL) {
            stats.satCount++
        }
        val unchanged = nextSheets == model.sheets
        if (unchanged && !clamped) {
            stats.idempotentCount++
            return
        }
        stats.successCount++
        if (clamped) {
            stats.sheetsClampCount++
        }
        model = SheetSaturationModel(nextSheets)
    }

    private fun sampleOf(sheets: Int): Int = sheets * SAMPLE_MULTIPLIER

    private fun sampleMilli(): Int = sampleOf(model.sheets)

    private fun scoreMilli(): Int = max(0, SAMPLE_FULL - stats.satCount * SCORE_STEP)

    companion object {
        /** 空基线宿主。 */
        val Empty = SheetSaturationHost()
    }
}
