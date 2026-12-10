package io.legado.app.core.host.readingpinax12

import kotlin.math.abs
import kotlin.math.round

// 域内边界与窗口容量：const 只允许出现在顶层 / 命名对象 / companion，
// 不能挂在类实例作用域；这些常量仅此文件使用，故提为顶层 private const。
private const val SLIPS_MIN: Int = 0
private const val SLIPS_MAX: Int = 36
private const val WINDOW_SIZE: Int = 3

/**
 * 签条滑移抖动宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * 机制：每次 Push 先按域内 slips 算样本 sampleMilli，再取与上一样本的绝对差
 * |delta|（首样本 delta=0），把 |delta| 压入最多 3 条的窗口（满则挤最旧）；
 * scoreMilli = 窗口内 |delta| 之和整除窗口条数（未满按实际条数）。
 * 越界入参钳到 [0, 36]，钳后的值参与样本计算。
 */
class SlipJitterHost {

    private var model: SlipJitterModel = SlipJitterModel()
    private val stats: SlipJitterStats = SlipJitterStats()
    private var prevSample: Int? = null
    private val window: MutableList<Int> = mutableListOf()

    /** 对外只读快照；键序与 Model 派生字段声明顺序一致。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "sampleMilli" to model.sampleMilli,
        "deltaMilli" to model.deltaMilli,
        "scoreMilli" to model.scoreMilli,
        "windowCount" to model.windowCount,
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "slipsClampCount" to stats.slipsClampCount,
        "successCount" to stats.successCount,
    )

    /** 当前不可变状态。 */
    fun state(): SlipJitterModel = model

    /** 投递一个事件；eventTotal 先记。 */
    fun dispatch(event: SlipJitterEvent) {
        stats.eventTotal++
        when (event) {
            is SlipJitterEvent.Push -> onPush(event.slips)
            SlipJitterEvent.Reset -> onReset()
        }
    }

    private fun onPush(rawSlips: Int) {
        val clamped = rawSlips.coerceIn(SLIPS_MIN, SLIPS_MAX)
        if (clamped != rawSlips) {
            stats.slipsClampCount++
        }
        val sample = sampleMilli(clamped)
        val prev = prevSample
        val delta = if (prev == null) 0 else abs(sample - prev)
        window.add(delta)
        if (window.size > WINDOW_SIZE) {
            window.removeAt(0)
        }
        val score = window.sum() / window.size
        prevSample = sample
        model = SlipJitterModel(clamped, sample, delta, score, window.size)
        stats.successCount++
    }

    private fun onReset() {
        prevSample = null
        window.clear()
        model = SlipJitterModel()
    }

    private fun sampleMilli(slips: Int): Int = round(10000.0 * slips / 36.0).toInt()

    companion object {
        /** 空基线宿主。 */
        val Empty = SlipJitterHost()
    }
}
