package io.legado.app.core.host.inkchromeoxide13

import kotlin.math.roundToInt

// 域内边界与统计系数：const 只允许出现在顶层 / 命名对象 / companion，
// 不能挂在类实例作用域；这些常量仅此文件使用，故提为顶层 private const。
private const val CHROME_MIN: Int = 0
private const val CHROME_MAX: Int = 10
private const val SAMPLE_STEP: Int = 1000
private const val LOW_BOUNDARY: Int = 5000
private const val SCALE: Int = 10000

/**
 * 铬粉双峰宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * 双峰口径：每次 Push 先用钳后铬粉算样本毫秒（chrome * 1000），样本 < 5000
 * 计 lowCount，否则计 highCount（等于 5000 算高）；dominanceMilli 由两侧计数的
 * 较多者占比决定，scoreMilli 与 dominanceMilli 同值。
 */
class ChromeBimodalHost {

    private var model: ChromeBimodalModel = ChromeBimodalModel()
    private val stats: ChromeBimodalStats = ChromeBimodalStats()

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
        "chromeClampCount" to stats.chromeClampCount,
        "successCount" to stats.successCount,
    )

    /** 当前不可变状态。 */
    fun state(): ChromeBimodalModel = model

    /** 投递一个事件；eventTotal 先记，再按事件族分派。 */
    fun dispatch(event: ChromeBimodalEvent) {
        stats.eventTotal++
        when (event) {
            is ChromeBimodalEvent.Push -> onPush(event.chrome)
            ChromeBimodalEvent.Reset -> onReset()
        }
    }

    private fun onPush(rawChrome: Int) {
        val newChrome = rawChrome.coerceIn(CHROME_MIN, CHROME_MAX)
        val clamped = newChrome != rawChrome
        if (clamped) {
            stats.chromeClampCount++
        }
        // 守卫：一律用钳后的值算样本毫秒，再落侧。
        val sample = sampleMilli(newChrome)
        if (sample < LOW_BOUNDARY) {
            stats.lowCount++
        } else {
            stats.highCount++
        }
        val unchanged = newChrome == model.chrome
        if (!unchanged || clamped) {
            stats.successCount++
        }
        model = ChromeBimodalModel(newChrome)
    }

    private fun onReset() {
        val unchanged = model.chrome == CHROME_MIN && stats.lowCount == 0 && stats.highCount == 0
        stats.lowCount = 0
        stats.highCount = 0
        model = ChromeBimodalModel()
        if (!unchanged) {
            stats.successCount++
        }
    }

    private fun sampleMilli(chrome: Int): Int = chrome * SAMPLE_STEP

    private fun sampleMilli(): Int = sampleMilli(model.chrome)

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
        val Empty = ChromeBimodalHost()
    }
}
