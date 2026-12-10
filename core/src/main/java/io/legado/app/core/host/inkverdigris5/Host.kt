package io.legado.app.core.host.inkverdigris5

import kotlin.math.floor

/**
 * 铜绿釉宿主：纯 JVM 纯函数式状态机。
 * 为什么无时钟无随机：状态迁移完全由事件序列决定，确定性可复算；
 * 不依赖 android、java.io、反射、线程与协程。
 */
class VerdigrisHost {

    private var model: VerdigrisModel = VerdigrisModel()
    private var stats: VerdigrisStats = VerdigrisStats()

    /** 对外只读快照；键序与 Model 字段声明顺序一致，scorePermille 收尾。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "patina" to model.patina.toInt(),
        "acid" to model.acid.toInt(),
        "crusted" to if (model.crusted) 1 else 0,
        "etched" to if (model.etched) 1 else 0,
        "scorePermille" to scorePermille(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "rejectedCount" to stats.rejectedCount,
        "clampedCount" to stats.clampedCount,
        "crustedCount" to stats.crustedCount,
        "etchedCount" to stats.etchedCount,
        "idempotentCount" to stats.idempotentCount,
        "successCount" to stats.successCount,
    )

    /** 综合釉面分：铜绿与酸度各占 0.5。 */
    fun score(): Double = 0.5 * (model.patina / PATINA_MAX) + 0.5 * (model.acid / ACID_MAX)

    /** 当前不可变状态。 */
    fun state(): VerdigrisModel = model

    /** 投递一个事件；eventTotal 先记，拒绝路径只再加 rejectedCount。 */
    fun dispatch(event: VerdigrisEvent) {
        stats.eventTotal++
        when (event) {
            is VerdigrisEvent.Coat -> onCoat(event.patina, event.acid)
            is VerdigrisEvent.Drip -> onDrip(event.delta)
            is VerdigrisEvent.Wash -> onWash(event.delta)
            VerdigrisEvent.Reset -> onReset()
        }
    }

    private fun onCoat(rawPatina: Double, rawAcid: Double) {
        // 非有限值（NaN / ±Infinity）一律拒绝，状态与其余计数不变。
        if (!rawPatina.isFinite() || !rawAcid.isFinite()) {
            stats.rejectedCount++
            return
        }
        val newPatina = rawPatina.coerceIn(0.0, PATINA_MAX)
        val newAcid = rawAcid.coerceIn(0.0, ACID_MAX)
        val clamped = newPatina != rawPatina || newAcid != rawAcid
        // 守卫口径：patina/acid 本次都被改写，才各自回读对应 flag；未改写字段保留旧值。
        val patinaSet = true
        val acidSet = true
        val crusted = if (patinaSet) newPatina >= PATINA_FLAG else model.crusted
        val etched = if (acidSet) newAcid >= ACID_FLAG else model.etched
        commit(VerdigrisModel(newPatina, newAcid, crusted, etched), clamped, patinaSet, acidSet)
    }

    private fun onDrip(delta: Double) {
        if (!delta.isFinite()) {
            stats.rejectedCount++
            return
        }
        if (delta == 0.0) {
            commit(model, false, false, false)
            return
        }
        val rawPatina = model.patina + delta
        val newPatina = rawPatina.coerceIn(0.0, PATINA_MAX)
        val clamped = newPatina != rawPatina
        // acid 本次未改写，etched 必须保留旧值；patina 改写后才回读 crusted。
        val patinaSet = true
        val acidSet = false
        val crusted = if (patinaSet) newPatina >= PATINA_FLAG else model.crusted
        val etched = model.etched
        commit(VerdigrisModel(newPatina, model.acid, crusted, etched), clamped, patinaSet, acidSet)
    }

    private fun onWash(delta: Double) {
        if (!delta.isFinite()) {
            stats.rejectedCount++
            return
        }
        if (delta == 0.0) {
            commit(model, false, false, false)
            return
        }
        val rawAcid = model.acid + delta
        val newAcid = rawAcid.coerceIn(0.0, ACID_MAX)
        val clamped = newAcid != rawAcid
        // patina 本次未改写，crusted 必须保留旧值；acid 改写后才回读 etched。
        val patinaSet = false
        val acidSet = true
        val crusted = model.crusted
        val etched = if (acidSet) newAcid >= ACID_FLAG else model.etched
        commit(VerdigrisModel(model.patina, newAcid, crusted, etched), clamped, patinaSet, acidSet)
    }

    private fun onReset() {
        commit(VerdigrisModel(), false, false, false)
    }

    private fun commit(next: VerdigrisModel, clamped: Boolean, patinaSet: Boolean, acidSet: Boolean) {
        val unchanged = next == model
        if (unchanged && !clamped) {
            stats.idempotentCount++
            return
        }
        stats.successCount++
        if (clamped) {
            stats.clampedCount++
        }
        if (patinaSet && next.crusted) {
            stats.crustedCount++
        }
        if (acidSet && next.etched) {
            stats.etchedCount++
        }
        model = next
    }

    private fun scorePermille(): Int = floor(score() * 10000.0 + 0.5).toInt()

    companion object {
        /** 空基线宿主。 */
        val Empty = VerdigrisHost()
    }
}

/** 铜绿上界（含）。 */
private const val PATINA_MAX: Double = 6.0

/** 酸度上界（含）。 */
private const val ACID_MAX: Double = 3.0

/** 结壳阈值：patina >= 4.5。 */
private const val PATINA_FLAG: Double = 4.5

/** 蚀刻阈值：acid >= 2.0。 */
private const val ACID_FLAG: Double = 2.0
