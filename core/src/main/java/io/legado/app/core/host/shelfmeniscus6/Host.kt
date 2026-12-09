package io.legado.app.core.host.shelfmeniscus6

import kotlin.math.floor

/** 域内边界与滞回阈值/系数：const 只能放顶层（类体内 const val 非法、实例属性前向引用非法），仅此文件使用。 */
private const val SPAN_MIN: Int = 0
private const val SPAN_MAX: Int = 20
private const val RISE_MIN: Int = 0
private const val RISE_MAX: Int = 14
private const val BROAD_ON: Int = 180
private const val BROAD_OFF: Int = 120
private const val STEEP_RISE_FACTOR: Int = 5
private const val STEEP_SPAN_ON_FACTOR: Int = 3
private const val STEEP_SPAN_OFF_FACTOR: Int = 2

/**
 * 跨距拱起滞回宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * 机制为滞回开关：每个 flag 记忆上一状态。当前为真且命中回落条件才转假；
 * 当前为假且命中置真条件才转真；落在两条阈值之间则保持原状态不变。
 * 越界入参钳制到域内并分别累加 spanClampCount / riseClampCount，不抛异常。
 */
class SpanRiseHysteresisHost {

    private var model: SpanRiseHysteresisModel = SpanRiseHysteresisModel()
    private val stats: SpanRiseHysteresisStats = SpanRiseHysteresisStats()

    /** 对外只读快照；键序与 Model 字段声明顺序一致，scoreMilli 收尾。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "spanMilli" to model.span,
        "riseMilli" to model.rise,
        "broadFlag" to if (model.broad) 1 else 0,
        "steepFlag" to if (model.steep) 1 else 0,
        "scoreMilli" to scoreMilli(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "spanClampCount" to stats.spanClampCount,
        "riseClampCount" to stats.riseClampCount,
        "broadCount" to stats.broadCount,
        "steepCount" to stats.steepCount,
        "idempotentCount" to stats.idempotentCount,
        "successCount" to stats.successCount,
    )

    /** 综合跨距拱起分：跨距 4000、拱起 3000，两个滞回 flag 各 1500。 */
    fun score(): Double =
        4000.0 * (model.span / 20.0) + 3000.0 * (model.rise / 14.0) +
            1500.0 * (if (model.broad) 1.0 else 0.0) +
            1500.0 * (if (model.steep) 1.0 else 0.0)

    /** 当前不可变状态。 */
    fun state(): SpanRiseHysteresisModel = model

    /** 投递一组跨距/拱起读数；先钳制域内，再按滞回规则迁移两个 flag。 */
    fun push(span: Int, rise: Int) {
        stats.eventTotal++
        val newSpan = span.coerceIn(SPAN_MIN, SPAN_MAX)
        val newRise = rise.coerceIn(RISE_MIN, RISE_MAX)
        if (newSpan != span) {
            stats.spanClampCount++
        }
        if (newRise != rise) {
            stats.riseClampCount++
        }
        val product = newSpan * newRise
        val broad = nextFlag(
            current = model.broad,
            onHit = product >= BROAD_ON,
            offHit = product < BROAD_OFF,
        )
        val steep = nextFlag(
            current = model.steep,
            onHit = 5 * newRise >= 3 * newSpan,
            offHit = 5 * newRise < 2 * newSpan,
        )
        commit(
            SpanRiseHysteresisModel(newSpan, newRise, broad, steep),
            clamped = newSpan != span || newRise != rise,
        )
    }

    /** 回到全零初始态：两个 flag 一并清零，全部计数归零。 */
    fun reset() {
        model = SpanRiseHysteresisModel()
        stats.eventTotal = 0
        stats.spanClampCount = 0
        stats.riseClampCount = 0
        stats.broadCount = 0
        stats.steepCount = 0
        stats.idempotentCount = 0
        stats.successCount = 0
    }

    private fun commit(next: SpanRiseHysteresisModel, clamped: Boolean) {
        val unchanged = next == model && !clamped
        if (unchanged) {
            stats.idempotentCount++
            return
        }
        stats.successCount++
        if (next.broad) {
            stats.broadCount++
        }
        if (next.steep) {
            stats.steepCount++
        }
        model = next
    }

    private fun nextFlag(current: Boolean, onHit: Boolean, offHit: Boolean): Boolean =
        when {
            current && offHit -> false
            !current && onHit -> true
            else -> current
        }

    private fun scoreMilli(): Int = floor(score() + 0.5).toInt()

    companion object {
        /** 空基线宿主。 */
        val Empty = SpanRiseHysteresisHost()
    }
}
