package io.legado.app.core.host.inkpalegreen4

import kotlin.math.floor

/**
 * 淡绿釉宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * 三个 Double 数值字段白垩/水洗/罩色各配一个可回落 flag；守卫口径：只回读本次被
 * 改写字段对应的派生 flag，未改写的字段保留旧值，不重算。NaN 与 ±Inf 一律拒绝。
 */
class ChalkTintHost {

    private var model: ChalkTintModel = ChalkTintModel()
    private val stats: ChalkTintStats = ChalkTintStats()

    /** 对外只读快照；键序与 Model 字段声明顺序一致，scorePermille 收尾。
     *  Double 字段按万分之一缩放取整入 Int 快照；flag 0/1。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "chalk" to scaled(model.chalk),
        "wash" to scaled(model.wash),
        "tint" to scaled(model.tint),
        "matte" to if (model.matte) 1 else 0,
        "fluid" to if (model.fluid) 1 else 0,
        "tinted" to if (model.tinted) 1 else 0,
        "scorePermille" to scorePermille(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "rejectedCount" to stats.rejectedCount,
        "clampedCount" to stats.clampedCount,
        "matteCount" to stats.matteCount,
        "fluidCount" to stats.fluidCount,
        "tintedCount" to stats.tintedCount,
        "idempotentCount" to stats.idempotentCount,
        "successCount" to stats.successCount,
    )

    /** 综合釉色分：白垩 0.5，水洗 0.3，罩色 0.2。 */
    fun score(): Double =
        0.5 * (model.chalk / CHALK_BASE) + 0.3 * (model.wash / WASH_BASE) + 0.2 * model.tint

    /** 当前不可变状态。 */
    fun state(): ChalkTintModel = model

    /** 投递一个事件；eventTotal 先记，拒绝路径只再加 rejectedCount。 */
    fun dispatch(event: ChalkTintEvent) {
        stats.eventTotal++
        when (event) {
            is ChalkTintEvent.Blend -> onBlend(event.chalk, event.wash, event.tint)
            is ChalkTintEvent.Add -> onAdd(event.delta)
            is ChalkTintEvent.Thin -> onThin(event.delta)
            is ChalkTintEvent.Tone -> onTone(event.delta)
            ChalkTintEvent.Reset -> onReset()
        }
    }

    private fun onBlend(rawChalk: Double, rawWash: Double, rawTint: Double) {
        if (!rawChalk.isFinite() || !rawWash.isFinite() || !rawTint.isFinite()) {
            stats.rejectedCount++
            return
        }
        val newChalk = rawChalk.coerceIn(CHALK_MIN, CHALK_MAX)
        val newWash = rawWash.coerceIn(WASH_MIN, WASH_MAX)
        val newTint = rawTint.coerceIn(TINT_MIN, TINT_MAX)
        val clamped = newChalk != rawChalk || newWash != rawWash || newTint != rawTint
        // 守卫口径：三个字段本次都被改写，才各自回读对应 flag。
        val matte = newChalk >= MATTE_FLAG
        val fluid = newWash >= FLUID_FLAG
        val tinted = newTint >= TINTED_FLAG
        commit(
            ChalkTintModel(newChalk, newWash, newTint, matte, fluid, tinted),
            clamped,
            chalkSet = true,
            washSet = true,
            tintSet = true,
        )
    }

    private fun onAdd(delta: Double) {
        if (!delta.isFinite()) {
            stats.rejectedCount++
            return
        }
        val rawChalk = model.chalk + delta
        val newChalk = rawChalk.coerceIn(CHALK_MIN, CHALK_MAX)
        val clamped = newChalk != rawChalk
        // 守卫：chalk 改写才回读 matte；wash/tint 未改写，对应 flag 保留旧值。
        val matte = newChalk >= MATTE_FLAG
        commit(
            ChalkTintModel(newChalk, model.wash, model.tint, matte, model.fluid, model.tinted),
            clamped,
            chalkSet = true,
            washSet = false,
            tintSet = false,
        )
    }

    private fun onThin(delta: Double) {
        if (!delta.isFinite()) {
            stats.rejectedCount++
            return
        }
        val rawWash = model.wash + delta
        val newWash = rawWash.coerceIn(WASH_MIN, WASH_MAX)
        val clamped = newWash != rawWash
        // 守卫：wash 改写才回读 fluid；chalk/tint 未改写，对应 flag 保留旧值。
        val fluid = newWash >= FLUID_FLAG
        commit(
            ChalkTintModel(model.chalk, newWash, model.tint, model.matte, fluid, model.tinted),
            clamped,
            chalkSet = false,
            washSet = true,
            tintSet = false,
        )
    }

    private fun onTone(delta: Double) {
        if (!delta.isFinite()) {
            stats.rejectedCount++
            return
        }
        val rawTint = model.tint + delta
        val newTint = rawTint.coerceIn(TINT_MIN, TINT_MAX)
        val clamped = newTint != rawTint
        // 守卫：tint 改写才回读 tinted；chalk/wash 未改写，对应 flag 保留旧值。
        val tinted = newTint >= TINTED_FLAG
        commit(
            ChalkTintModel(model.chalk, model.wash, newTint, model.matte, model.fluid, tinted),
            clamped,
            chalkSet = false,
            washSet = false,
            tintSet = true,
        )
    }

    private fun onReset() {
        commit(ChalkTintModel(), false, chalkSet = false, washSet = false, tintSet = false)
    }

    private fun commit(
        next: ChalkTintModel,
        clamped: Boolean,
        chalkSet: Boolean,
        washSet: Boolean,
        tintSet: Boolean,
    ) {
        val unchanged = next == model
        if (unchanged && !clamped) {
            stats.idempotentCount++
            return
        }
        stats.successCount++
        if (clamped) {
            stats.clampedCount++
        }
        if (chalkSet && next.matte) {
            stats.matteCount++
        }
        if (washSet && next.fluid) {
            stats.fluidCount++
        }
        if (tintSet && next.tinted) {
            stats.tintedCount++
        }
        model = next
    }

    private fun scorePermille(): Int = floor(score() * 10000.0 + 0.5).toInt()

    private fun scaled(value: Double): Int = floor(value * 10000.0 + 0.5).toInt()

    companion object {
        /** 空基线宿主。 */
        val Empty = ChalkTintHost()

        // 为什么放在 companion：const 只允许顶层/命名对象/companion，类体实例属性不能加 const；
        // 这些是编译期边界常量，不随实例变化，收敛到 companion 既合法又不重复建字段。
        /** 白垩分量区间下界。 */
        private const val CHALK_MIN: Double = 0.0
        /** 白垩分量区间上界。 */
        private const val CHALK_MAX: Double = 10.0
        /** 白垩归一满量程：10.0 时白垩项满额（判据③）。 */
        private const val CHALK_BASE: Double = 10.0
        /** 水洗分量区间下界。 */
        private const val WASH_MIN: Double = 0.0
        /** 水洗分量区间上界。 */
        private const val WASH_MAX: Double = 2.0
        /** 水洗归一满量程：2.0 时水洗项满额（判据③）。 */
        private const val WASH_BASE: Double = 2.0
        /** 罩色分量区间下界。 */
        private const val TINT_MIN: Double = 0.0
        /** 罩色分量区间上界。 */
        private const val TINT_MAX: Double = 1.0
        /** 哑光判定线：chalk >= 7.5 置 matte。 */
        private const val MATTE_FLAG: Double = 7.5
        /** 流釉判定线：wash >= 1.5 置 fluid。 */
        private const val FLUID_FLAG: Double = 1.5
        /** 罩色判定线：tint >= 0.6 置 tinted。 */
        private const val TINTED_FLAG: Double = 0.6
    }
}
