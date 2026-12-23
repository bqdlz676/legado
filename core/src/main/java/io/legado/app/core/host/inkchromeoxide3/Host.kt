package io.legado.app.core.host.inkchromeoxide3

import kotlin.math.floor

/**
 * 铬绿釉料宿主：纯 JVM 纯函数式状态机。
 * 为什么无时钟无随机：状态迁移完全由事件序列决定，确定性可复算；
 * 不依赖 android、java.io、反射、线程与协程。
 */
class ChromeoxideHost {

    private var model: ChromeoxideModel = ChromeoxideModel()
    private val stats: ChromeoxideStats = ChromeoxideStats()

    /** 对外只读快照；键序与 Model 字段声明顺序一致，scorePermille 收尾。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "silica" to model.silica.toInt(),
        "flux" to model.flux.toInt(),
        "glassy" to if (model.glassy) 1 else 0,
        "runny" to if (model.runny) 1 else 0,
        "scorePermille" to scorePermille(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "rejectedCount" to stats.rejectedCount,
        "clampedCount" to stats.clampedCount,
        "glassyCount" to stats.glassyCount,
        "runnyCount" to stats.runnyCount,
        "idempotentCount" to stats.idempotentCount,
        "successCount" to stats.successCount,
    )

    /** 综合釉面分：硅料权重 0.55，熔剂权重 0.45。 */
    fun score(): Double = 0.55 * (model.silica / 14.0) + 0.45 * (model.flux / 2.0)

    /** 当前不可变状态。 */
    fun state(): ChromeoxideModel = model

    /** 投递一个事件；eventTotal 先记，拒绝路径只再加 rejectedCount。 */
    fun dispatch(event: ChromeoxideEvent) {
        stats.eventTotal++
        when (event) {
            is ChromeoxideEvent.Batch -> onBatch(event.silica, event.flux)
            is ChromeoxideEvent.Stoke -> onStoke(event.delta)
            is ChromeoxideEvent.Cut -> onCut(event.delta)
            ChromeoxideEvent.Reset -> onReset()
        }
    }

    private fun onBatch(rawSilica: Double, rawFlux: Double) {
        // 非有限值（NaN / ±Infinity）一律拒绝，状态与其余计数不变。
        if (!rawSilica.isFinite() || !rawFlux.isFinite()) {
            stats.rejectedCount++
            return
        }
        val newSilica = rawSilica.coerceIn(0.0, 14.0)
        val newFlux = rawFlux.coerceIn(0.0, 2.0)
        val clamped = newSilica != rawSilica || newFlux != rawFlux
        // 守卫口径：silica / flux 本次都被改写，才各自回读对应 flag；未改写字段保留旧值。
        val silicaSet = true
        val fluxSet = true
        val glassy = if (silicaSet) newSilica >= 11.0 else model.glassy
        val runny = if (fluxSet) newFlux >= 1.5 else model.runny
        commit(ChromeoxideModel(newSilica, newFlux, glassy, runny), clamped, glassySet = silicaSet, runnySet = fluxSet)
    }

    private fun onStoke(delta: Double) {
        if (!delta.isFinite()) {
            stats.rejectedCount++
            return
        }
        if (delta == 0.0) {
            commit(model, false, glassySet = false, runnySet = false)
            return
        }
        val rawSilica = model.silica + delta
        val newSilica = rawSilica.coerceIn(0.0, 14.0)
        val clamped = newSilica != rawSilica
        // flux 本次未改写，runny 必须保留旧值；silica 改写后才回读 glassy。
        val silicaSet = true
        val fluxSet = false
        val glassy = if (silicaSet) newSilica >= 11.0 else model.glassy
        val runny = model.runny
        commit(ChromeoxideModel(newSilica, model.flux, glassy, runny), clamped, glassySet = silicaSet, runnySet = fluxSet)
    }

    private fun onCut(delta: Double) {
        if (!delta.isFinite()) {
            stats.rejectedCount++
            return
        }
        if (delta == 0.0) {
            commit(model, false, glassySet = false, runnySet = false)
            return
        }
        val rawFlux = model.flux + delta
        val newFlux = rawFlux.coerceIn(0.0, 2.0)
        val clamped = newFlux != rawFlux
        // silica 本次未改写，glassy 必须保留旧值；flux 改写后才回读 runny。
        val silicaSet = false
        val fluxSet = true
        val glassy = model.glassy
        val runny = if (fluxSet) newFlux >= 1.5 else model.runny
        commit(ChromeoxideModel(model.silica, newFlux, glassy, runny), clamped, glassySet = silicaSet, runnySet = fluxSet)
    }

    private fun onReset() {
        commit(ChromeoxideModel(0.0, 0.0, false, false), false, glassySet = false, runnySet = false)
    }

    private fun commit(next: ChromeoxideModel, clamped: Boolean, glassySet: Boolean, runnySet: Boolean) {
        val unchanged = next == model
        if (unchanged && !clamped) {
            stats.idempotentCount++
            return
        }
        stats.successCount++
        if (clamped) {
            stats.clampedCount++
        }
        if (glassySet && next.glassy) {
            stats.glassyCount++
        }
        if (runnySet && next.runny) {
            stats.runnyCount++
        }
        model = next
    }

    private fun scorePermille(): Int = floor(score() * 10000.0 + 0.5).toInt()

    companion object {
        /** 空基线宿主。 */
        val Empty = ChromeoxideHost()
    }
}
