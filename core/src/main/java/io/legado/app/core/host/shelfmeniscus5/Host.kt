package io.legado.app.core.host.shelfmeniscus5

import kotlin.math.floor

// 域内阈值与交叉相乘系数：const 只允许出现在顶层 / 命名对象 / companion，
// 不能挂在类实例作用域；这些常量仅此文件使用，故提为顶层 private const。
private const val SPAN_MIN: Int = 0
private const val SPAN_MAX: Int = 24
private const val RISE_MIN: Int = 0
private const val RISE_MAX: Int = 16
private const val BROAD_THRESHOLD: Int = 240
private const val STEEP_RISE_FACTOR: Int = 5
private const val STEEP_SPAN_FACTOR: Int = 3

/**
 * 液面跨距宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * 两个派生 flag 均由乘积/交叉相乘决定；守卫口径：本次跨距或拱起被改写
 * （spanSet || riseSet）才回读，回读用新值与未改写字段的当前值，禁止拼旧值。
 * score 只由两个数值决定。
 */
class SpanRiseHost {

    private var model: SpanRiseModel = SpanRiseModel()
    private val stats: SpanRiseStats = SpanRiseStats()

    /** 对外只读快照；键序与 Model 字段声明顺序一致，scorePermille 收尾。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "span" to model.span,
        "rise" to model.rise,
        "broad" to if (model.broad) 1 else 0,
        "steep" to if (model.steep) 1 else 0,
        "scorePermille" to scorePermille(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "rejectedCount" to stats.rejectedCount,
        "clampedCount" to stats.clampedCount,
        "broadCount" to stats.broadCount,
        "steepCount" to stats.steepCount,
        "idempotentCount" to stats.idempotentCount,
        "successCount" to stats.successCount,
    )

    /** 综合跨距分：跨距 0.5，拱起 0.5。 */
    fun score(): Double =
        0.5 * (model.span / 24.0) + 0.5 * (model.rise / 16.0)

    /** 当前不可变状态。 */
    fun state(): SpanRiseModel = model

    /** 投递一个事件；eventTotal 先记，拒绝路径只再加 rejectedCount。 */
    fun dispatch(event: SpanRiseEvent) {
        stats.eventTotal++
        when (event) {
            is SpanRiseEvent.Fit -> onFit(event.span, event.rise)
            is SpanRiseEvent.Widen -> onWiden(event.delta)
            is SpanRiseEvent.Raise -> onRaise(event.delta)
            SpanRiseEvent.Reset -> onReset()
        }
    }

    private fun onFit(rawSpan: Int, rawRise: Int) {
        if (rawSpan < 0 || rawRise < 0) {
            stats.rejectedCount++
            return
        }
        val newSpan = rawSpan.coerceIn(SPAN_MIN, SPAN_MAX)
        val newRise = rawRise.coerceIn(RISE_MIN, RISE_MAX)
        val clamped = newSpan != rawSpan || newRise != rawRise
        // 守卫：两字段本次都改写，两个乘积 flag 都按新值回读。
        val broad = newSpan * newRise >= BROAD_THRESHOLD
        val steep = newRise * STEEP_RISE_FACTOR >= newSpan * STEEP_SPAN_FACTOR
        commit(
            SpanRiseModel(newSpan, newRise, broad, steep),
            clamped,
            spanSet = true,
            riseSet = true,
        )
    }

    private fun onWiden(delta: Int) {
        val rawSpan = model.span + delta
        val newSpan = rawSpan.coerceIn(SPAN_MIN, SPAN_MAX)
        val clamped = newSpan != rawSpan
        // 守卫：span 改写即回读；rise 未改写，沿用当前 rise 参与乘积。
        val broad = newSpan * model.rise >= BROAD_THRESHOLD
        val steep = model.rise * STEEP_RISE_FACTOR >= newSpan * STEEP_SPAN_FACTOR
        commit(
            SpanRiseModel(newSpan, model.rise, broad, steep),
            clamped,
            spanSet = true,
            riseSet = false,
        )
    }

    private fun onRaise(delta: Int) {
        val rawRise = model.rise + delta
        val newRise = rawRise.coerceIn(RISE_MIN, RISE_MAX)
        val clamped = newRise != rawRise
        // 守卫：rise 改写即回读；span 未改写，沿用当前 span 参与乘积。
        val broad = model.span * newRise >= BROAD_THRESHOLD
        val steep = newRise * STEEP_RISE_FACTOR >= model.span * STEEP_SPAN_FACTOR
        commit(
            SpanRiseModel(model.span, newRise, broad, steep),
            clamped,
            spanSet = false,
            riseSet = true,
        )
    }

    private fun onReset() {
        commit(SpanRiseModel(), clamped = false, spanSet = false, riseSet = false)
    }

    private fun commit(
        next: SpanRiseModel,
        clamped: Boolean,
        spanSet: Boolean,
        riseSet: Boolean,
    ) {
        // 幂等口径：数值字段未改写且未钳制即落幂等；派生 flag 不参与等值判定。
        val unchanged = next.span == model.span && next.rise == model.rise && !clamped
        if (unchanged) {
            stats.idempotentCount++
            return
        }
        stats.successCount++
        if (clamped) {
            stats.clampedCount++
        }
        if ((spanSet || riseSet) && next.broad) {
            stats.broadCount++
        }
        if ((spanSet || riseSet) && next.steep) {
            stats.steepCount++
        }
        model = next
    }

    private fun scorePermille(): Int = floor(score() * 10000.0 + 0.5).toInt()

    companion object {
        /** 空基线宿主。 */
        val Empty = SpanRiseHost()
    }
}
