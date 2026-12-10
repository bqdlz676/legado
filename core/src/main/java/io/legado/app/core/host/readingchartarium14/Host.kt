package io.legado.app.core.host.readingchartarium14

// 域内阈值与翻转计分系数：const 只允许出现在顶层 / 命名对象 / companion，
// 不能挂在类实例作用域；这些常量仅此文件使用，故提为顶层 private const。
private const val SHEETS_MIN: Int = 0
private const val SHEETS_MAX: Int = 40
private const val WINDOW_SIZE: Int = 3
private const val FLIP_POINT: Int = 2500
private const val SCORE_CAP: Int = 10000

/**
 * 图册曲率翻转宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * 窗口保留最近 3 条样本；凑够 3 条时算 d1（最新-次新）、d2（次新-最旧），
 * 两者符号相反且都非 0 记一次翻转并累加 flipCount，否则本次 flip=0。
 * scoreMilli = min(10000, flipCount * 2500)，reset() 清窗口与 flipCount。
 */
class SheetCurvatureHost {

    private var model: SheetCurvatureModel = SheetCurvatureModel()
    private val stats: SheetCurvatureStats = SheetCurvatureStats()
    private val window: MutableList<Int> = mutableListOf()

    /** 对外只读快照；键序与判据一致：lastValue、flip、flipCount，scoreMilli 收尾。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "lastValue" to model.sheets,
        "flip" to model.flip,
        "flipCount" to model.flipCount,
        "scoreMilli" to scoreMilli(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "sheetsClampCount" to stats.sheetsClampCount,
        "successCount" to stats.successCount,
        "idempotentCount" to stats.idempotentCount,
    )

    /** 翻转分：累计翻转次数 × 2500，上限 10000 截断。 */
    fun scoreMilli(): Int = minOf(SCORE_CAP, model.flipCount * FLIP_POINT)

    /** 当前不可变状态。 */
    fun state(): SheetCurvatureModel = model

    /** 投递一个事件；eventTotal 先记。 */
    fun dispatch(event: SheetCurvatureEvent) {
        stats.eventTotal++
        when (event) {
            is SheetCurvatureEvent.Fit -> onFit(event.sheets)
            SheetCurvatureEvent.Reset -> onReset()
        }
    }

    private fun onFit(raw: Int) {
        val clampedValue = raw.coerceIn(SHEETS_MIN, SHEETS_MAX)
        val clamped = clampedValue != raw
        if (clamped) {
            stats.sheetsClampCount++
        }
        // 守卫：幂等判定在入窗前完成，样本值未变且无钳制才记幂等。
        val unchanged = clampedValue == model.sheets && !clamped
        pushSample(clampedValue)
        if (unchanged) {
            stats.idempotentCount++
            return
        }
        stats.successCount++
    }

    private fun pushSample(value: Int) {
        window.add(value)
        if (window.size > WINDOW_SIZE) {
            window.removeAt(0)
        }
        val flip = computeFlip()
        val nextCount = model.flipCount + flip
        model = SheetCurvatureModel(value, flip, nextCount)
    }

    private fun computeFlip(): Int {
        if (window.size < WINDOW_SIZE) {
            return 0
        }
        val oldest = window[0]
        val middle = window[1]
        val newest = window[2]
        val d1 = newest - middle
        val d2 = middle - oldest
        val upThenDown = d1 < 0 && d2 > 0
        val downThenUp = d1 > 0 && d2 < 0
        return if (upThenDown || downThenUp) 1 else 0
    }

    private fun onReset() {
        val unchanged = window.isEmpty() && model.flipCount == 0 && model.sheets == 0
        window.clear()
        model = SheetCurvatureModel()
        if (unchanged) {
            stats.idempotentCount++
            return
        }
        stats.successCount++
    }

    companion object {
        /** 空基线宿主。 */
        val Empty = SheetCurvatureHost()
    }
}
