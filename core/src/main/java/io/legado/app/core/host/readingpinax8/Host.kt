package io.legado.app.core.host.readingpinax8

import kotlin.math.round

/** 域内边界、样本系数与 EMA 权重：const 只能放顶层（类体内 const val 非法、实例属性前向引用非法），仅此文件使用。 */
private const val SLIPS_MIN: Int = 0
private const val SLIPS_MAX: Int = 36
private const val BAND_MIN: Int = 0
private const val BAND_MAX: Int = 8
private const val SAMPLE_SCALE: Double = 10000.0
private const val SLIPS_WEIGHT: Double = 0.7
private const val BAND_WEIGHT: Double = 0.3
private const val EMA_PREV_WEIGHT: Int = 3
private const val EMA_DIVISOR: Int = 4

/**
 * 滑距束带宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * 机制：每次接受事件先由当前两字段算 sampleMilli（0..10000）；
 * ema 初始为空，首样本直接等于样本；之后 ema = (ema*3 + sample)/4，Int 除法向零截断
 * （样本恒非负，等价向下取整）。trend：首样本 0，之后样本与上一次样本比较，大 1、小 -1、等 0。
 * scoreMilli 即 emaMilli。
 */
class SlipBandEmaHost {

    private var model: SlipBandEmaModel = SlipBandEmaModel()
    private val stats: SlipBandEmaStats = SlipBandEmaStats()
    private var prevSample: Int? = null
    private var hasEma: Boolean = false

    /** 对外只读快照；键序 sampleMilli、emaMilli、trend、scoreMilli。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "sampleMilli" to sampleMilli(model.slips, model.band),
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
        "slipsClampCount" to stats.slipsClampCount,
        "bandClampCount" to stats.bandClampCount,
    )

    /** 当前不可变状态。 */
    fun state(): SlipBandEmaModel = model

    /** 投递一个事件；eventTotal 先记。 */
    fun dispatch(event: SlipBandEmaEvent) {
        stats.eventTotal++
        when (event) {
            is SlipBandEmaEvent.Fit -> onFit(event.slips, event.band)
            is SlipBandEmaEvent.Widen -> onWiden(event.delta)
            is SlipBandEmaEvent.Raise -> onRaise(event.delta)
            SlipBandEmaEvent.Reset -> onReset()
        }
    }

    private fun onFit(rawSlips: Int, rawBand: Int) {
        val newSlips = rawSlips.coerceIn(SLIPS_MIN, SLIPS_MAX)
        val newBand = rawBand.coerceIn(BAND_MIN, BAND_MAX)
        val slipsClamped = newSlips != rawSlips
        val bandClamped = newBand != rawBand
        if (slipsClamped) stats.slipsClampCount++
        if (bandClamped) stats.bandClampCount++
        pushSample(newSlips, newBand, clamped = slipsClamped || bandClamped)
    }

    private fun onWiden(delta: Int) {
        val rawSlips = model.slips + delta
        val newSlips = rawSlips.coerceIn(SLIPS_MIN, SLIPS_MAX)
        val clamped = newSlips != rawSlips
        if (clamped) stats.slipsClampCount++
        pushSample(newSlips, model.band, clamped = clamped)
    }

    private fun onRaise(delta: Int) {
        val rawBand = model.band + delta
        val newBand = rawBand.coerceIn(BAND_MIN, BAND_MAX)
        val clamped = newBand != rawBand
        if (clamped) stats.bandClampCount++
        pushSample(model.slips, newBand, clamped = clamped)
    }

    private fun pushSample(slips: Int, band: Int, clamped: Boolean) {
        val sample = sampleMilli(slips, band)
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
        val unchanged = slips == model.slips && band == model.band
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
        model = SlipBandEmaModel(slips, band, nextEma, nextTrend)
    }

    private fun onReset() {
        val wasEmpty = !hasEma && model.slips == 0 && model.band == 0
        model = SlipBandEmaModel()
        prevSample = null
        hasEma = false
        if (wasEmpty) {
            stats.idempotentCount++
        } else {
            stats.successCount++
        }
    }

    private fun sampleMilli(slips: Int, band: Int): Int =
        round(
            SAMPLE_SCALE * (
                SLIPS_WEIGHT * slips / SLIPS_MAX.toDouble() +
                    BAND_WEIGHT * band / BAND_MAX.toDouble()
            ),
        ).toInt()

    companion object {
        /** 空基线宿主。 */
        val Empty = SlipBandEmaHost()
    }
}
