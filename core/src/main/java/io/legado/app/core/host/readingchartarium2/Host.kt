package io.legado.app.core.host.readingchartarium2

import kotlin.math.floor

/**
 * 书板尺寸宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * latch 口径：wide 一旦为 true，后续任何事件都保持 true，仅 Reset 清零；
 * deepCape 不 latch，随护板宽度可真可假。score 只由数值决定，不受 latch 影响。
 */
class ChartariumHost {

    private var model: ChartariumModel = ChartariumModel()
    private val stats: ChartariumStats = ChartariumStats()

    /** 对外只读快照；键序与 Model 字段声明顺序一致，scorePermille 收尾。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "spine" to model.spine,
        "cape" to model.cape,
        "wide" to if (model.wide) 1 else 0,
        "deepCape" to if (model.deepCape) 1 else 0,
        "scorePermille" to scorePermille(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "rejectedCount" to stats.rejectedCount,
        "clampedCount" to stats.clampedCount,
        "wideCount" to stats.wideCount,
        "deepCapeCount" to stats.deepCapeCount,
        "idempotentCount" to stats.idempotentCount,
        "successCount" to stats.successCount,
    )

    /** 综合板型分：书脊与护板各占 0.5。 */
    fun score(): Double = 0.5 * (model.spine / 180.0) + 0.5 * (model.cape / 64.0)

    /** 当前不可变状态。 */
    fun state(): ChartariumModel = model

    /** 投递一个事件；eventTotal 先记，拒绝路径只再加 rejectedCount。 */
    fun dispatch(event: ChartariumEvent) {
        stats.eventTotal++
        when (event) {
            is ChartariumEvent.Fit -> onFit(event.spine, event.cape)
            is ChartariumEvent.Widen -> onWiden(event.delta)
            is ChartariumEvent.Deepen -> onDeepen(event.delta)
            ChartariumEvent.Reset -> onReset()
        }
    }

    private fun onFit(rawSpine: Int, rawCape: Int) {
        if (rawSpine < 0 || rawCape < 0) {
            stats.rejectedCount++
            return
        }
        val newSpine = rawSpine.coerceIn(0, 180)
        val newCape = rawCape.coerceIn(0, 64)
        val clamped = newSpine != rawSpine || newCape != rawCape
        // 守卫口径：spine/cape 本次都被改写，才回读对应派生判定。
        val spineSet = true
        val capeSet = true
        val wideFromSpine = if (spineSet) newSpine >= 90 else model.wide
        val deepCape = if (capeSet) newCape >= 32 else model.deepCape
        // latch：旧 wide 为真则保持真；否则取本次 spine 派生值。
        val wide = model.wide || wideFromSpine
        commit(ChartariumModel(newSpine, newCape, wide, deepCape), clamped, capeSet)
    }

    private fun onWiden(delta: Int) {
        if (delta < 0) {
            stats.rejectedCount++
            return
        }
        if (delta == 0) {
            commit(model, false, false)
            return
        }
        val newCape = model.cape
        val rawSpine = model.spine + delta
        val newSpine = rawSpine.coerceIn(0, 180)
        val clamped = newSpine != rawSpine
        // cape 本次未改写，deepCape 保留旧值；wide 走 latch 合并。
        val spineSet = true
        val capeSet = false
        val wideFromSpine = if (spineSet) newSpine >= 90 else model.wide
        val deepCape = if (capeSet) newCape >= 32 else model.deepCape
        val wide = model.wide || wideFromSpine
        commit(ChartariumModel(newSpine, newCape, wide, deepCape), clamped, capeSet)
    }

    private fun onDeepen(delta: Int) {
        if (delta < 0) {
            stats.rejectedCount++
            return
        }
        if (delta == 0) {
            commit(model, false, false)
            return
        }
        val newSpine = model.spine
        val rawCape = model.cape + delta
        val newCape = rawCape.coerceIn(0, 64)
        val clamped = newCape != rawCape
        // spine 本次未改写，wide 派生值保留旧值再走 latch 合并。
        val spineSet = false
        val capeSet = true
        val wideFromSpine = if (spineSet) newSpine >= 90 else model.wide
        val deepCape = if (capeSet) newCape >= 32 else model.deepCape
        val wide = model.wide || wideFromSpine
        commit(ChartariumModel(newSpine, newCape, wide, deepCape), clamped, capeSet)
    }

    private fun onReset() {
        commit(ChartariumModel(0, 0, false, false), false, false)
    }

    private fun commit(next: ChartariumModel, clamped: Boolean, capeSet: Boolean) {
        val unchanged = next == model
        if (unchanged && !clamped) {
            stats.idempotentCount++
            return
        }
        stats.successCount++
        if (clamped) {
            stats.clampedCount++
        }
        // wideCount 只记 latch 由 false 转 true 的那一事件；后续保持真不再重复计。
        if (next.wide && !model.wide) {
            stats.wideCount++
        }
        // deepCape 由护板宽主维度判定：仅本次改写护板宽的事件才计数，书脊事件不重复计入。
        if (capeSet && next.deepCape) {
            stats.deepCapeCount++
        }
        model = next
    }

    private fun scorePermille(): Int = floor(score() * 10000.0 + 0.5).toInt()

    companion object {
        /** 空基线宿主。 */
        val Empty = ChartariumHost()
    }
}
