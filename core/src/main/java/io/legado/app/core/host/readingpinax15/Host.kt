package io.legado.app.core.host.readingpinax15

import kotlin.math.roundToInt

// 域内上下界与乘积量纲：const 只允许出现在顶层 / 命名对象 / companion，
// 不能挂在类实例作用域；这些常量仅此文件使用，故提为顶层 private const。
private const val SLIPS_MIN: Int = 0
private const val SLIPS_MAX: Int = 36
private const val GAP_MIN: Int = 0
private const val GAP_MAX: Int = 10
private const val SCORE_SCALE: Double = 10000.0

/**
 * 笺缝乘积宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * 双因子乘积：slips、gap 各自除以自身上界得到 0..1 比值，相乘再乘量纲取整；
 * 越界入参先钳到域内，用钳后的值参与乘积，并分别累加钳制计数。
 * Reset 把 pushCount、两个钳制计数与最近值全部清零。
 */
class SlipGapProductHost {

    private var model: SlipGapProductModel = SlipGapProductModel()
    private val stats: SlipGapProductStats = SlipGapProductStats()

    /** 对外只读快照；键序固定为 scoreMilli、pushCount、两个最近钳制标记。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "scoreMilli" to scoreMilli(),
        "pushCount" to stats.pushCount,
        "lastSlipsClamped" to if (model.slipsClamped) 1 else 0,
        "lastGapClamped" to if (model.gapClamped) 1 else 0,
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "pushCount" to stats.pushCount,
        "slipsClampCount" to stats.slipsClampCount,
        "gapClampCount" to stats.gapClampCount,
    )

    /** 当前乘积分：两因子比值相乘后乘量纲，四舍五入为整数毫分。 */
    fun scoreMilli(): Int = roundScore(model.slips, model.gap)

    /** 当前不可变状态。 */
    fun state(): SlipGapProductModel = model

    /** 投递一个事件；Push 累加计数，Reset 全量归零。 */
    fun dispatch(event: SlipGapProductEvent) {
        when (event) {
            is SlipGapProductEvent.Push -> onPush(event.slips, event.gap)
            SlipGapProductEvent.Reset -> onReset()
        }
    }

    private fun onPush(rawSlips: Int, rawGap: Int) {
        val newSlips = rawSlips.coerceIn(SLIPS_MIN, SLIPS_MAX)
        val newGap = rawGap.coerceIn(GAP_MIN, GAP_MAX)
        val slipsClamped = newSlips != rawSlips
        val gapClamped = newGap != rawGap
        if (slipsClamped) {
            stats.slipsClampCount++
        }
        if (gapClamped) {
            stats.gapClampCount++
        }
        stats.pushCount++
        model = SlipGapProductModel(newSlips, newGap, slipsClamped, gapClamped)
    }

    private fun onReset() {
        model = SlipGapProductModel()
        stats.pushCount = 0
        stats.slipsClampCount = 0
        stats.gapClampCount = 0
    }

    private fun roundScore(slips: Int, gap: Int): Int {
        val slipsRatio = slips.toDouble() / SLIPS_MAX.toDouble()
        val gapRatio = gap.toDouble() / GAP_MAX.toDouble()
        return (SCORE_SCALE * slipsRatio * gapRatio).roundToInt()
    }

    companion object {
        /** 空基线宿主。 */
        val Empty = SlipGapProductHost()
    }
}
