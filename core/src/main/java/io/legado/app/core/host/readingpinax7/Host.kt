package io.legado.app.core.host.readingpinax7

import kotlin.math.floor

/** 域内边界、窗口容量与折算分母：const 只能放顶层（类体内 const val 非法、实例属性前向引用非法），仅此文件使用。 */
private const val SLIPS_MIN: Int = 0
private const val SLIPS_MAX: Int = 36
private const val MARGIN_MIN: Int = 0
private const val MARGIN_MAX: Int = 14
private const val WINDOW_SIZE: Int = 3
private const val SLIPS_DENOM: Double = 36.0
private const val MARGIN_DENOM: Double = 14.0

/**
 * 簿缘滑动窗口宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * 窗口只保留最近 3 个样本：每次 Push 先折算 sampleMilli 追加进窗口，
 * 超过 3 条挤掉最旧一条；avgMilli 为窗口均值（四舍五入到整数），
 * peakMilli 为窗口内最大值，windowCount 为窗口当前条数。
 * Reset 清空窗口，均值/峰值/条数一并归零。
 */
class SlipMarginWindowHost {

    private var model: SlipMarginWindowModel = SlipMarginWindowModel()
    private val stats: SlipMarginWindowStats = SlipMarginWindowStats()
    private val window: ArrayList<Int> = ArrayList()

    /** 对外只读快照；键序与 Model 字段声明顺序一致，scoreMilli 收尾（等于当前样本）。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "sampleMilli" to model.sampleMilli,
        "avgMilli" to model.avgMilli,
        "peakMilli" to model.peakMilli,
        "windowCount" to model.windowCount,
        "scoreMilli" to model.sampleMilli,
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "successCount" to stats.successCount,
        "clampedCount" to stats.clampedCount,
        "slipsClampCount" to stats.slipsClampCount,
        "marginClampCount" to stats.marginClampCount,
        "resetCount" to stats.resetCount,
    )

    /** 当前不可变状态。 */
    fun state(): SlipMarginWindowModel = model

    /** 投递一个事件；eventTotal 先记，Push 路径再累加 successCount。 */
    fun dispatch(event: SlipMarginWindowEvent) {
        stats.eventTotal++
        when (event) {
            is SlipMarginWindowEvent.Push -> onPush(event.slips, event.margin)
            SlipMarginWindowEvent.Reset -> onReset()
        }
    }

    private fun onPush(rawSlips: Int, rawMargin: Int) {
        val newSlips = rawSlips.coerceIn(SLIPS_MIN, SLIPS_MAX)
        val newMargin = rawMargin.coerceIn(MARGIN_MIN, MARGIN_MAX)
        var clamped = false
        if (newSlips != rawSlips) {
            stats.slipsClampCount++
            clamped = true
        }
        if (newMargin != rawMargin) {
            stats.marginClampCount++
            clamped = true
        }
        if (clamped) {
            stats.clampedCount++
        }
        val sample = sampleMilli(newSlips, newMargin)
        window.add(sample)
        if (window.size > WINDOW_SIZE) {
            window.removeAt(0)
        }
        val avg = avgOf(window)
        val peak = peakOf(window)
        stats.successCount++
        model = SlipMarginWindowModel(
            slips = newSlips,
            margin = newMargin,
            sampleMilli = sample,
            avgMilli = avg,
            peakMilli = peak,
            windowCount = window.size,
        )
    }

    private fun onReset() {
        window.clear()
        stats.resetCount++
        model = SlipMarginWindowModel()
    }

    private fun sampleMilli(slips: Int, margin: Int): Int {
        val weight = 0.65 * (slips / SLIPS_DENOM) + 0.35 * (margin / MARGIN_DENOM)
        return roundEven(10000.0 * weight)
    }

    private fun avgOf(values: ArrayList<Int>): Int {
        if (values.isEmpty()) {
            return 0
        }
        var sum: Long = 0L
        for (value in values) {
            sum += value.toLong()
        }
        return roundEven(sum.toDouble() / values.size.toDouble())
    }

    private fun peakOf(values: ArrayList<Int>): Int {
        if (values.isEmpty()) {
            return 0
        }
        var peak = values[0]
        for (value in values) {
            if (value > peak) {
                peak = value
            }
        }
        return peak
    }

    /** 银行家舍入到整数：ties 取偶数，与基准复算口径一致。 */
    private fun roundEven(x: Double): Int {
        val floorValue = floor(x)
        val diff = x - floorValue
        if (diff < 0.5) {
            return floorValue.toInt()
        }
        if (diff > 0.5) {
            return (floorValue + 1.0).toInt()
        }
        val floorInt = floorValue.toInt()
        return if (floorInt % 2 == 0) {
            floorInt
        } else {
            floorInt + 1
        }
    }

    companion object {
        /** 空基线宿主。 */
        val Empty = SlipMarginWindowHost()
    }
}
