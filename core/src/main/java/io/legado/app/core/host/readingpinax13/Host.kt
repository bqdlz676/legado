package io.legado.app.core.host.readingpinax13

import kotlin.math.roundToInt

// 域内边界与统计系数：const 只允许出现在顶层 / 命名对象 / companion，
// 不能挂在类实例作用域；这些常量仅此文件使用，故提为顶层 private const。
private const val SLIPS_MIN: Int = 0
private const val SLIPS_MAX: Int = 36
private const val LOW_BOUNDARY: Int = 5000
private const val SCALE: Int = 10000

/**
 * 签牌双峰宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * 双峰口径：每次 Push 先用钳后签牌算样本毫秒，样本 < 5000 计 lowCount，
 * 否则计 highCount（等于 5000 算高）；dominanceMilli 由两侧计数的较多者占比决定，
 * scoreMilli 与 dominanceMilli 同值。
 */
class SlipBimodalHost {

    private var model: SlipBimodalModel = SlipBimodalModel()
    private val stats: SlipBimodalStats = SlipBimodalStats()

    /** 对外只读快照；键序固定为样本、两侧计数、优势度、得分。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "sampleMilli" to sampleMilli(),
        "lowCount" to stats.lowCount,
        "highCount" to stats.highCount,
        "dominanceMilli" to dominanceMilli(),
        "scoreMilli" to dominanceMilli(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "lowCount" to stats.lowCount,
        "highCount" to stats.highCount,
        "slipsClampCount" to stats.slipsClampCount,
        "successCount" to stats.successCount,
    )

    /** 当前不可变状态。 */
    fun state(): SlipBimodalModel = model

    /** 投递一个事件；eventTotal 先记，再按事件族分派。 */
    fun dispatch(event: SlipBimodalEvent) {
        stats.eventTotal++
        when (event) {
            is SlipBimodalEvent.Push -> onPush(event.slips)
            SlipBimodalEvent.Reset -> onReset()
        }
    }

    private fun onPush(rawSlips: Int) {
        val newSlips = rawSlips.coerceIn(SLIPS_MIN, SLIPS_MAX)
        val clamped = newSlips != rawSlips
        if (clamped) {
            stats.slipsClampCount++
        }
        // 守卫：一律用钳后的值算样本毫秒，再落侧。
        val sample = sampleMilli(newSlips)
        if (sample < LOW_BOUNDARY) {
            stats.lowCount++
        } else {
            stats.highCount++
        }
        val unchanged = newSlips == model.slips
        if (!unchanged || clamped) {
            stats.successCount++
        }
        model = SlipBimodalModel(newSlips)
    }

    private fun onReset() {
        val unchanged = model.slips == SLIPS_MIN && stats.lowCount == 0 && stats.highCount == 0
        stats.lowCount = 0
        stats.highCount = 0
        model = SlipBimodalModel()
        if (!unchanged) {
            stats.successCount++
        }
    }

    private fun sampleMilli(slips: Int): Int =
        (SCALE.toDouble() * slips.toDouble() / SLIPS_MAX.toDouble()).roundToInt()

    private fun sampleMilli(): Int = sampleMilli(model.slips)

    private fun dominanceMilli(): Int {
        val total = stats.lowCount + stats.highCount
        if (total == 0) {
            return 0
        }
        val dominant = if (stats.lowCount >= stats.highCount) stats.lowCount else stats.highCount
        return (SCALE.toDouble() * dominant.toDouble() / total.toDouble()).roundToInt()
    }

    companion object {
        /** 空基线宿主。 */
        val Empty = SlipBimodalHost()
    }
}
