package io.legado.app.core.host.shelfabacus16

import kotlin.math.abs
import kotlin.math.round

// 域内边界与窗口容量：const 只允许出现在顶层 / 命名对象 / companion，
// 不能挂在类实例作用域；这些常量仅此文件使用，故提为顶层 private const。
private const val BEAD_MIN: Int = 0
private const val BEAD_MAX: Int = 24
private const val WINDOW_SIZE: Int = 3

/**
 * 算珠抖动宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * 机制：每次 Push 先按域内 bead 算样本 sampleMilli，再取与上一样本的绝对差
 * |delta|（首样本 delta=0），把 |delta| 压入最多 3 条的窗口（满则挤最旧）；
 * scoreMilli = 窗口内 |delta| 之和整除窗口条数（未满按实际条数）。
 * 越界入参钳到 [0, 24]，钳后的值参与样本计算。
 */
class BeadJitterHost {

    private var model: BeadJitterModel = BeadJitterModel()
    private val stats: BeadJitterStats = BeadJitterStats()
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
        "beadClampCount" to stats.beadClampCount,
        "successCount" to stats.successCount,
    )

    /** 当前不可变状态。 */
    fun state(): BeadJitterModel = model

    /** 投递一个事件；eventTotal 先记。 */
    fun dispatch(event: BeadJitterEvent) {
        stats.eventTotal++
        when (event) {
            is BeadJitterEvent.Push -> onPush(event.bead)
            BeadJitterEvent.Reset -> onReset()
        }
    }

    private fun onPush(rawBead: Int) {
        val clamped = rawBead.coerceIn(BEAD_MIN, BEAD_MAX)
        if (clamped != rawBead) {
            stats.beadClampCount++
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
        model = BeadJitterModel(clamped, sample, delta, score, window.size)
        stats.successCount++
    }

    private fun onReset() {
        prevSample = null
        window.clear()
        model = BeadJitterModel()
    }

    private fun sampleMilli(bead: Int): Int = round(10000.0 * bead / 24.0).toInt()

    companion object {
        /** 空基线宿主。 */
        val Empty = BeadJitterHost()
    }
}
