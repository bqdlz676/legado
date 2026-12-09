package io.legado.app.core.host.readingpinax6

import kotlin.math.round

/** 域内边界与分段阈值：const 只能放顶层（类体内 const val 非法、实例属性前向引用非法），仅此文件使用。 */
private const val SLIPS_MIN: Int = 0
private const val SLIPS_MAX: Int = 36
private const val GAP_MIN: Int = 0
private const val GAP_MAX: Int = 10
private const val GAP_SPLIT: Int = 6

/**
 * 简牍签条宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * 签条按满量程线性归一化；间距分两段折算：gap<=6 走线性段，6 以上以减半斜率
 * 补到满值。按 0.6 / 0.4 权重加权合成；守卫口径：本次被改写的字段按新值参与合成，
 * 未改写字段沿用当前值。
 */
class SlipStepHost {

    private var model: SlipStepModel = SlipStepModel()
    private val stats: SlipStepStats = SlipStepStats()

    /** 对外只读快照；键序与 Model 字段声明顺序一致，scoreMilli 收尾。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "slipsMilli" to slipsMilli(),
        "gapStepMilli" to gapStepMilli(),
        "scoreMilli" to scoreMilli(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "slipsClampCount" to stats.slipsClampCount,
        "gapClampCount" to stats.gapClampCount,
        "idempotentCount" to stats.idempotentCount,
        "successCount" to stats.successCount,
    )

    /** 间距归一化量：gap<=6 线性段，6 以上折半斜率补到满值。 */
    fun stepGap(gap: Int): Double =
        if (gap <= GAP_SPLIT) {
            gap / 6.0 * 0.6
        } else {
            0.6 + (gap - GAP_SPLIT) / 4.0 * 0.4
        }

    /** 综合分（未取整双精度）：签条权重 0.6、间距权重 0.4，归一化到万分制前合成。 */
    fun score(): Double =
        10000.0 * (0.6 * model.slips / SLIPS_MAX.toDouble() + 0.4 * stepGap(model.gap))

    /** 当前不可变状态。 */
    fun state(): SlipStepModel = model

    /** 投递一个事件；eventTotal 先记。 */
    fun dispatch(event: SlipStepEvent) {
        stats.eventTotal++
        when (event) {
            is SlipStepEvent.Fit -> onFit(event.slips, event.gap)
            is SlipStepEvent.ShiftSlips -> onShiftSlips(event.delta)
            is SlipStepEvent.ShiftGap -> onShiftGap(event.delta)
            SlipStepEvent.Reset -> onReset()
        }
    }

    private fun onFit(rawSlips: Int, rawGap: Int) {
        val newSlips = rawSlips.coerceIn(SLIPS_MIN, SLIPS_MAX)
        val newGap = rawGap.coerceIn(GAP_MIN, GAP_MAX)
        val slipsClamped = newSlips != rawSlips
        val gapClamped = newGap != rawGap
        commit(
            SlipStepModel(newSlips, newGap),
            slipsClamped,
            gapClamped,
        )
    }

    private fun onShiftSlips(delta: Int) {
        val rawSlips = model.slips + delta
        val newSlips = rawSlips.coerceIn(SLIPS_MIN, SLIPS_MAX)
        commit(
            SlipStepModel(newSlips, model.gap),
            slipsClamped = newSlips != rawSlips,
            gapClamped = false,
        )
    }

    private fun onShiftGap(delta: Int) {
        val rawGap = model.gap + delta
        val newGap = rawGap.coerceIn(GAP_MIN, GAP_MAX)
        commit(
            SlipStepModel(model.slips, newGap),
            slipsClamped = false,
            gapClamped = newGap != rawGap,
        )
    }

    private fun onReset() {
        commit(SlipStepModel(), slipsClamped = false, gapClamped = false)
    }

    private fun commit(next: SlipStepModel, slipsClamped: Boolean, gapClamped: Boolean) {
        val unchanged = next == model
        if (unchanged && !slipsClamped && !gapClamped) {
            stats.idempotentCount++
            return
        }
        stats.successCount++
        if (slipsClamped) {
            stats.slipsClampCount++
        }
        if (gapClamped) {
            stats.gapClampCount++
        }
        model = next
    }

    private fun slipsMilli(): Int = round(model.slips / SLIPS_MAX.toDouble() * 10000.0).toInt()

    private fun gapStepMilli(): Int = round(stepGap(model.gap) * 10000.0).toInt()

    private fun scoreMilli(): Int = round(score()).toInt()

    companion object {
        /** 空基线宿主。 */
        val Empty = SlipStepHost()
    }
}
