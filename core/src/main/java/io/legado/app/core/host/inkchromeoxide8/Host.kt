package io.legado.app.core.host.inkchromeoxide8

import kotlin.math.round

/** 说明：类体属性初始化要用它，const 只能放顶层。 */
private const val CHROME_MIN: Int = 0
private const val CHROME_MAX: Int = 10
private const val WASH_MIN: Int = 0
private const val WASH_MAX: Int = 4
private const val SAMPLE_SCALE: Double = 10000.0
private const val CHROME_WEIGHT: Double = 0.75
private const val WASH_WEIGHT: Double = 0.25
private const val EMA_PREV_WEIGHT: Int = 3
private const val EMA_DIVISOR: Int = 4

/**
 * 铬灰洗涤宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * 机制：每次接受事件先由当前两字段算 sampleMilli（0..10000）；
 * ema 初始为空，首样本直接等于样本；之后 ema = (ema*3 + sample)/4，Int 除法向零截断
 * （样本恒非负，等价向下取整）。trend：首样本 0，之后样本与上一次样本比较，大 1、小 -1、等 0。
 * scoreMilli 即 emaMilli。
 */
class ChromeWashEmaHost {

    private var model: ChromeWashEmaModel = ChromeWashEmaModel()
    private val stats: ChromeWashEmaStats = ChromeWashEmaStats()
    private var prevSample: Int? = null
    private var hasEma: Boolean = false

    /** 对外只读快照；键序 sampleMilli、emaMilli、trend、scoreMilli。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "sampleMilli" to sampleMilli(model.chrome, model.wash),
        "emaMilli" to model.emaMilli,
        "trend" to model.trend,
        "scoreMilli" to model.emaMilli,
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "successCount" to stats.successCount,
        "idempotentCount" to stats.idempotentCount,
        "clampedCount" to stats.clampedCount,
        "chromeClampCount" to stats.chromeClampCount,
        "washClampCount" to stats.washClampCount,
    )

    /** 当前不可变状态。 */
    fun state(): ChromeWashEmaModel = model

    /** 投递一个事件；eventTotal 先记。 */
    fun dispatch(event: ChromeWashEmaEvent) {
        stats.eventTotal++
        when (event) {
            is ChromeWashEmaEvent.Fit -> onFit(event.chrome, event.wash)
            is ChromeWashEmaEvent.Widen -> onWiden(event.delta)
            is ChromeWashEmaEvent.Raise -> onRaise(event.delta)
            ChromeWashEmaEvent.Reset -> onReset()
        }
    }

    private fun onFit(rawChrome: Int, rawWash: Int) {
        val newChrome = rawChrome.coerceIn(CHROME_MIN, CHROME_MAX)
        val newWash = rawWash.coerceIn(WASH_MIN, WASH_MAX)
        val chromeClamped = newChrome != rawChrome
        val washClamped = newWash != rawWash
        if (chromeClamped) stats.chromeClampCount++
        if (washClamped) stats.washClampCount++
        pushSample(newChrome, newWash, clamped = chromeClamped || washClamped)
    }

    private fun onWiden(delta: Int) {
        val rawChrome = model.chrome + delta
        val newChrome = rawChrome.coerceIn(CHROME_MIN, CHROME_MAX)
        val clamped = newChrome != rawChrome
        if (clamped) stats.chromeClampCount++
        pushSample(newChrome, model.wash, clamped = clamped)
    }

    private fun onRaise(delta: Int) {
        val rawWash = model.wash + delta
        val newWash = rawWash.coerceIn(WASH_MIN, WASH_MAX)
        val clamped = newWash != rawWash
        if (clamped) stats.washClampCount++
        pushSample(model.chrome, newWash, clamped = clamped)
    }

    private fun pushSample(chrome: Int, wash: Int, clamped: Boolean) {
        val sample = sampleMilli(chrome, wash)
        val prev = prevSample
        val nextTrend = when {
            prev == null -> 0
            sample > prev -> 1
            sample < prev -> -1
            else -> 0
        }
        val nextEma = if (!hasEma) {
            sample
        } else {
            (model.emaMilli * EMA_PREV_WEIGHT + sample) / EMA_DIVISOR
        }
        val unchanged = chrome == model.chrome && wash == model.wash
        if (unchanged && !clamped && !hasEma) {
            stats.idempotentCount++
            return
        }
        stats.successCount++
        if (clamped) {
            stats.clampedCount++
        }
        prevSample = sample
        hasEma = true
        model = ChromeWashEmaModel(chrome, wash, nextEma, nextTrend)
    }

    private fun onReset() {
        val wasEmpty = !hasEma && model.chrome == 0 && model.wash == 0
        model = ChromeWashEmaModel()
        prevSample = null
        hasEma = false
        if (wasEmpty) {
            stats.idempotentCount++
        } else {
            stats.successCount++
        }
    }

    private fun sampleMilli(chrome: Int, wash: Int): Int =
        round(
            SAMPLE_SCALE * (
                CHROME_WEIGHT * chrome / CHROME_MAX.toDouble() +
                    WASH_WEIGHT * wash / WASH_MAX.toDouble()
            ),
        ).toInt()

    companion object {
        /** 空基线宿主。 */
        val Empty = ChromeWashEmaHost()
    }
}
