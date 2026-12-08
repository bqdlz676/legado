package io.legado.app.core.host.shelfanthemion7

import kotlin.math.floor

/**
 * 花带卷须宿主：纯 JVM 纯函数式状态机。
 * 为什么无时钟无随机：状态迁移完全由事件序列决定，确定性可复算；
 * 不依赖 android、java.io、反射、线程与协程。
 */
class VoluteHost {

    private var model: VoluteModel = VoluteModel()
    private var stats: VoluteStats = VoluteStats()

    /** 对外只读快照；键序与 Model 字段声明顺序一致，scorePermille 收尾。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "band" to model.band,
        "scroll" to model.scroll,
        "denseBand" to if (model.denseBand) 1 else 0,
        "fullScroll" to if (model.fullScroll) 1 else 0,
        "scorePermille" to scorePermille(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "rejectedCount" to stats.rejectedCount,
        "clampedCount" to stats.clampedCount,
        "denseBandCount" to stats.denseBandCount,
        "fullScrollCount" to stats.fullScrollCount,
        "idempotentCount" to stats.idempotentCount,
        "successCount" to stats.successCount,
    )

    /** 综合花卷分：花带角占 0.35，卷须圈数占 0.65。 */
    fun score(): Double = 0.35 * (model.band / 360.0) + 0.65 * (model.scroll / 28.0)

    /** 当前不可变状态。 */
    fun state(): VoluteModel = model

    /** 投递一个事件；eventTotal 先记，拒绝路径只再加 rejectedCount。 */
    fun dispatch(event: VoluteEvent) {
        stats.eventTotal++
        when (event) {
            is VoluteEvent.Trace -> onTrace(event.band, event.scroll)
            is VoluteEvent.Grow -> onGrow(event.delta)
            is VoluteEvent.Curl -> onCurl(event.delta)
            VoluteEvent.Reset -> onReset()
        }
    }

    private fun onTrace(rawBand: Int, rawScroll: Int) {
        // 任一为负即拒绝，状态与其余计数不变。
        if (rawBand < 0 || rawScroll < 0) {
            stats.rejectedCount++
            return
        }
        val newBand = rawBand.coerceIn(BAND_MIN, BAND_MAX)
        val newScroll = rawScroll.coerceIn(SCROLL_MIN, SCROLL_MAX)
        val clamped = newBand != rawBand || newScroll != rawScroll
        // 守卫口径：band/scroll 本次都被改写，才各自回读对应 flag；未改写字段保留旧值。
        val bandSet = true
        val scrollSet = true
        val denseBand = if (bandSet) newBand >= DENSE_BAND_FLAG else model.denseBand
        val fullScroll = if (scrollSet) newScroll >= FULL_SCROLL_FLAG else model.fullScroll
        commit(VoluteModel(newBand, newScroll, denseBand, fullScroll), clamped, bandSet, scrollSet)
    }

    private fun onGrow(delta: Int) {
        val rawBand = model.band + delta
        val newBand = rawBand.coerceIn(BAND_MIN, BAND_MAX)
        val clamped = newBand != rawBand
        // scroll 本次未改写，fullScroll 必须保留旧值；band 改写后才回读 denseBand。
        val bandSet = true
        val scrollSet = false
        val denseBand = if (bandSet) newBand >= DENSE_BAND_FLAG else model.denseBand
        val fullScroll = model.fullScroll
        commit(VoluteModel(newBand, model.scroll, denseBand, fullScroll), clamped, bandSet, scrollSet)
    }

    private fun onCurl(delta: Int) {
        val rawScroll = model.scroll + delta
        val newScroll = rawScroll.coerceIn(SCROLL_MIN, SCROLL_MAX)
        val clamped = newScroll != rawScroll
        // band 本次未改写，denseBand 必须保留旧值；scroll 改写后才回读 fullScroll。
        val bandSet = false
        val scrollSet = true
        val denseBand = model.denseBand
        val fullScroll = if (scrollSet) newScroll >= FULL_SCROLL_FLAG else model.fullScroll
        commit(VoluteModel(model.band, newScroll, denseBand, fullScroll), clamped, bandSet, scrollSet)
    }

    private fun onReset() {
        commit(VoluteModel(), false, false, false)
    }

    private fun commit(next: VoluteModel, clamped: Boolean, bandSet: Boolean, scrollSet: Boolean) {
        val unchanged = next == model
        if (unchanged && !clamped) {
            stats.idempotentCount++
            return
        }
        stats.successCount++
        if (clamped) {
            stats.clampedCount++
        }
        if (bandSet && next.denseBand) {
            stats.denseBandCount++
        }
        if (scrollSet && next.fullScroll) {
            stats.fullScrollCount++
        }
        model = next
    }

    private fun scorePermille(): Int = floor(score() * 10000.0 + 0.5).toInt()

    companion object {
        /** 空基线宿主。 */
        val Empty = VoluteHost()

        // 为什么放在 companion：const 只允许顶层/命名对象/companion，类体实例属性不能加 const；
        // 这些是编译期边界常量，不随实例变化，收敛到 companion 既合法又不重复建字段。
        /** 花带角区间下界。 */
        private const val BAND_MIN: Int = 0
        /** 花带角区间上界。 */
        private const val BAND_MAX: Int = 360
        /** 卷须圈数区间下界。 */
        private const val SCROLL_MIN: Int = 0
        /** 卷须圈数区间上界。 */
        private const val SCROLL_MAX: Int = 28
        /** 密花带判定线：band >= 288 置 denseBand（latch）。 */
        private const val DENSE_BAND_FLAG: Int = 288
        /** 满卷须判定线：scroll >= 24 置 fullScroll（latch）。 */
        private const val FULL_SCROLL_FLAG: Int = 24
    }
}
