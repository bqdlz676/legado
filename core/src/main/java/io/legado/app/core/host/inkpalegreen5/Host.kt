package io.legado.app.core.host.inkpalegreen5

import kotlin.math.floor

/**
 * 淡绿釉宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * matte 由 chalk 单边阈值决定（chalkSet 守卫）；rich 由乘积 chalk*wash 决定
 * （chalkSet || washSet 守卫）。回读用新值与未改写字段的当前值，禁止拼旧值。
 * score 只由两个数值决定。
 */
class ChalkWashHost {

    private var model: ChalkWashModel = ChalkWashModel()
    private val stats: ChalkWashStats = ChalkWashStats()

    /** 对外只读快照；键序与 Model 字段声明顺序一致，scorePermille 收尾。
     *  Double 字段按万分之一缩放取整入 Int 快照；flag 0/1。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "chalk" to scaled(model.chalk),
        "wash" to scaled(model.wash),
        "matte" to if (model.matte) 1 else 0,
        "rich" to if (model.rich) 1 else 0,
        "scorePermille" to scorePermille(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "rejectedCount" to stats.rejectedCount,
        "clampedCount" to stats.clampedCount,
        "matteCount" to stats.matteCount,
        "richCount" to stats.richCount,
        "idempotentCount" to stats.idempotentCount,
        "successCount" to stats.successCount,
    )

    /** 综合釉色分：粉坯 0.55，釉水 0.45。 */
    fun score(): Double =
        0.55 * (model.chalk / CHALK_MAX) + 0.45 * (model.wash / WASH_MAX)

    /** 当前不可变状态。 */
    fun state(): ChalkWashModel = model

    /** 投递一个事件；eventTotal 先记，拒绝路径只再加 rejectedCount。 */
    fun dispatch(event: ChalkWashEvent) {
        stats.eventTotal++
        when (event) {
            is ChalkWashEvent.Mix -> onMix(event.chalk, event.wash)
            is ChalkWashEvent.Add -> onAdd(event.delta)
            is ChalkWashEvent.Thin -> onThin(event.delta)
            ChalkWashEvent.Reset -> onReset()
        }
    }

    private fun onMix(rawChalk: Double, rawWash: Double) {
        if (!rawChalk.isFinite() || !rawWash.isFinite()) {
            stats.rejectedCount++
            return
        }
        val newChalk = rawChalk.coerceIn(CHALK_MIN, CHALK_MAX)
        val newWash = rawWash.coerceIn(WASH_MIN, WASH_MAX)
        val clamped = newChalk != rawChalk || newWash != rawWash
        // 守卫：两字段本次都改写，matte/rich 都按新值回读。
        val matte = newChalk >= MATTE_THRESHOLD
        val rich = newChalk * newWash >= RICH_THRESHOLD
        commit(
            ChalkWashModel(newChalk, newWash, matte, rich),
            clamped,
            chalkSet = true,
            washSet = true,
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
        // 守卫：chalk 改写即回读 matte；rich 沿用当前 wash 参与乘积。
        val matte = newChalk >= MATTE_THRESHOLD
        val rich = newChalk * model.wash >= RICH_THRESHOLD
        commit(
            ChalkWashModel(newChalk, model.wash, matte, rich),
            clamped,
            chalkSet = true,
            washSet = false,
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
        // 守卫：wash 改写只回读 rich；chalk 未改写，matte 保留旧值。
        val rich = model.chalk * newWash >= RICH_THRESHOLD
        commit(
            ChalkWashModel(model.chalk, newWash, model.matte, rich),
            clamped,
            chalkSet = false,
            washSet = true,
        )
    }

    private fun onReset() {
        commit(ChalkWashModel(), clamped = false, chalkSet = false, washSet = false)
    }

    private fun commit(
        next: ChalkWashModel,
        clamped: Boolean,
        chalkSet: Boolean,
        washSet: Boolean,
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
        if ((chalkSet || washSet) && next.rich) {
            stats.richCount++
        }
        model = next
    }

    private fun scorePermille(): Int = floor(score() * 10000.0 + 0.5).toInt()

    private fun scaled(value: Double): Int = floor(value * 10000.0 + 0.5).toInt()

    companion object {
        /** 空基线宿主。 */
        val Empty = ChalkWashHost()

        // 为什么放在 companion：const 只允许顶层/命名对象/companion，类体实例属性不能加 const；
        // 这些是编译期边界常量，不随实例变化，收敛到 companion 既合法又不重复建字段。
        /** 粉坯分量区间下界。 */
        private const val CHALK_MIN: Double = 0.0
        /** 粉坯分量区间上界。 */
        private const val CHALK_MAX: Double = 9.0
        /** 釉水分量区间下界。 */
        private const val WASH_MIN: Double = 0.0
        /** 釉水分量区间上界。 */
        private const val WASH_MAX: Double = 1.8
        /** 哑光判定线：chalk >= 6.0 置 matte。 */
        private const val MATTE_THRESHOLD: Double = 6.0
        /** 腴润判定线：chalk * wash >= 4.5 置 rich。 */
        private const val RICH_THRESHOLD: Double = 4.5
    }
}
