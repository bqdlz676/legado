package io.legado.app.core.host.shelfmeniscus3

import kotlin.math.floor

/**
 * 液面弯度宿主：纯 JVM 纯函数式状态机。
 *
 * 为什么无时钟无随机：状态迁移完全由事件序列决定，确定性可复算；
 * 不依赖平台类型、文件 IO、反射、线程与协程。
 */
class RimHost {

    private var model: RimModel = RimModel()
    private val stats: RimStats = RimStats()

    /** 对外只读快照；键序与 Model 字段声明顺序一致，scorePermille 收尾。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "rim" to model.rim,
        "bow" to model.bow,
        "sharp" to if (model.sharp) 1 else 0,
        "bowed" to if (model.bowed) 1 else 0,
        "scorePermille" to scorePermille(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "rejectedCount" to stats.rejectedCount,
        "clampedCount" to stats.clampedCount,
        "sharpCount" to stats.sharpCount,
        "bowedCount" to stats.bowedCount,
        "idempotentCount" to stats.idempotentCount,
        "successCount" to stats.successCount,
    )

    /** 综合弯度分：边缘权重 0.55，弯度权重 0.45。 */
    fun score(): Double = WEIGHT_RIM * (model.rim / RIM_MAX.toDouble()) + WEIGHT_BOW * (model.bow / BOW_MAX.toDouble())

    /** 当前不可变状态。 */
    fun state(): RimModel = model

    /** 投递一个事件；eventTotal 先记，拒绝路径只再加 rejectedCount。 */
    fun dispatch(event: RimEvent) {
        stats.eventTotal++
        when (event) {
            is RimEvent.Seat -> onSeat(event.rim, event.bow)
            is RimEvent.File -> onFile(event.delta)
            is RimEvent.Depress -> onDepress(event.delta)
            RimEvent.Reset -> onReset()
        }
    }

    private fun onSeat(rawRim: Int, rawBow: Int) {
        if (rawRim < 0 || rawBow < 0) {
            stats.rejectedCount++
            return
        }
        val newRim = rawRim.coerceIn(0, RIM_MAX)
        val newBow = rawBow.coerceIn(0, BOW_MAX)
        val clamped = newRim != rawRim || newBow != rawBow
        // 守卫口径：rim/bow 本次都被改写，才回读对应 flag；未改写字段保留旧值。
        val rimSet = true
        val bowSet = true
        val sharp = if (rimSet) newRim >= SHARP_MIN else model.sharp
        val bowed = if (bowSet) newBow >= BOWED_MIN else model.bowed
        commit(RimModel(newRim, newBow, sharp, bowed), clamped)
    }

    private fun onFile(delta: Int) {
        val rawRim = model.rim + delta
        val newRim = rawRim.coerceIn(0, RIM_MAX)
        val clamped = newRim != rawRim
        // 守卫：rim 本次改写才回读 sharp；bow 未改写，bowed 保留旧值。
        val sharp = newRim >= SHARP_MIN
        val bowed = model.bowed
        commit(RimModel(newRim, model.bow, sharp, bowed), clamped)
    }

    private fun onDepress(delta: Int) {
        val rawBow = model.bow + delta
        val newBow = rawBow.coerceIn(0, BOW_MAX)
        val clamped = newBow != rawBow
        // 守卫：bow 本次改写才回读 bowed；rim 未改写，sharp 保留旧值。
        val sharp = model.sharp
        val bowed = newBow >= BOWED_MIN
        commit(RimModel(model.rim, newBow, sharp, bowed), clamped)
    }

    private fun onReset() {
        commit(RimModel(0, 0, false, false), false)
    }

    private fun commit(next: RimModel, clamped: Boolean) {
        val unchanged = next == model
        if (unchanged && !clamped) {
            stats.idempotentCount++
            return
        }
        stats.successCount++
        if (clamped) {
            stats.clampedCount++
        }
        if (next.sharp) {
            stats.sharpCount++
        }
        if (next.bowed) {
            stats.bowedCount++
        }
        model = next
    }

    private fun scorePermille(): Int = floor(score() * 10000.0 + 0.5).toInt()

    companion object {
        /** 空基线宿主。 */
        val Empty = RimHost()

        /** 边缘高度上界（含）。 */
        const val RIM_MAX = 200

        /** 弯度上界（含）。 */
        const val BOW_MAX = 64

        /** 边缘锐利阈值：rim >= 150。 */
        const val SHARP_MIN = 150

        /** 弯度成型阈值：bow >= 48。 */
        const val BOWED_MIN = 48

        /** 边缘项权重（score 折算）。 */
        const val WEIGHT_RIM = 0.55

        /** 弯度项权重（score 折算）。 */
        const val WEIGHT_BOW = 0.45
    }
}
