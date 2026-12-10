package io.legado.app.core.host.inkchromeoxide15

import kotlin.math.roundToInt

// 域内上下界与乘积量纲：const 只允许出现在顶层 / 命名对象 / companion，
// 不能挂在类实例作用域；这些常量仅此文件使用，故提为顶层 private const。
private const val CHROME_MIN: Int = 0
private const val CHROME_MAX: Int = 10
private const val BODY_MIN: Int = 0
private const val BODY_MAX: Int = 5
private const val SCORE_SCALE: Double = 10000.0

/**
 * 铬面乘积宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * 双因子乘积：chrome、body 各自除以自身上界得到 0..1 比值，相乘再乘量纲取整；
 * 越界入参先钳到域内，用钳后的值参与乘积，并分别累加钳制计数。
 * Reset 把 pushCount、两个钳制计数与最近值全部清零。
 */
class ChromeBodyProductHost {

    private var model: ChromeBodyProductModel = ChromeBodyProductModel()
    private val stats: ChromeBodyProductStats = ChromeBodyProductStats()

    /** 对外只读快照；键序固定为 scoreMilli、pushCount、两个最近钳制标记。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "scoreMilli" to scoreMilli(),
        "pushCount" to stats.pushCount,
        "lastChromeClamped" to if (model.chromeClamped) 1 else 0,
        "lastBodyClamped" to if (model.bodyClamped) 1 else 0,
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "pushCount" to stats.pushCount,
        "chromeClampCount" to stats.chromeClampCount,
        "bodyClampCount" to stats.bodyClampCount,
    )

    /** 当前乘积分：两因子比值相乘后乘量纲，四舍五入为整数毫分。 */
    fun scoreMilli(): Int = roundScore(model.chrome, model.body)

    /** 当前不可变状态。 */
    fun state(): ChromeBodyProductModel = model

    /** 投递一个事件；Push 累加计数，Reset 全量归零。 */
    fun dispatch(event: ChromeBodyProductEvent) {
        when (event) {
            is ChromeBodyProductEvent.Push -> onPush(event.chrome, event.body)
            ChromeBodyProductEvent.Reset -> onReset()
        }
    }

    private fun onPush(rawChrome: Int, rawBody: Int) {
        val newChrome = rawChrome.coerceIn(CHROME_MIN, CHROME_MAX)
        val newBody = rawBody.coerceIn(BODY_MIN, BODY_MAX)
        val chromeClamped = newChrome != rawChrome
        val bodyClamped = newBody != rawBody
        if (chromeClamped) {
            stats.chromeClampCount++
        }
        if (bodyClamped) {
            stats.bodyClampCount++
        }
        stats.pushCount++
        model = ChromeBodyProductModel(newChrome, newBody, chromeClamped, bodyClamped)
    }

    private fun onReset() {
        model = ChromeBodyProductModel()
        stats.pushCount = 0
        stats.chromeClampCount = 0
        stats.bodyClampCount = 0
    }

    private fun roundScore(chrome: Int, body: Int): Int {
        val chromeRatio = chrome.toDouble() / CHROME_MAX.toDouble()
        val bodyRatio = body.toDouble() / BODY_MAX.toDouble()
        return (SCORE_SCALE * chromeRatio * bodyRatio).roundToInt()
    }

    companion object {
        /** 空基线宿主。 */
        val Empty = ChromeBodyProductHost()
    }
}
