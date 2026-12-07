package io.legado.app.core.host.inkpalegreen3

import kotlin.math.floor

/**
 * 淡绿釉宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * Double 入参 NaN/±Infinity 一律拒绝（!isFinite）；有限负数 delta 等价反向，不拒绝。
 */
class ChalkHost {

    private var model: ChalkModel = ChalkModel()
    private val stats: ChalkStats = ChalkStats()

    /** 对外只读快照；键序与 Model 字段声明顺序一致，scorePermille 收尾。
     *  Double 字段按万分之一缩放取整入 Int 快照；flag 0/1。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "chalk" to scaled(model.chalk),
        "wash" to scaled(model.wash),
        "matte" to if (model.matte) 1 else 0,
        "fluid" to if (model.fluid) 1 else 0,
        "scorePermille" to scorePermille(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "rejectedCount" to stats.rejectedCount,
        "clampedCount" to stats.clampedCount,
        "matteCount" to stats.matteCount,
        "fluidCount" to stats.fluidCount,
        "idempotentCount" to stats.idempotentCount,
        "successCount" to stats.successCount,
    )

    /** 综合釉色分：釉料权重 0.6，薄釉度权重 0.4。 */
    fun score(): Double = 0.6 * (model.chalk / 12.0) + 0.4 * (model.wash / 1.5)

    /** 当前不可变状态。 */
    fun state(): ChalkModel = model

    /** 投递一个事件；eventTotal 先记，拒绝路径只再加 rejectedCount。 */
    fun dispatch(event: ChalkEvent) {
        stats.eventTotal++
        when (event) {
            is ChalkEvent.Blend -> onBlend(event.chalk, event.wash)
            is ChalkEvent.Add -> onAdd(event.delta)
            is ChalkEvent.Thin -> onThin(event.delta)
            ChalkEvent.Reset -> onReset()
        }
    }

    private fun onBlend(rawChalk: Double, rawWash: Double) {
        if (!rawChalk.isFinite() || !rawWash.isFinite()) {
            stats.rejectedCount++
            return
        }
        val newChalk = rawChalk.coerceIn(0.0, 12.0)
        val newWash = rawWash.coerceIn(0.0, 1.5)
        val clamped = newChalk != rawChalk || newWash != rawWash
        // 守卫口径：chalk/wash 本次都被改写，才回读对应 flag。
        val matte = newChalk >= 9.0
        val fluid = newWash >= 1.0
        commit(ChalkModel(newChalk, newWash, matte, fluid), clamped)
    }

    private fun onAdd(delta: Double) {
        if (!delta.isFinite()) {
            stats.rejectedCount++
            return
        }
        val rawChalk = model.chalk + delta
        val newChalk = rawChalk.coerceIn(0.0, 12.0)
        val clamped = newChalk != rawChalk
        // 守卫：chalk 本次改写才回读 matte；wash 未改写，fluid 保留旧值。
        val matte = newChalk >= 9.0
        val fluid = model.fluid
        commit(ChalkModel(newChalk, model.wash, matte, fluid), clamped)
    }

    private fun onThin(delta: Double) {
        if (!delta.isFinite()) {
            stats.rejectedCount++
            return
        }
        val rawWash = model.wash + delta
        val newWash = rawWash.coerceIn(0.0, 1.5)
        val clamped = newWash != rawWash
        // 守卫：wash 本次改写才回读 fluid；chalk 未改写，matte 保留旧值。
        val matte = model.matte
        val fluid = newWash >= 1.0
        commit(ChalkModel(model.chalk, newWash, matte, fluid), clamped)
    }

    private fun onReset() {
        commit(ChalkModel(0.0, 0.0, false, false), false)
    }

    private fun commit(next: ChalkModel, clamped: Boolean) {
        val unchanged = next == model
        if (unchanged && !clamped) {
            stats.idempotentCount++
            return
        }
        stats.successCount++
        if (clamped) {
            stats.clampedCount++
        }
        if (next.matte) {
            stats.matteCount++
        }
        if (next.fluid) {
            stats.fluidCount++
        }
        model = next
    }

    private fun scaled(value: Double): Int = floor(value * 10000.0 + 0.5).toInt()

    private fun scorePermille(): Int = floor(score() * 10000.0 + 0.5).toInt()

    companion object {
        /** 空基线宿主。 */
        val Empty = ChalkHost()
    }
}
