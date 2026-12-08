package io.legado.app.core.host.shelfanthemion6

import kotlin.math.floor

/**
 * 花带与花瓣宿主：纯 JVM 纯函数式状态机。
 * 为什么无时钟无随机：状态迁移完全由事件序列决定，确定性可复算；
 * 不依赖 android、java.io、反射、线程与协程。
 */
class AnthemionHost {

    private var model: AnthemionModel = AnthemionModel()
    private var stats: AnthemionStats = AnthemionStats()

    /** 对外只读快照；键序与 Model 字段声明顺序一致，scorePermille 收尾。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "band" to model.band,
        "petal" to model.petal,
        "denseBand" to if (model.denseBand) 1 else 0,
        "fullPetal" to if (model.fullPetal) 1 else 0,
        "scorePermille" to scorePermille(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "rejectedCount" to stats.rejectedCount,
        "clampedCount" to stats.clampedCount,
        "denseBandCount" to stats.denseBandCount,
        "fullPetalCount" to stats.fullPetalCount,
        "idempotentCount" to stats.idempotentCount,
        "successCount" to stats.successCount,
    )

    /** 综合花饰分：花带权重 0.45，花瓣权重 0.55。 */
    fun score(): Double = WEIGHT_BAND * (model.band / BAND_MAX.toDouble()) + WEIGHT_PETAL * (model.petal / PETAL_MAX.toDouble())

    /** 当前不可变状态。 */
    fun state(): AnthemionModel = model

    /** 投递一个事件；eventTotal 先记，拒绝路径只再加 rejectedCount。 */
    fun dispatch(event: AnthemionEvent) {
        stats.eventTotal++
        when (event) {
            is AnthemionEvent.Lay -> onLay(event.band, event.petal)
            is AnthemionEvent.Extend -> onExtend(event.delta)
            is AnthemionEvent.Widen -> onWiden(event.delta)
            AnthemionEvent.Reset -> onReset()
        }
    }

    private fun onLay(rawBand: Int, rawPetal: Int) {
        if (rawBand < 0 || rawPetal < 0) {
            stats.rejectedCount++
            return
        }
        val newBand = rawBand.coerceIn(0, BAND_MAX)
        val newPetal = rawPetal.coerceIn(0, PETAL_MAX)
        val clamped = newBand != rawBand || newPetal != rawPetal
        // 守卫口径：band/petal 本次都被改写，才各自回读对应 flag；未改写字段保留旧值。
        val bandSet = true
        val petalSet = true
        val denseBand = if (bandSet) newBand >= BAND_FLAG else model.denseBand
        val fullPetal = if (petalSet) newPetal >= PETAL_FLAG else model.fullPetal
        commit(AnthemionModel(newBand, newPetal, denseBand, fullPetal), clamped, bandSet, petalSet)
    }

    private fun onExtend(delta: Int) {
        if (delta < 0) {
            stats.rejectedCount++
            return
        }
        if (delta == 0) {
            commit(model, false, false, false)
            return
        }
        val rawBand = model.band + delta
        val newBand = rawBand.coerceIn(0, BAND_MAX)
        val clamped = newBand != rawBand
        // petal 本次未改写，fullPetal 必须保留旧值；band 改写后才回读 denseBand。
        val bandSet = true
        val petalSet = false
        val denseBand = if (bandSet) newBand >= BAND_FLAG else model.denseBand
        val fullPetal = model.fullPetal
        commit(AnthemionModel(newBand, model.petal, denseBand, fullPetal), clamped, bandSet, petalSet)
    }

    private fun onWiden(delta: Int) {
        if (delta < 0) {
            stats.rejectedCount++
            return
        }
        if (delta == 0) {
            commit(model, false, false, false)
            return
        }
        val rawPetal = model.petal + delta
        val newPetal = rawPetal.coerceIn(0, PETAL_MAX)
        val clamped = newPetal != rawPetal
        // band 本次未改写，denseBand 必须保留旧值；petal 改写后才回读 fullPetal。
        val bandSet = false
        val petalSet = true
        val denseBand = model.denseBand
        val fullPetal = if (petalSet) newPetal >= PETAL_FLAG else model.fullPetal
        commit(AnthemionModel(model.band, newPetal, denseBand, fullPetal), clamped, bandSet, petalSet)
    }

    private fun onReset() {
        commit(AnthemionModel(), false, false, false)
    }

    private fun commit(next: AnthemionModel, clamped: Boolean, bandSet: Boolean, petalSet: Boolean) {
        val unchanged = next == model
        if (unchanged && !clamped) {
            stats.idempotentCount++
            return
        }
        stats.successCount++
        if (clamped) {
            stats.clampedCount++
        }
        if (bandSet && next.denseBand) {
            stats.denseBandCount++
        }
        if (petalSet && next.fullPetal) {
            stats.fullPetalCount++
        }
        model = next
    }

    private fun scorePermille(): Int = floor(score() * 10000.0 + 0.5).toInt()

    companion object {
        /** 空基线宿主。 */
        val Empty = AnthemionHost()
    }
}

/** 花带上界（含）。 */
private const val BAND_MAX: Int = 320

/** 花瓣上界（含）。 */
private const val PETAL_MAX: Int = 24

/** 密带阈值：band >= 256。 */
private const val BAND_FLAG: Int = 256

/** 满瓣阈值：petal >= 20。 */
private const val PETAL_FLAG: Int = 20

/** 花带项权重（score 折算）。 */
private const val WEIGHT_BAND: Double = 0.45

/** 花瓣项权重（score 折算）。 */
private const val WEIGHT_PETAL: Double = 0.55
