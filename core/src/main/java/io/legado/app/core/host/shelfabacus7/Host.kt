package io.legado.app.core.host.shelfabacus7

import kotlin.math.floor

/**
 * 算板档位与珠数宿主：纯 JVM 纯函数式状态机。
 * 为什么无时钟无随机：状态迁移完全由事件序列决定，确定性可复算；
 * 不依赖 android、java.io、反射、线程与协程。
 */
class RailHost {

    private var model: RailModel = RailModel()
    private val stats: RailStats = RailStats()

    /** 对外只读快照；键序与 Model 字段声明顺序一致，scorePermille 收尾。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "rail" to model.rail,
        "bead" to model.bead,
        "fullRail" to if (model.fullRail) 1 else 0,
        "heavyBead" to if (model.heavyBead) 1 else 0,
        "scorePermille" to scorePermille(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "rejectedCount" to stats.rejectedCount,
        "clampedCount" to stats.clampedCount,
        "fullRailCount" to stats.fullRailCount,
        "heavyBeadCount" to stats.heavyBeadCount,
        "idempotentCount" to stats.idempotentCount,
        "successCount" to stats.successCount,
    )

    /** 综合档位分：rail 权重 0.4，bead 权重 0.6。 */
    fun score(): Double = 0.4 * (model.rail / 12.0) + 0.6 * (model.bead / 20.0)

    /** 当前不可变状态。 */
    fun state(): RailModel = model

    /** 投递一个事件；eventTotal 先记，拒绝路径只再加 rejectedCount。 */
    fun dispatch(event: RailEvent) {
        stats.eventTotal++
        when (event) {
            is RailEvent.Set -> onSet(event.rail, event.bead)
            is RailEvent.Slide -> onSlide(event.delta)
            is RailEvent.Lift -> onLift(event.delta)
            RailEvent.Reset -> onReset()
        }
    }

    private fun onSet(rawRail: Int, rawBead: Int) {
        // 拒绝口径：任一字段为负即整事件拒绝，不做部分写入。
        if (rawRail < 0 || rawBead < 0) {
            stats.rejectedCount++
            return
        }
        val newRail = rawRail.coerceIn(0, 12)
        val newBead = rawBead.coerceIn(0, 20)
        val clamped = newRail != rawRail || newBead != rawBead
        // 守卫口径：rail / bead 本次都被改写，才各自回读对应 flag；未改写字段保留旧值。
        val railSet = true
        val beadSet = true
        val fullRail = if (railSet) newRail >= 10 else model.fullRail
        val heavyBead = if (beadSet) newBead >= 16 else model.heavyBead
        commit(RailModel(newRail, newBead, fullRail, heavyBead), clamped, railSet, beadSet)
    }

    private fun onSlide(delta: Int) {
        // 负 delta 合法：先加到当前 bead 再按区间钳制，不拒绝、也不一律钳到 0。
        val rawBead = model.bead + delta
        val newBead = rawBead.coerceIn(0, 20)
        val clamped = newBead != rawBead
        // rail 本次未改写，fullRail 必须保留旧值；bead 改写后才回读 heavyBead。
        val railSet = false
        val beadSet = true
        val fullRail = model.fullRail
        val heavyBead = if (beadSet) newBead >= 16 else model.heavyBead
        commit(RailModel(model.rail, newBead, fullRail, heavyBead), clamped, railSet, beadSet)
    }

    private fun onLift(delta: Int) {
        // 负 delta 合法：先加到当前 rail 再按区间钳制，不拒绝、也不一律钳到 0。
        val rawRail = model.rail + delta
        val newRail = rawRail.coerceIn(0, 12)
        val clamped = newRail != rawRail
        // bead 本次未改写，heavyBead 必须保留旧值；rail 改写后才回读 fullRail。
        val railSet = true
        val beadSet = false
        val fullRail = if (railSet) newRail >= 10 else model.fullRail
        val heavyBead = model.heavyBead
        commit(RailModel(newRail, model.bead, fullRail, heavyBead), clamped, railSet, beadSet)
    }

    private fun onReset() {
        commit(RailModel(0, 0, false, false), false, railSet = false, beadSet = false)
    }

    private fun commit(next: RailModel, clamped: Boolean, railSet: Boolean, beadSet: Boolean) {
        val unchanged = next == model
        if (unchanged && !clamped) {
            stats.idempotentCount++
            return
        }
        stats.successCount++
        if (clamped) {
            stats.clampedCount++
        }
        if (railSet && next.fullRail) {
            stats.fullRailCount++
        }
        if (beadSet && next.heavyBead) {
            stats.heavyBeadCount++
        }
        model = next
    }

    private fun scorePermille(): Int = floor(score() * 10000.0 + 0.5).toInt()

    companion object {
        /** 空基线宿主。 */
        val Empty = RailHost()
    }
}
