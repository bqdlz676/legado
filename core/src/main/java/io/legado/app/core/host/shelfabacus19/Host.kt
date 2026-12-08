package io.legado.app.core.host.shelfabacus19

import kotlin.math.roundToInt

// 域内上下界与乘积量纲：const 只允许出现在顶层 / 命名对象 / companion，
// 不能挂在类实例作用域；这些常量仅此文件使用，故提为顶层 private const。
private const val RAIL_MIN: Int = 0
private const val RAIL_MAX: Int = 16
private const val BEAD_MIN: Int = 0
private const val BEAD_MAX: Int = 24
private const val SCORE_SCALE: Double = 10000.0

/**
 * 算珠乘积宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * 双因子乘积：rail、bead 各自除以自身上界得到 0..1 比值，相乘再乘量纲取整；
 * 越界入参先钳到域内，用钳后的值参与乘积，并分别累加钳制计数。
 * Reset 把 pushCount、两个钳制计数与最近值全部清零。
 */
class RailBeadProductHost {

    private var model: RailBeadProductModel = RailBeadProductModel()
    private val stats: RailBeadProductStats = RailBeadProductStats()

    /** 对外只读快照；键序固定为 scoreMilli、pushCount、两个最近钳制标记。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "scoreMilli" to scoreMilli(),
        "pushCount" to stats.pushCount,
        "lastRailClamped" to if (model.railClamped) 1 else 0,
        "lastBeadClamped" to if (model.beadClamped) 1 else 0,
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "pushCount" to stats.pushCount,
        "railClampCount" to stats.railClampCount,
        "beadClampCount" to stats.beadClampCount,
    )

    /** 当前乘积分：两因子比值相乘后乘量纲，四舍五入为整数毫分。 */
    fun scoreMilli(): Int = roundScore(model.rail, model.bead)

    /** 当前不可变状态。 */
    fun state(): RailBeadProductModel = model

    /** 投递一个事件；Push 累加计数，Reset 全量归零。 */
    fun dispatch(event: RailBeadProductEvent) {
        when (event) {
            is RailBeadProductEvent.Push -> onPush(event.rail, event.bead)
            RailBeadProductEvent.Reset -> onReset()
        }
    }

    private fun onPush(rawRail: Int, rawBead: Int) {
        val newRail = rawRail.coerceIn(RAIL_MIN, RAIL_MAX)
        val newBead = rawBead.coerceIn(BEAD_MIN, BEAD_MAX)
        val railClamped = newRail != rawRail
        val beadClamped = newBead != rawBead
        if (railClamped) {
            stats.railClampCount++
        }
        if (beadClamped) {
            stats.beadClampCount++
        }
        stats.pushCount++
        model = RailBeadProductModel(newRail, newBead, railClamped, beadClamped)
    }

    private fun onReset() {
        model = RailBeadProductModel()
        stats.pushCount = 0
        stats.railClampCount = 0
        stats.beadClampCount = 0
    }

    private fun roundScore(rail: Int, bead: Int): Int {
        val railRatio = rail.toDouble() / RAIL_MAX.toDouble()
        val beadRatio = bead.toDouble() / BEAD_MAX.toDouble()
        return (SCORE_SCALE * railRatio * beadRatio).roundToInt()
    }

    companion object {
        /** 空基线宿主。 */
        val Empty = RailBeadProductHost()
    }
}
