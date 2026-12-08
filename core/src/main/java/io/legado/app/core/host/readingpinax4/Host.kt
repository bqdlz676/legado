package io.legado.app.core.host.readingpinax4

import kotlin.math.floor

/**
 * 木牍条数与栏距宿主：纯 JVM 纯函数式状态机。
 * 为什么无时钟无随机：状态迁移完全由事件序列决定，确定性可复算；
 * 不依赖 android、java.io、反射、线程与协程。
 */
class SlipHost {

    private var model: SlipModel = SlipModel()
    private val stats: SlipStats = SlipStats()

    /** 对外只读快照；键序与 Model 字段声明顺序一致，scorePermille 收尾。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "slips" to model.slips,
        "gap" to model.gap,
        "tight" to if (model.tight) 1 else 0,
        "spaced" to if (model.spaced) 1 else 0,
        "scorePermille" to scorePermille(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "rejectedCount" to stats.rejectedCount,
        "clampedCount" to stats.clampedCount,
        "tightCount" to stats.tightCount,
        "spacedCount" to stats.spacedCount,
        "idempotentCount" to stats.idempotentCount,
        "successCount" to stats.successCount,
    )

    /** 综合排牍分：slips 权重 0.55，gap 权重 0.45；不受 latch 影响。 */
    fun score(): Double = 0.55 * (model.slips / 36.0) + 0.45 * (model.gap / 10.0)

    /** 当前不可变状态。 */
    fun state(): SlipModel = model

    /** 投递一个事件；eventTotal 先记，拒绝路径只再加 rejectedCount。 */
    fun dispatch(event: SlipEvent) {
        stats.eventTotal++
        when (event) {
            is SlipEvent.Cut -> onCut(event.slips, event.gap)
            is SlipEvent.Insert -> onInsert(event.delta)
            is SlipEvent.Widen -> onWiden(event.delta)
            SlipEvent.Reset -> onReset()
        }
    }

    private fun onCut(rawSlips: Int, rawGap: Int) {
        // 拒绝口径：任一字段为负即整事件拒绝，不做部分写入。
        if (rawSlips < 0 || rawGap < 0) {
            stats.rejectedCount++
            return
        }
        val newSlips = rawSlips.coerceIn(0, 36)
        val newGap = rawGap.coerceIn(0, 10)
        val clamped = newSlips != rawSlips || newGap != rawGap
        // 守卫口径：slips / gap 本次都被改写，才各自回读对应 flag。
        val slipsSet = true
        val gapSet = true
        // tight 为 latch：候选真或旧值真，一旦置真不回落。
        val tight = if (slipsSet) newSlips >= 30 || model.tight else model.tight
        val spaced = if (gapSet) newGap >= 7 else model.spaced
        commit(SlipModel(newSlips, newGap, tight, spaced), clamped, slipsSet, gapSet)
    }

    private fun onInsert(delta: Int) {
        // 负 delta 合法：先加到当前 slips 再按区间钳制，不拒绝、也不一律钳到 0。
        val rawSlips = model.slips + delta
        val newSlips = rawSlips.coerceIn(0, 36)
        val clamped = newSlips != rawSlips
        // gap 本次未改写，spaced 必须保留旧值。
        val slipsSet = true
        val gapSet = false
        val tight = if (slipsSet) newSlips >= 30 || model.tight else model.tight
        val spaced = model.spaced
        commit(SlipModel(newSlips, model.gap, tight, spaced), clamped, slipsSet, gapSet)
    }

    private fun onWiden(delta: Int) {
        // 负 delta 合法：先加到当前 gap 再按区间钳制，不拒绝、也不一律钳到 0。
        val rawGap = model.gap + delta
        val newGap = rawGap.coerceIn(0, 10)
        val clamped = newGap != rawGap
        // slips 本次未改写，tight 必须保留旧值。
        val slipsSet = false
        val gapSet = true
        val tight = model.tight
        val spaced = if (gapSet) newGap >= 7 else model.spaced
        commit(SlipModel(model.slips, newGap, tight, spaced), clamped, slipsSet, gapSet)
    }

    private fun onReset() {
        // Reset 清零全部状态，latch 一并解除。
        commit(SlipModel(0, 0, false, false), false, slipsSet = false, gapSet = false)
    }

    private fun commit(next: SlipModel, clamped: Boolean, slipsSet: Boolean, gapSet: Boolean) {
        val unchanged = next == model
        if (unchanged && !clamped) {
            stats.idempotentCount++
            return
        }
        stats.successCount++
        if (clamped) {
            stats.clampedCount++
        }
        // tight 仅在本事件把 latch 从 false 抬到 true 那一次计数；锁真后保留不重复计。
        if (slipsSet && next.tight && !model.tight) {
            stats.tightCount++
        }
        // spaced 仅在本事件把标记从 false 抬到 true 那一次计数；回落再入另计一次。
        if (gapSet && next.spaced && !model.spaced) {
            stats.spacedCount++
        }
        model = next
    }

    private fun scorePermille(): Int = floor(score() * 10000.0 + 0.5).toInt()

    companion object {
        /** 空基线宿主。 */
        val Empty = SlipHost()
    }
}
