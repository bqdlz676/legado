package io.legado.app.core.host.shelfabacus10

import kotlin.math.floor

/** 说明：类体属性初始化要用它，const 只能放顶层。 */
private const val BEAD_MIN: Int = 0
private const val BEAD_MAX: Int = 24
private const val GAP_MIN: Int = 0
private const val GAP_MAX: Int = 10
private const val WINDOW_SIZE: Int = 3
private const val BEAD_DENOM: Double = 24.0
private const val GAP_DENOM: Double = 10.0

/**
 * 珠隙滑动窗口宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * 窗口只保留最近 3 个样本：每次 Push 先折算 sampleMilli 追加进窗口，
 * 超过 3 条挤掉最旧一条；avgMilli 为窗口均值（四舍五入到整数），
 * peakMilli 为窗口内最大值，windowCount 为窗口当前条数。
 * Reset 清空窗口，均值/峰值/条数一并归零。
 */
class BeadGapWindowHost {

    private var model: BeadGapWindowModel = BeadGapWindowModel()
    private val stats: BeadGapWindowStats = BeadGapWindowStats()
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
        "beadClampCount" to stats.beadClampCount,
        "gapClampCount" to stats.gapClampCount,
        "resetCount" to stats.resetCount,
    )

    /** 当前不可变状态。 */
    fun state(): BeadGapWindowModel = model

    /** 投递一个事件；eventTotal 先记，Push 路径再累加 successCount。 */
    fun dispatch(event: BeadGapWindowEvent) {
        stats.eventTotal++
        when (event) {
            is BeadGapWindowEvent.Push -> onPush(event.bead, event.gap)
            BeadGapWindowEvent.Reset -> onReset()
        }
    }

    private fun onPush(rawBead: Int, rawGap: Int) {
        val newBead = rawBead.coerceIn(BEAD_MIN, BEAD_MAX)
        val newGap = rawGap.coerceIn(GAP_MIN, GAP_MAX)
        var clamped = false
        if (newBead != rawBead) {
            stats.beadClampCount++
            clamped = true
        }
        if (newGap != rawGap) {
            stats.gapClampCount++
            clamped = true
        }
        if (clamped) {
            stats.clampedCount++
        }
        val sample = sampleMilli(newBead, newGap)
        window.add(sample)
        if (window.size > WINDOW_SIZE) {
            window.removeAt(0)
        }
        val avg = avgOf(window)
        val peak = peakOf(window)
        stats.successCount++
        model = BeadGapWindowModel(
            bead = newBead,
            gap = newGap,
            sampleMilli = sample,
            avgMilli = avg,
            peakMilli = peak,
            windowCount = window.size,
        )
    }

    private fun onReset() {
        window.clear()
        stats.resetCount++
        model = BeadGapWindowModel()
    }

    private fun sampleMilli(bead: Int, gap: Int): Int {
        val weight = 0.7 * (bead / BEAD_DENOM) + 0.3 * (gap / GAP_DENOM)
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
        val Empty = BeadGapWindowHost()
    }
}
