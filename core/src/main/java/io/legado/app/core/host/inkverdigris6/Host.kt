package io.legado.app.core.host.inkverdigris6

import kotlin.math.floor

/**
 * 铜绿沉积宿主：纯 JVM 纯函数式状态机。
 * 为什么无时钟无随机：状态迁移完全由事件序列决定，确定性可复算；
 * 不依赖 android、java.io、反射、线程与协程。
 */
class CoatHost {

    private var model: VerdigrisCoatModel = VerdigrisCoatModel()
    private var stats: CoatStats = CoatStats()

    /** 对外只读快照；键序与 Model 字段声明顺序一致，scorePermille 收尾。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "coat" to model.coat.toInt(),
        "damp" to model.damp.toInt(),
        "crusted" to if (model.crusted) 1 else 0,
        "humid" to if (model.humid) 1 else 0,
        "scorePermille" to scorePermille(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "rejectedCount" to stats.rejectedCount,
        "clampedCount" to stats.clampedCount,
        "crustedCount" to stats.crustedCount,
        "humidCount" to stats.humidCount,
        "idempotentCount" to stats.idempotentCount,
        "successCount" to stats.successCount,
    )

    /** 综合沉积分：厚度占 0.45，湿度占 0.55。 */
    fun score(): Double = 0.45 * (model.coat / 7.0) + 0.55 * (model.damp / 2.5)

    /** 当前不可变状态。 */
    fun state(): VerdigrisCoatModel = model

    /** 投递一个事件；eventTotal 先记，拒绝路径只再加 rejectedCount。 */
    fun dispatch(event: CoatEvent) {
        stats.eventTotal++
        when (event) {
            is CoatEvent.Spread -> onSpread(event.coat, event.damp)
            is CoatEvent.Layer -> onLayer(event.delta)
            is CoatEvent.Dry -> onDry(event.delta)
            CoatEvent.Reset -> onReset()
        }
    }

    private fun onSpread(rawCoat: Double, rawDamp: Double) {
        // 非有限值（NaN / ±Infinity）一律拒绝，状态与其余计数不变。
        if (!rawCoat.isFinite() || !rawDamp.isFinite()) {
            stats.rejectedCount++
            return
        }
        val newCoat = rawCoat.coerceIn(COAT_MIN, COAT_MAX)
        val newDamp = rawDamp.coerceIn(DAMP_MIN, DAMP_MAX)
        val clamped = newCoat != rawCoat || newDamp != rawDamp
        // 守卫口径：coat/damp 本次都被改写，才各自回读对应 flag；未改写字段保留旧值。
        val coatSet = true
        val dampSet = true
        val crusted = if (coatSet) newCoat >= CRUSTED_FLAG else model.crusted
        val humid = if (dampSet) newDamp >= HUMID_FLAG else model.humid
        commit(VerdigrisCoatModel(newCoat, newDamp, crusted, humid), clamped, coatSet, dampSet)
    }

    private fun onLayer(delta: Double) {
        if (!delta.isFinite()) {
            stats.rejectedCount++
            return
        }
        val rawCoat = model.coat + delta
        val newCoat = rawCoat.coerceIn(COAT_MIN, COAT_MAX)
        val clamped = newCoat != rawCoat
        // damp 本次未改写，humid 必须保留旧值；coat 改写后才回读 crusted。
        val coatSet = true
        val dampSet = false
        val crusted = if (coatSet) newCoat >= CRUSTED_FLAG else model.crusted
        val humid = model.humid
        commit(VerdigrisCoatModel(newCoat, model.damp, crusted, humid), clamped, coatSet, dampSet)
    }

    private fun onDry(delta: Double) {
        if (!delta.isFinite()) {
            stats.rejectedCount++
            return
        }
        val rawDamp = model.damp + delta
        val newDamp = rawDamp.coerceIn(DAMP_MIN, DAMP_MAX)
        val clamped = newDamp != rawDamp
        // coat 本次未改写，crusted 必须保留旧值；damp 改写后才回读 humid。
        val coatSet = false
        val dampSet = true
        val crusted = model.crusted
        val humid = if (dampSet) newDamp >= HUMID_FLAG else model.humid
        commit(VerdigrisCoatModel(model.coat, newDamp, crusted, humid), clamped, coatSet, dampSet)
    }

    private fun onReset() {
        commit(VerdigrisCoatModel(), false, false, false)
    }

    private fun commit(next: VerdigrisCoatModel, clamped: Boolean, coatSet: Boolean, dampSet: Boolean) {
        val unchanged = next == model
        if (unchanged && !clamped) {
            stats.idempotentCount++
            return
        }
        stats.successCount++
        if (clamped) {
            stats.clampedCount++
        }
        if (coatSet && next.crusted) {
            stats.crustedCount++
        }
        if (dampSet && next.humid) {
            stats.humidCount++
        }
        model = next
    }

    private fun scorePermille(): Int = floor(score() * 10000.0 + 0.5).toInt()

    companion object {
        /** 空基线宿主。 */
        val Empty = CoatHost()

        // 为什么放在 companion：const 只允许顶层/命名对象/companion，类体实例属性不能加 const；
        // 这些是编译期边界常量，不随实例变化，收敛到 companion 既合法又不重复建字段。
        /** 沉积厚度区间下界。 */
        private const val COAT_MIN: Double = 0.0
        /** 沉积厚度区间上界。 */
        private const val COAT_MAX: Double = 7.0
        /** 湿度区间下界。 */
        private const val DAMP_MIN: Double = 0.0
        /** 湿度区间上界。 */
        private const val DAMP_MAX: Double = 2.5
        /** 结壳判定线：coat >= 5.25 置 crusted。 */
        private const val CRUSTED_FLAG: Double = 5.25
        /** 潮湿判定线：damp >= 1.75 置 humid。 */
        private const val HUMID_FLAG: Double = 1.75
    }
}
