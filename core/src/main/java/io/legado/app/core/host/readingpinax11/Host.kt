package io.legado.app.core.host.readingpinax11

import kotlin.math.round

// 域内边界与窗口容量：const 只允许出现在顶层 / 命名对象 / companion，
// 不能挂在类实例作用域；这些常量仅此文件使用，故提为顶层 private const。
private const val SLIPS_MIN: Int = 0
private const val SLIPS_MAX: Int = 36
private const val WINDOW_MAX: Int = 3
private const val SAMPLE_FULL: Double = 10000.0
private const val SLIPS_RANGE: Double = 36.0

/**
 * 签条中位数宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * 机制：每次 Feed 把钳制后的 slips 折算为 sampleMilli 推入窗口，窗口最多 3 条，
 * 超了挤掉最旧；medianMilli 取窗口排序后中位数（3 条取第 2 条，2 条取两数
 * 之和整除 2，1 条取本身）；scoreMilli = medianMilli。Reset 清空窗口。
 * sampleMilli 一律用钳制后的域内 slips 折算，不用原始读数。
 */
class SlipMedianHost {

    private var model: SlipMedianModel = SlipMedianModel()
    private val stats: SlipMedianStats = SlipMedianStats()
    private val window: MutableList<Int> = mutableListOf()

    /** 对外只读快照；键序与 Model 字段声明顺序一致，scoreMilli 收尾。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "sampleMilli" to model.sampleMilli,
        "medianMilli" to model.medianMilli,
        "windowCount" to model.windowCount,
        "scoreMilli" to scoreMilli(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "slipsClampCount" to stats.slipsClampCount,
        "successCount" to stats.successCount,
        "idempotentCount" to stats.idempotentCount,
    )

    /** 综合分：窗口中位数毫秒值。 */
    fun scoreMilli(): Int = model.medianMilli

    /** 当前不可变状态。 */
    fun state(): SlipMedianModel = model

    /** 投递一个事件；eventTotal 先记。 */
    fun dispatch(event: SlipMedianEvent) {
        stats.eventTotal++
        when (event) {
            is SlipMedianEvent.Feed -> onFeed(event.raw)
            SlipMedianEvent.Reset -> onReset()
        }
    }

    private fun onFeed(raw: Int) {
        val clampedSlips = raw.coerceIn(SLIPS_MIN, SLIPS_MAX)
        val clamped = clampedSlips != raw
        if (clamped) {
            stats.slipsClampCount++
        }
        // 守卫：折算只用钳制后的域内 slips，原始读数不进公式。
        val sample = sampleMilli(clampedSlips)
        if (window.size >= WINDOW_MAX) {
            window.removeAt(0)
        }
        window.add(sample)
        val median = medianOf(window)
        val next = SlipMedianModel(clampedSlips, sample, median, window.size)
        val unchanged = next == model && !clamped
        if (unchanged) {
            stats.idempotentCount++
            return
        }
        stats.successCount++
        model = next
    }

    private fun onReset() {
        window.clear()
        val next = SlipMedianModel()
        val unchanged = next == model
        if (unchanged) {
            stats.idempotentCount++
            return
        }
        stats.successCount++
        model = next
    }

    private fun sampleMilli(slips: Int): Int =
        round(SAMPLE_FULL * slips / SLIPS_RANGE).toInt()

    private fun medianOf(values: List<Int>): Int {
        val sorted = values.sorted()
        return when (sorted.size) {
            1 -> sorted[0]
            2 -> (sorted[0] + sorted[1]) / 2
            else -> sorted[1]
        }
    }

    companion object {
        /** 空基线宿主。 */
        val Empty = SlipMedianHost()
    }
}
