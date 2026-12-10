package io.legado.app.core.host.inkpalegreen2

import kotlin.math.floor

/**
 * 颜料稀释宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * Double 入参 NaN/±Infinity 一律拒绝（!isFinite）；有限负数 delta 等价反向，不拒绝。
 */
class PalegreenHost {

    private var model: PalegreenModel = PalegreenModel()
    private val stats: PalegreenStats = PalegreenStats()

    /** 对外只读快照；键序与 Model 字段声明顺序一致，scorePermille 收尾。
     *  Double 字段按万分之一缩放取整入 Int 快照；flag 0/1。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "oxide" to scaled(model.oxide),
        "dilution" to scaled(model.dilution),
        "saturated" to if (model.saturated) 1 else 0,
        "pale" to if (model.pale) 1 else 0,
        "scorePermille" to scorePermille(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "rejectedCount" to stats.rejectedCount,
        "clampedCount" to stats.clampedCount,
        "saturatedCount" to stats.saturatedCount,
        "paleCount" to stats.paleCount,
        "idempotentCount" to stats.idempotentCount,
        "successCount" to stats.successCount,
    )

    /** 综合色浆分：颜料权重 0.65，稀释度权重 0.35。 */
    fun score(): Double = OXIDE_WEIGHT * (model.oxide / OXIDE_MAX) + DILUTION_WEIGHT * model.dilution

    /** 当前不可变状态。 */
    fun state(): PalegreenModel = model

    /**
     * 投递一个事件；eventTotal 先记，拒绝路径只再加 rejectedCount。
     * 为什么事件收口在这一个分派：有限性校验、区间钳制与 flag 回读只此一处改内部 Model，
     * 外部不就地改氧化物/稀释度，保证接受、拒绝与幂等三条计数口径一致。
     */
    fun dispatch(event: PalegreenEvent) {
        stats.eventTotal++
        when (event) {
            is PalegreenEvent.Mix -> onMix(event.oxide, event.dilution)
            is PalegreenEvent.Thin -> onDilutionDelta(event.delta)
            is PalegreenEvent.Fortify -> onDilutionDelta(event.delta)
            PalegreenEvent.Reset -> onReset()
        }
    }

    private fun onMix(rawOxide: Double, rawDilution: Double) {
        if (!rawOxide.isFinite() || !rawDilution.isFinite()) {
            stats.rejectedCount++
            return
        }
        val newOxide = rawOxide.coerceIn(0.0, OXIDE_MAX)
        val newDilution = rawDilution.coerceIn(0.0, 1.0)
        val clamped = newOxide != rawOxide || newDilution != rawDilution
        // 守卫口径：oxide/dilution 本次都被改写，才回读对应 flag。
        val oxideSet = true
        val dilutionSet = true
        val saturated = if (oxideSet) newOxide >= SATURATED_MIN else model.saturated
        val pale = if (dilutionSet) newDilution >= PALE_MIN else model.pale
        commit(PalegreenModel(newOxide, newDilution, saturated, pale), clamped)
    }

    private fun onDilutionDelta(delta: Double) {
        if (!delta.isFinite()) {
            stats.rejectedCount++
            return
        }
        if (delta == 0.0) {
            commit(model, false)
            return
        }
        val newOxide = model.oxide
        val rawDilution = model.dilution + delta
        val newDilution = rawDilution.coerceIn(0.0, 1.0)
        val clamped = newDilution != rawDilution
        // oxide 本次未改写，saturated 保留旧值；dilution 改写后才回读 pale。
        val oxideSet = false
        val dilutionSet = true
        val saturated = if (oxideSet) newOxide >= SATURATED_MIN else model.saturated
        val pale = if (dilutionSet) newDilution >= PALE_MIN else model.pale
        commit(PalegreenModel(newOxide, newDilution, saturated, pale), clamped)
    }

    private fun onReset() {
        // Reset 归空模型；事件归入幂等桶，不参与成功/钳制/flag 累计，既有统计留存。
        model = PalegreenModel(0.0, 0.0, false, false)
        stats.idempotentCount++
    }

    private fun commit(next: PalegreenModel, clamped: Boolean) {
        val unchanged = next == model
        if (unchanged && !clamped) {
            stats.idempotentCount++
            return
        }
        if (!clamped) {
            stats.successCount++
        }
        if (clamped) {
            stats.clampedCount++
        }
        if (next.saturated) {
            stats.saturatedCount++
        }
        if (next.pale) {
            stats.paleCount++
        }
        model = next
    }

    private fun scaled(value: Double): Int = floor(value * 10000.0 + 0.5).toInt()

    private fun scorePermille(): Int = floor(score() * 10000.0 + 0.5).toInt()

    companion object {
        /** 颜料含量上限（归一区间 [0.0, 10.0]）。 */
        const val OXIDE_MAX = 10.0
        /** 颜料饱和下限：oxide ≥ 此值判饱和。 */
        const val SATURATED_MIN = 8.0
        /** 色浅下限：dilution ≥ 此值判色浅。 */
        const val PALE_MIN = 0.75
        /** 色浆分颜料权重。 */
        const val OXIDE_WEIGHT = 0.65
        /** 色浆分稀释度权重。 */
        const val DILUTION_WEIGHT = 0.35

        /** 空基线宿主。 */
        val Empty = PalegreenHost()
    }
}
