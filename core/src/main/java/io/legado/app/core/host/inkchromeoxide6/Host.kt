package io.legado.app.core.host.inkchromeoxide6

import kotlin.math.round

/** 说明：类体属性初始化要用它，const 只能放顶层。 */
private const val CHROME_MIN: Int = 0
private const val CHROME_MAX: Int = 10
private const val BODY_MIN: Int = 0
private const val BODY_MAX: Int = 5

/**
 * 铬面胎体宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * 两个字段各按满量程线性归一化，按 0.55 / 0.45 权重加权合成；守卫口径：
 * 本次被改写的字段按新值参与合成，未改写字段沿用当前值。
 */
class ChromeBodyHost {

    private var model: ChromeBodyModel = ChromeBodyModel()
    private val stats: ChromeBodyStats = ChromeBodyStats()

    /** 对外只读快照；键序与 Model 字段声明顺序一致，scoreMilli 收尾。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "chromeMilli" to chromeMilli(),
        "bodyMilli" to bodyMilli(),
        "scoreMilli" to scoreMilli(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "chromeClampCount" to stats.chromeClampCount,
        "bodyClampCount" to stats.bodyClampCount,
        "idempotentCount" to stats.idempotentCount,
        "successCount" to stats.successCount,
    )

    /** 综合分（未取整双精度）：铬面权重 0.55、胎体权重 0.45，归一化到万分制前合成。 */
    fun score(): Double =
        10000.0 * (0.55 * model.chrome / CHROME_MAX.toDouble() + 0.45 * model.body / BODY_MAX.toDouble())

    /** 当前不可变状态。 */
    fun state(): ChromeBodyModel = model

    /** 投递一个事件；eventTotal 先记。 */
    fun dispatch(event: ChromeBodyEvent) {
        stats.eventTotal++
        when (event) {
            is ChromeBodyEvent.Fit -> onFit(event.chrome, event.body)
            is ChromeBodyEvent.ShiftChrome -> onShiftChrome(event.delta)
            is ChromeBodyEvent.ShiftBody -> onShiftBody(event.delta)
            ChromeBodyEvent.Reset -> onReset()
        }
    }

    private fun onFit(rawChrome: Int, rawBody: Int) {
        val newChrome = rawChrome.coerceIn(CHROME_MIN, CHROME_MAX)
        val newBody = rawBody.coerceIn(BODY_MIN, BODY_MAX)
        val chromeClamped = newChrome != rawChrome
        val bodyClamped = newBody != rawBody
        commit(
            ChromeBodyModel(newChrome, newBody),
            chromeClamped,
            bodyClamped,
        )
    }

    private fun onShiftChrome(delta: Int) {
        val rawChrome = model.chrome + delta
        val newChrome = rawChrome.coerceIn(CHROME_MIN, CHROME_MAX)
        commit(
            ChromeBodyModel(newChrome, model.body),
            chromeClamped = newChrome != rawChrome,
            bodyClamped = false,
        )
    }

    private fun onShiftBody(delta: Int) {
        val rawBody = model.body + delta
        val newBody = rawBody.coerceIn(BODY_MIN, BODY_MAX)
        commit(
            ChromeBodyModel(model.chrome, newBody),
            chromeClamped = false,
            bodyClamped = newBody != rawBody,
        )
    }

    private fun onReset() {
        commit(ChromeBodyModel(), chromeClamped = false, bodyClamped = false)
    }

    private fun commit(next: ChromeBodyModel, chromeClamped: Boolean, bodyClamped: Boolean) {
        val unchanged = next == model
        if (unchanged && !chromeClamped && !bodyClamped) {
            stats.idempotentCount++
            return
        }
        stats.successCount++
        if (chromeClamped) {
            stats.chromeClampCount++
        }
        if (bodyClamped) {
            stats.bodyClampCount++
        }
        model = next
    }

    private fun chromeMilli(): Int = round(model.chrome / CHROME_MAX.toDouble() * 10000.0).toInt()

    private fun bodyMilli(): Int = round(model.body / BODY_MAX.toDouble() * 10000.0).toInt()

    private fun scoreMilli(): Int = round(score()).toInt()

    companion object {
        /** 空基线宿主。 */
        val Empty = ChromeBodyHost()
    }
}
