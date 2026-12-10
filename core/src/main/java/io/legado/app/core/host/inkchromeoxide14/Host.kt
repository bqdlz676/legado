package io.legado.app.core.host.inkchromeoxide14

// 域内边界与窗口/得分系数：const 只允许出现在顶层 / 命名对象 / companion，
// 不能挂在类实例作用域；这些常量仅此文件使用，故提为顶层 private const。
private const val CHALK_MIN: Int = 0
private const val CHALK_MAX: Int = 9
private const val WINDOW_MAX: Int = 5
private const val SCORE_UNIT: Int = 2000

/**
 * 铬墨单调段宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * 窗口维护最多 5 条原始样本；每步扫窗口求最长严格递增连续段 runLen，
 * scoreMilli = runLen * 2000；Reset 清空窗口。越界值先钳制再入窗。
 */
class ChromeMonotonicHost {

    private var model: ChromeMonotonicModel = ChromeMonotonicModel()
    private val stats: ChromeMonotonicStats = ChromeMonotonicStats()
    private val window: MutableList<Int> = mutableListOf()

    /** 对外只读快照；键序与 Model 字段声明顺序一致。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "lastValue" to model.lastValue,
        "runLen" to model.runLen,
        "windowCount" to model.windowCount,
        "scoreMilli" to model.scoreMilli,
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "chalkClampCount" to stats.chalkClampCount,
        "idempotentCount" to stats.idempotentCount,
        "successCount" to stats.successCount,
    )

    /** 当前不可变状态。 */
    fun state(): ChromeMonotonicModel = model

    /** 投递一个事件；eventTotal 先记，再分派到对应私有处理。 */
    fun dispatch(event: ChromeMonotonicEvent) {
        stats.eventTotal++
        when (event) {
            is ChromeMonotonicEvent.Push -> onPush(event.chalk)
            ChromeMonotonicEvent.Reset -> onReset()
        }
    }

    private fun onPush(raw: Int) {
        val clamped = raw.coerceIn(CHALK_MIN, CHALK_MAX)
        if (clamped != raw) {
            stats.chalkClampCount++
        }
        window.add(clamped)
        if (window.size > WINDOW_MAX) {
            window.removeAt(0)
        }
        val runLen = longestRunLen(window)
        val next = ChromeMonotonicModel(
            lastValue = clamped,
            runLen = runLen,
            windowCount = window.size,
            scoreMilli = runLen * SCORE_UNIT,
        )
        stats.successCount++
        model = next
    }

    private fun onReset() {
        val wasEmpty = window.isEmpty()
        window.clear()
        model = ChromeMonotonicModel()
        if (wasEmpty) {
            stats.idempotentCount++
        } else {
            stats.successCount++
        }
    }

    /** 扫窗口求最长严格递增连续段；空窗口按口径返回 1。 */
    private fun longestRunLen(values: List<Int>): Int {
        if (values.isEmpty()) {
            return 1
        }
        var best = 1
        var current = 1
        for (index in 1 until values.size) {
            if (values[index] > values[index - 1]) {
                current++
                if (current > best) {
                    best = current
                }
            } else {
                current = 1
            }
        }
        return best
    }

    companion object {
        /** 空基线宿主。 */
        val Empty = ChromeMonotonicHost()
    }
}
