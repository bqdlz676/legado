package io.legado.app.core.host.inkchromeoxide7

import kotlin.math.floor

/** 说明：类体属性初始化要用它，const 只能放顶层。 */
private const val CHROME_MIN: Int = 0
private const val CHROME_MAX: Int = 10
private const val SLIP_MIN: Int = 0
private const val SLIP_MAX: Int = 6
private const val WINDOW_SIZE: Int = 3
private const val CHROME_DENOM: Double = 10.0
private const val SLIP_DENOM: Double = 6.0

/**
 * 铬滑滑动窗口宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * 窗口只保留最近 3 个样本：每次 Push 先折算 sampleMilli 追加进窗口，
 * 超过 3 条挤掉最旧一条；avgMilli 为窗口均值（四舍五入到整数），
 * peakMilli 为窗口内最大值，windowCount 为窗口当前条数。
 * Reset 清空窗口，均值/峰值/条数一并归零。
 */
class ChromeSlipWindowHost {

    private var model: ChromeSlipWindowModel = ChromeSlipWindowModel()
    private val stats: ChromeSlipWindowStats = ChromeSlipWindowStats()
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
        "chromeClampCount" to stats.chromeClampCount,
        "slipClampCount" to stats.slipClampCount,
        "resetCount" to stats.resetCount,
    )

    /** 当前不可变状态。 */
    fun state(): ChromeSlipWindowModel = model

    /** 投递一个事件；eventTotal 先记，Push 路径再累加 successCount。 */
    fun dispatch(event: ChromeSlipWindowEvent) {
        stats.eventTotal++
        when (event) {
            is ChromeSlipWindowEvent.Push -> onPush(event.chrome, event.slip)
            ChromeSlipWindowEvent.Reset -> onReset()
        }
    }

    private fun onPush(rawChrome: Int, rawSlip: Int) {
        val newChrome = rawChrome.coerceIn(CHROME_MIN, CHROME_MAX)
        val newSlip = rawSlip.coerceIn(SLIP_MIN, SLIP_MAX)
        var clamped = false
        if (newChrome != rawChrome) {
            stats.chromeClampCount++
            clamped = true
        }
        if (newSlip != rawSlip) {
            stats.slipClampCount++
            clamped = true
        }
        if (clamped) {
            stats.clampedCount++
        }
        val sample = sampleMilli(newChrome, newSlip)
        window.add(sample)
        if (window.size > WINDOW_SIZE) {
            window.removeAt(0)
        }
        val avg = avgOf(window)
        val peak = peakOf(window)
        stats.successCount++
        model = ChromeSlipWindowModel(
            chrome = newChrome,
            slip = newSlip,
            sampleMilli = sample,
            avgMilli = avg,
            peakMilli = peak,
            windowCount = window.size,
        )
    }

    private fun onReset() {
        window.clear()
        stats.resetCount++
        model = ChromeSlipWindowModel()
    }

    private fun sampleMilli(chrome: Int, slip: Int): Int {
        val weight = 0.8 * (chrome / CHROME_DENOM) + 0.2 * (slip / SLIP_DENOM)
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
        val Empty = ChromeSlipWindowHost()
    }
}
