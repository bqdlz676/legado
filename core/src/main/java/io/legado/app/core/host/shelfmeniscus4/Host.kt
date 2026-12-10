package io.legado.app.core.host.shelfmeniscus4

import kotlin.math.floor

// 域内阈值与置真标记：const 只允许出现在顶层 / 命名对象 / companion，
// 不能挂在类实例作用域；这些常量仅此文件使用，故提为顶层 private const。
private const val RIM_MIN: Int = 0
private const val RIM_MAX: Int = 160
private const val BOW_MIN: Int = 0
private const val BOW_MAX: Int = 48
private const val LIP_MIN: Int = 0
private const val LIP_MAX: Int = 8
private const val SHARP_FLAG: Int = 120
private const val BOWED_FLAG: Int = 36
private const val LIPPED_FLAG: Int = 6

/**
 * 液面边缘宿主：纯 JVM 纯函数式状态机，无时钟、无随机、无平台类型。
 *
 * 三个数值字段缘/弯/唇各配一个可回落 flag；守卫口径：只回读本次被改写字段对应的
 * 派生 flag，未改写的字段保留旧值，不重算。score 只由三个数值决定。
 */
class RimEdgeHost {

    private var model: RimEdgeModel = RimEdgeModel()
    private val stats: RimEdgeStats = RimEdgeStats()

    /** 对外只读快照；键序与 Model 字段声明顺序一致，scorePermille 收尾。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "rim" to model.rim,
        "bow" to model.bow,
        "lip" to model.lip,
        "sharp" to if (model.sharp) 1 else 0,
        "bowed" to if (model.bowed) 1 else 0,
        "lipped" to if (model.lipped) 1 else 0,
        "scorePermille" to scorePermille(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "rejectedCount" to stats.rejectedCount,
        "clampedCount" to stats.clampedCount,
        "sharpCount" to stats.sharpCount,
        "bowedCount" to stats.bowedCount,
        "lippedCount" to stats.lippedCount,
        "idempotentCount" to stats.idempotentCount,
        "successCount" to stats.successCount,
    )

    /** 综合缘边分：缘 0.4，弯 0.4，唇 0.2。 */
    fun score(): Double =
        0.4 * (model.rim / 160.0) + 0.4 * (model.bow / 48.0) + 0.2 * (model.lip / 8.0)

    /** 当前不可变状态。 */
    fun state(): RimEdgeModel = model

    /** 投递一个事件；eventTotal 先记，拒绝路径只再加 rejectedCount。 */
    fun dispatch(event: RimEdgeEvent) {
        stats.eventTotal++
        when (event) {
            is RimEdgeEvent.Seat -> onSeat(event.rim, event.bow, event.lip)
            is RimEdgeEvent.File -> onFile(event.delta)
            is RimEdgeEvent.Depress -> onDepress(event.delta)
            is RimEdgeEvent.Lip -> onLip(event.delta)
            RimEdgeEvent.Reset -> onReset()
        }
    }

    private fun onSeat(rawRim: Int, rawBow: Int, rawLip: Int) {
        if (rawRim < 0 || rawBow < 0 || rawLip < 0) {
            stats.rejectedCount++
            return
        }
        val newRim = rawRim.coerceIn(RIM_MIN, RIM_MAX)
        val newBow = rawBow.coerceIn(BOW_MIN, BOW_MAX)
        val newLip = rawLip.coerceIn(LIP_MIN, LIP_MAX)
        val clamped = newRim != rawRim || newBow != rawBow || newLip != rawLip
        // 守卫口径：三个字段本次都被改写，才各自回读对应 flag。
        val sharp = newRim >= SHARP_FLAG
        val bowed = newBow >= BOWED_FLAG
        val lipped = newLip >= LIPPED_FLAG
        commit(
            RimEdgeModel(newRim, newBow, newLip, sharp, bowed, lipped),
            clamped,
            rimSet = true,
            bowSet = true,
            lipSet = true,
        )
    }

    private fun onFile(delta: Int) {
        val rawRim = model.rim + delta
        val newRim = rawRim.coerceIn(RIM_MIN, RIM_MAX)
        val clamped = newRim != rawRim
        // 守卫：rim 改写才回读 sharp；bow/lip 未改写，对应 flag 保留旧值。
        val sharp = newRim >= SHARP_FLAG
        commit(
            RimEdgeModel(newRim, model.bow, model.lip, sharp, model.bowed, model.lipped),
            clamped,
            rimSet = true,
            bowSet = false,
            lipSet = false,
        )
    }

    private fun onDepress(delta: Int) {
        val rawBow = model.bow + delta
        val newBow = rawBow.coerceIn(BOW_MIN, BOW_MAX)
        val clamped = newBow != rawBow
        // 守卫：bow 改写才回读 bowed；rim/lip 未改写，对应 flag 保留旧值。
        val bowed = newBow >= BOWED_FLAG
        commit(
            RimEdgeModel(model.rim, newBow, model.lip, model.sharp, bowed, model.lipped),
            clamped,
            rimSet = false,
            bowSet = true,
            lipSet = false,
        )
    }

    private fun onLip(delta: Int) {
        val rawLip = model.lip + delta
        val newLip = rawLip.coerceIn(LIP_MIN, LIP_MAX)
        val clamped = newLip != rawLip
        // 守卫：lip 改写才回读 lipped；rim/bow 未改写，对应 flag 保留旧值。
        val lipped = newLip >= LIPPED_FLAG
        commit(
            RimEdgeModel(model.rim, model.bow, newLip, model.sharp, model.bowed, lipped),
            clamped,
            rimSet = false,
            bowSet = false,
            lipSet = true,
        )
    }

    private fun onReset() {
        commit(RimEdgeModel(), false, rimSet = false, bowSet = false, lipSet = false)
    }

    private fun commit(
        next: RimEdgeModel,
        clamped: Boolean,
        rimSet: Boolean,
        bowSet: Boolean,
        lipSet: Boolean,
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
        if (rimSet && next.sharp) {
            stats.sharpCount++
        }
        if (bowSet && next.bowed) {
            stats.bowedCount++
        }
        if (lipSet && next.lipped) {
            stats.lippedCount++
        }
        model = next
    }

    private fun scorePermille(): Int = floor(score() * 10000.0 + 0.5).toInt()

    companion object {
        /** 空基线宿主。 */
        val Empty = RimEdgeHost()
    }
}
