package io.legado.app.core.host.inkchromeoxide10

/**
 * 丹铬累加宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * 积分器口径：每次 Push 取 v = chrome * COEFFICIENT，acc += v；
 * 只要 acc >= OVERFLOW 就循环扣减 10000 并让 spillCount 加一（一次 push 可能连溢多次）。
 * scoreMilli 直接等于结转后的剩余 acc（0..9999）。
 */
class ChromeAccumulateHost {

    private var model: ChromeAccumulateModel = ChromeAccumulateModel()
    private val stats: ChromeAccumulateStats = ChromeAccumulateStats()
    private var lastValueMilli: Int = 0

    /** 对外只读快照；键序：lastValueMilli、accMilli、spillCount、scoreMilli 收尾。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "lastValueMilli" to lastValueMilli,
        "accMilli" to model.accMilli,
        "spillCount" to model.spillCount,
        "scoreMilli" to scoreMilli(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "chromeClampCount" to stats.chromeClampCount,
        "successCount" to stats.successCount,
    )

    /** 当前不可变状态。 */
    fun state(): ChromeAccumulateModel = model

    /** 投递一个事件；eventTotal 先记。 */
    fun dispatch(event: ChromeAccumulateEvent) {
        stats.eventTotal++
        when (event) {
            is ChromeAccumulateEvent.Push -> onPush(event.chrome)
            ChromeAccumulateEvent.Reset -> onReset()
        }
    }

    private fun onPush(raw: Int) {
        val clamped = raw.coerceIn(CHROME_MIN, CHROME_MAX)
        if (clamped != raw) {
            stats.chromeClampCount++
        }
        val valueMilli = raw * COEFFICIENT
        var acc = model.accMilli + valueMilli
        var spill = model.spillCount
        while (acc >= OVERFLOW) {
            acc -= OVERFLOW
            spill++
        }
        lastValueMilli = valueMilli
        commit(ChromeAccumulateModel(clamped, acc, spill))
    }

    private fun onReset() {
        if (model == ChromeAccumulateModel()) return
        lastValueMilli = 0
        commit(ChromeAccumulateModel(), reset = true)
    }

    private fun commit(next: ChromeAccumulateModel, reset: Boolean = false) {
        val unchanged = next == model
        if (unchanged && !reset) {
            return
        }
        stats.successCount++
        model = next
    }

    private fun scoreMilli(): Int = model.accMilli

    companion object {
        /** 空基线宿主。 */
        val Empty = ChromeAccumulateHost()
    }

    private val CHROME_MIN: Int = 0
    private val CHROME_MAX: Int = 10
    private val COEFFICIENT: Int = 600
    private val OVERFLOW: Int = 10000
}
