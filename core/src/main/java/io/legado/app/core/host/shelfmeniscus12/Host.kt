package io.legado.app.core.host.shelfmeniscus12

import kotlin.math.max
import kotlin.math.round

// 域内区间与饱和阈值：const 只允许出现在顶层 / 命名对象 / companion，
// 不能挂在类实例作用域；这些常量仅此文件使用，故提为顶层 private const。
private const val SPAN_MIN: Int = 0
private const val SPAN_MAX: Int = 20
private const val SAMPLE_FULL: Int = 10000
private const val SAMPLE_DENOMINATOR: Int = 20
private const val SCORE_STEP: Int = 1000

/**
 * 跨距饱和宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * 饱和口径：每次 push 先按钳后跨距算 sampleMilli；样本等于 0 或满值 10000
 * 都算一次边界饱和（satCount +1），中间值不计；scoreMilli 随 satCount 线性
 * 下降，低于 0 截到 0。Reset 把 satCount 与 score 一并归零。
 */
class SpanSaturationHost {

    private var model: SpanSaturationModel = SpanSaturationModel()
    private val stats: SpanSaturationStats = SpanSaturationStats()

    /** 对外只读快照；键序固定 sampleMilli、satCount、scoreMilli。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "sampleMilli" to sampleMilli(),
        "satCount" to stats.satCount,
        "scoreMilli" to scoreMilli(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "successCount" to stats.successCount,
        "idempotentCount" to stats.idempotentCount,
        "spanClampCount" to stats.spanClampCount,
    )

    /** 当前不可变状态。 */
    fun state(): SpanSaturationModel = model

    /** 投递一个事件；eventTotal 先记，饱和判定在接受路径内完成。 */
    fun dispatch(event: SpanSaturationEvent) {
        stats.eventTotal++
        when (event) {
            is SpanSaturationEvent.Fit -> onFit(event.span)
            is SpanSaturationEvent.Shift -> onShift(event.delta)
            SpanSaturationEvent.Reset -> onReset()
        }
    }

    private fun onFit(raw: Int) {
        val next = raw.coerceIn(SPAN_MIN, SPAN_MAX)
        commit(next, clamped = next != raw)
    }

    private fun onShift(delta: Int) {
        val raw = model.span + delta
        val next = raw.coerceIn(SPAN_MIN, SPAN_MAX)
        commit(next, clamped = next != raw)
    }

    private fun onReset() {
        val wasEmpty = model.span == SPAN_MIN
        model = SpanSaturationModel()
        stats.satCount = 0
        if (wasEmpty) {
            stats.idempotentCount++
        } else {
            stats.successCount++
        }
    }

    private fun commit(nextSpan: Int, clamped: Boolean) {
        val sample = sampleOf(nextSpan)
        // 两端边界都计饱和：落 0 与顶到满值同属样本贴边。
        if (sample == 0 || sample == SAMPLE_FULL) {
            stats.satCount++
        }
        val unchanged = nextSpan == model.span
        if (unchanged && !clamped) {
            stats.idempotentCount++
            return
        }
        stats.successCount++
        if (clamped) {
            stats.spanClampCount++
        }
        model = SpanSaturationModel(nextSpan)
    }

    private fun sampleOf(span: Int): Int =
        round(SAMPLE_FULL.toDouble() * span / SAMPLE_DENOMINATOR.toDouble()).toInt()

    private fun sampleMilli(): Int = sampleOf(model.span)

    private fun scoreMilli(): Int = max(0, SAMPLE_FULL - stats.satCount * SCORE_STEP)

    companion object {
        /** 空基线宿主。 */
        val Empty = SpanSaturationHost()
    }
}
