package io.legado.app.core.host.shelfabacus11

import kotlin.math.round

/** 说明：类体属性初始化要用它，const 只能放顶层。 */
private const val BEAD_MIN: Int = 0
private const val BEAD_MAX: Int = 24
private const val LIFT_MIN: Int = 0
private const val LIFT_MAX: Int = 16
private const val BEAD_WEIGHT: Double = 7000.0
private const val LIFT_WEIGHT: Double = 3000.0
private const val EMA_PREV_WEIGHT: Int = 3
private const val EMA_DIVISOR: Int = 4

/**
 * 算珠抬升宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * 机制：每次接受事件先由当前两字段算 sampleMilli（0..10000）；
 * ema 初始为空，首样本直接等于样本；之后 ema = (ema*3 + sample)/4，Int 除法向零截断
 * （样本恒非负，等价向下取整）。trend：首样本 0，之后样本与上一次样本比较，大 1、小 -1、等 0。
 * scoreMilli 即 emaMilli。
 */
class BeadLiftEmaHost {

    private var model: BeadLiftEmaModel = BeadLiftEmaModel()
    private val stats: BeadLiftEmaStats = BeadLiftEmaStats()
    private var prevSample: Int? = null
    private var hasEma: Boolean = false

    /** 对外只读快照；键序 sampleMilli、emaMilli、trend、scoreMilli。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "sampleMilli" to sampleMilli(model.bead, model.lift),
        "emaMilli" to model.emaMilli,
        "trend" to model.trend,
        "scoreMilli" to model.emaMilli,
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "successCount" to stats.successCount,
        "idempotentCount" to stats.idempotentCount,
        "clampedCount" to stats.clampedCount,
        "beadClampCount" to stats.beadClampCount,
        "liftClampCount" to stats.liftClampCount,
    )

    /** 当前不可变状态。 */
    fun state(): BeadLiftEmaModel = model

    /** 投递一个事件；eventTotal 先记。 */
    fun dispatch(event: BeadLiftEmaEvent) {
        stats.eventTotal++
        when (event) {
            is BeadLiftEmaEvent.Fit -> onFit(event.bead, event.lift)
            is BeadLiftEmaEvent.Widen -> onWiden(event.delta)
            is BeadLiftEmaEvent.Raise -> onRaise(event.delta)
            BeadLiftEmaEvent.Reset -> onReset()
        }
    }

    private fun onFit(rawBead: Int, rawLift: Int) {
        val newBead = rawBead.coerceIn(BEAD_MIN, BEAD_MAX)
        val newLift = rawLift.coerceIn(LIFT_MIN, LIFT_MAX)
        val beadClamped = newBead != rawBead
        val liftClamped = newLift != rawLift
        if (beadClamped) stats.beadClampCount++
        if (liftClamped) stats.liftClampCount++
        pushSample(newBead, newLift, clamped = beadClamped || liftClamped)
    }

    private fun onWiden(delta: Int) {
        val rawBead = model.bead + delta
        val newBead = rawBead.coerceIn(BEAD_MIN, BEAD_MAX)
        val clamped = newBead != rawBead
        if (clamped) stats.beadClampCount++
        pushSample(newBead, model.lift, clamped = clamped)
    }

    private fun onRaise(delta: Int) {
        val rawLift = model.lift + delta
        val newLift = rawLift.coerceIn(LIFT_MIN, LIFT_MAX)
        val clamped = newLift != rawLift
        if (clamped) stats.liftClampCount++
        pushSample(model.bead, newLift, clamped = clamped)
    }

    private fun pushSample(bead: Int, lift: Int, clamped: Boolean) {
        val sample = sampleMilli(bead, lift)
        val prev = prevSample
        val nextTrend = when {
            prev == null -> 0
            sample > prev -> 1
            sample < prev -> -1
            else -> 0
        }
        val nextEma = if (!hasEma) {
            sample
        } else {
            (model.emaMilli * EMA_PREV_WEIGHT + sample) / EMA_DIVISOR
        }
        val unchanged = bead == model.bead && lift == model.lift
        if (unchanged && !clamped && !hasEma) {
            stats.idempotentCount++
            return
        }
        stats.successCount++
        if (clamped) {
            stats.clampedCount++
        }
        prevSample = sample
        hasEma = true
        model = BeadLiftEmaModel(bead, lift, nextEma, nextTrend)
    }

    private fun onReset() {
        val wasEmpty = !hasEma && model.bead == 0 && model.lift == 0
        model = BeadLiftEmaModel()
        prevSample = null
        hasEma = false
        if (wasEmpty) {
            stats.idempotentCount++
        } else {
            stats.successCount++
        }
    }

    private fun sampleMilli(bead: Int, lift: Int): Int =
        round(
            BEAD_WEIGHT * bead / BEAD_MAX.toDouble() +
                LIFT_WEIGHT * lift / LIFT_MAX.toDouble(),
        ).toInt()

    companion object {
        /** 空基线宿主。 */
        val Empty = BeadLiftEmaHost()
    }
}
