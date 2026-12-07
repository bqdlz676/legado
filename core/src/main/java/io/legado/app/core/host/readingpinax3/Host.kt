package io.legado.app.core.host.readingpinax3

import kotlin.math.floor

/**
 * 木牍栏距宿主：纯 JVM 纯函数式状态机。
 * 为什么无时钟无随机：状态迁移完全由事件序列决定，确定性可复算；
 * 不依赖 android、java.io、反射、线程与协程。
 */
class PinaxHost {

    /** 拥挤闸门：栏数达到此值置 crowded（判据 latch）。 */
    private val crowdedAtRows = 30

    /** 疏朗闸门：栏距达到此值置 loose（判据 flag）。 */
    private val looseAtGutter = 9

    private var model: PinaxModel = PinaxModel()
    private val stats: PinaxStats = PinaxStats()

    /** 对外只读快照；键序与 Model 字段声明顺序一致，scorePermille 收尾。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "rows" to model.rows,
        "gutter" to model.gutter,
        "crowded" to if (model.crowded) 1 else 0,
        "loose" to if (model.loose) 1 else 0,
        "scorePermille" to scorePermille(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "rejectedCount" to stats.rejectedCount,
        "clampedCount" to stats.clampedCount,
        "crowdedCount" to stats.crowdedCount,
        "looseCount" to stats.looseCount,
        "idempotentCount" to stats.idempotentCount,
        "successCount" to stats.successCount,
    )

    /** 综合栏距分：栏数权重 0.6，栏距权重 0.4（不受 latch 影响）。 */
    fun score(): Double = 0.6 * (model.rows / 40.0) + 0.4 * (model.gutter / 12.0)

    /** 当前不可变状态。 */
    fun state(): PinaxModel = model

    /** 投递一个事件；eventTotal 先记，拒绝路径只再加 rejectedCount。 */
    fun dispatch(event: PinaxEvent) {
        stats.eventTotal++
        when (event) {
            is PinaxEvent.Rule -> onRule(event.rows, event.gutter)
            is PinaxEvent.Add -> onAdd(event.delta)
            is PinaxEvent.Spread -> onSpread(event.delta)
            PinaxEvent.Reset -> onReset()
        }
    }

    private fun onRule(rawRows: Int, rawGutter: Int) {
        // 唯一拒绝路径：Rule 任一字段为负；Add / Spread 的 delta 允许负数，不拒绝只钳制。
        if (rawRows < 0 || rawGutter < 0) {
            stats.rejectedCount++
            return
        }
        val newRows = rawRows.coerceIn(0, 40)
        val newGutter = rawGutter.coerceIn(0, 12)
        val clamped = newRows != rawRows || newGutter != rawGutter
        // 守卫口径：rows / gutter 本次都被改写，才各自回读对应 flag；未改写字段保留旧值。
        val rowsSet = true
        val gutterSet = true
        val rawCrowded = newRows >= crowdedAtRows
        val crowded = model.crowded || rawCrowded
        val loose = if (gutterSet) newGutter >= looseAtGutter else model.loose
        commit(PinaxModel(newRows, newGutter, crowded, loose), clamped, looseSet = gutterSet)
    }

    private fun onAdd(delta: Int) {
        val rawRows = model.rows + delta
        val newRows = rawRows.coerceIn(0, 40)
        val clamped = newRows != rawRows
        // gutter 本次未改写，loose 必须保留旧值；crowded 走 latch 只升不降。
        val rawCrowded = newRows >= crowdedAtRows
        val crowded = model.crowded || rawCrowded
        commit(PinaxModel(newRows, model.gutter, crowded, model.loose), clamped, looseSet = false)
    }

    private fun onSpread(delta: Int) {
        val rawGutter = model.gutter + delta
        val newGutter = rawGutter.coerceIn(0, 12)
        val clamped = newGutter != rawGutter
        // rows 本次未改写，crowded 走 latch 保留；gutter 改写后才回读 loose。
        val loose = newGutter >= looseAtGutter
        commit(PinaxModel(model.rows, newGutter, model.crowded, loose), clamped, looseSet = true)
    }

    private fun onReset() {
        commit(PinaxModel(0, 0, false, false), false, looseSet = false)
    }

    private fun commit(next: PinaxModel, clamped: Boolean, looseSet: Boolean) {
        val unchanged = next == model
        if (unchanged && !clamped) {
            stats.idempotentCount++
            return
        }
        stats.successCount++
        if (clamped) {
            stats.clampedCount++
        }
        if (looseSet && next.loose) {
            stats.looseCount++
        }
        // latch 置真那一事件计数一次：仅旧值 false、新值 true 的翻沿。
        if (!model.crowded && next.crowded) {
            stats.crowdedCount++
        }
        model = next
    }

    private fun scorePermille(): Int = floor(score() * 10000.0 + 0.5).toInt()

    companion object {
        /** 空基线宿主。 */
        val Empty = PinaxHost()
    }
}
