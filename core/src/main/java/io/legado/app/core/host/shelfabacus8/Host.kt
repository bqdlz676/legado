package io.legado.app.core.host.shelfabacus8

import kotlin.math.floor

/**
 * 算板负载宿主：纯 JVM 纯函数式状态机。
 * 为什么无时钟无随机：状态迁移完全由事件序列决定，确定性可复算；
 * 不依赖 android、java.io、反射、线程与协程。
 */
class BeadLoadHost {

    private var model: BeadLoadModel = BeadLoadModel()
    private val stats: BeadLoadStats = BeadLoadStats()

    /** 对外只读快照；键序与 Model 字段声明顺序一致，scorePermille 收尾。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "rail" to model.rail,
        "bead" to model.bead,
        "fullRail" to if (model.fullRail) 1 else 0,
        "heavyBead" to if (model.heavyBead) 1 else 0,
        "loaded" to if (model.loaded) 1 else 0,
        "scorePermille" to scorePermille(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "rejectedCount" to stats.rejectedCount,
        "clampedCount" to stats.clampedCount,
        "fullRailCount" to stats.fullRailCount,
        "heavyBeadCount" to stats.heavyBeadCount,
        "loadedCount" to stats.loadedCount,
        "idempotentCount" to stats.idempotentCount,
        "successCount" to stats.successCount,
    )

    /** 综合负载分：rail 权重 0.45，bead 权重 0.55。 */
    fun score(): Double = 0.45 * (model.rail / 14.0) + 0.55 * (model.bead / 22.0)

    /** 当前不可变状态。 */
    fun state(): BeadLoadModel = model

    /** 投递一个事件；eventTotal 先记，拒绝路径只再加 rejectedCount。 */
    fun dispatch(event: BeadLoadEvent) {
        stats.eventTotal++
        when (event) {
            is BeadLoadEvent.Set -> onSet(event.rail, event.bead)
            is BeadLoadEvent.Slide -> onSlide(event.delta)
            is BeadLoadEvent.Lift -> onLift(event.delta)
            BeadLoadEvent.Reset -> onReset()
        }
    }

    private fun onSet(rawRail: Int, rawBead: Int) {
        // 拒绝口径：任一字段为负即整事件拒绝，不做部分写入。
        if (rawRail < 0 || rawBead < 0) {
            stats.rejectedCount++
            return
        }
        val newRail = rawRail.coerceIn(0, 14)
        val newBead = rawBead.coerceIn(0, 22)
        val clamped = newRail != rawRail || newBead != rawBead
        // 守卫口径：rail / bead 本次都被改写，才各自回读对应 flag；未改写字段保留旧值。
        val railSet = true
        val beadSet = true
        val fullRail = newRail >= 11
        val heavyBead = newBead >= 18
        // loaded 为组合条件：本次改写过任一相关字段即按新值回读 rail>=9 且 bead>=14。
        val loaded = newRail >= 9 && newBead >= 14
        commit(BeadLoadModel(newRail, newBead, fullRail, heavyBead, loaded), clamped, railSet, beadSet)
    }

    private fun onSlide(delta: Int) {
        // 负 delta 合法：先加到当前 bead 再按区间钳制，不拒绝、也不一律钳到 0。
        val rawBead = model.bead + delta
        val newBead = rawBead.coerceIn(0, 22)
        val clamped = newBead != rawBead
        // rail 本次未改写，fullRail 必须保留旧值；bead 改写后才回读 heavyBead。
        val railSet = false
        val beadSet = true
        val fullRail = model.fullRail
        val heavyBead = newBead >= 18
        // 组合 loaded：bead 被改写，按旧 rail 与新 bead 共同回读。
        val loaded = model.rail >= 9 && newBead >= 14
        commit(BeadLoadModel(model.rail, newBead, fullRail, heavyBead, loaded), clamped, railSet, beadSet)
    }

    private fun onLift(delta: Int) {
        // 负 delta 合法：先加到当前 rail 再按区间钳制，不拒绝、也不一律钳到 0。
        val rawRail = model.rail + delta
        val newRail = rawRail.coerceIn(0, 14)
        val clamped = newRail != rawRail
        // bead 本次未改写，heavyBead 必须保留旧值；rail 改写后才回读 fullRail。
        val railSet = true
        val beadSet = false
        val fullRail = newRail >= 11
        val heavyBead = model.heavyBead
        // 组合 loaded：rail 被改写，按新 rail 与旧 bead 共同回读。
        val loaded = newRail >= 9 && model.bead >= 14
        commit(BeadLoadModel(newRail, model.bead, fullRail, heavyBead, loaded), clamped, railSet, beadSet)
    }

    private fun onReset() {
        commit(BeadLoadModel(0, 0, false, false, false), false, railSet = false, beadSet = false)
    }

    private fun commit(next: BeadLoadModel, clamped: Boolean, railSet: Boolean, beadSet: Boolean) {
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
        if ((railSet || beadSet) && next.loaded) {
            stats.loadedCount++
        }
        model = next
    }

    private fun scorePermille(): Int = floor(score() * 10000.0 + 0.5).toInt()

    companion object {
        /** 空基线宿主。 */
        val Empty = BeadLoadHost()
    }
}
