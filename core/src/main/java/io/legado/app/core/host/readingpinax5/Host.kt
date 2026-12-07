package io.legado.app.core.host.readingpinax5

import kotlin.math.floor

/**
 * 木牍条数与栏距宿主：纯 JVM 纯函数式状态机。
 * 为什么无时钟无随机：状态迁移完全由事件序列决定，确定性可复算；
 * 不依赖 android、java.io、反射、线程与协程。
 */
class SlipGapHost {

    private var model: SlipGapModel = SlipGapModel()
    private val stats: SlipGapStats = SlipGapStats()

    /** 对外只读快照；键序与 Model 字段声明顺序一致，scorePermille 收尾。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "slips" to model.slips,
        "gap" to model.gap,
        "tight" to if (model.tight) 1 else 0,
        "spaced" to if (model.spaced) 1 else 0,
        "even" to if (model.even) 1 else 0,
        "scorePermille" to scorePermille(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "rejectedCount" to stats.rejectedCount,
        "clampedCount" to stats.clampedCount,
        "tightCount" to stats.tightCount,
        "spacedCount" to stats.spacedCount,
        "evenCount" to stats.evenCount,
        "idempotentCount" to stats.idempotentCount,
        "successCount" to stats.successCount,
    )

    /** 综合排牍分：slips 权重 0.6，gap 权重 0.4；不受 latch 影响。 */
    fun score(): Double = 0.6 * (model.slips / 32.0) + 0.4 * (model.gap / 8.0)

    /** 当前不可变状态。 */
    fun state(): SlipGapModel = model

    /** 投递一个事件；eventTotal 先记，拒绝路径只再加 rejectedCount。 */
    fun dispatch(event: SlipGapEvent) {
        stats.eventTotal++
        when (event) {
            is SlipGapEvent.Cut -> onCut(event.slips, event.gap)
            is SlipGapEvent.Insert -> onInsert(event.delta)
            is SlipGapEvent.Widen -> onWiden(event.delta)
            SlipGapEvent.Reset -> onReset()
        }
    }

    private fun onCut(rawSlips: Int, rawGap: Int) {
        // 拒绝口径：任一字段为负即整事件拒绝，不做部分写入。
        if (rawSlips < 0 || rawGap < 0) {
            stats.rejectedCount++
            return
        }
        val newSlips = rawSlips.coerceIn(0, 32)
        val newGap = rawGap.coerceIn(0, 8)
        val clamped = newSlips != rawSlips || newGap != rawGap
        // 守卫口径：slips / gap 本次都被改写，才各自回读对应 flag。
        val slipsSet = true
        val gapSet = true
        // tight 为 latch：候选真或旧值真，一旦置真不回落。
        val tight = newSlips >= 26 || model.tight
        val spaced = newGap >= 6
        // even 为组合条件、非 latch：按新 slips 与新 gap 共同回读 slips>=16 且 gap<=2。
        val even = newSlips >= 16 && newGap <= 2
        commit(SlipGapModel(newSlips, newGap, tight, spaced, even), clamped, slipsSet, gapSet)
    }

    private fun onInsert(delta: Int) {
        // 负 delta 合法：先加到当前 slips 再按区间钳制，不拒绝、也不一律钳到 0。
        val rawSlips = model.slips + delta
        val newSlips = rawSlips.coerceIn(0, 32)
        val clamped = newSlips != rawSlips
        // gap 本次未改写，spaced 必须保留旧值。
        val slipsSet = true
        val gapSet = false
        val tight = newSlips >= 26 || model.tight
        val spaced = model.spaced
        // 组合 even：slips 被改写，按新 slips 与旧 gap 共同回读。
        val even = newSlips >= 16 && model.gap <= 2
        commit(SlipGapModel(newSlips, model.gap, tight, spaced, even), clamped, slipsSet, gapSet)
    }

    private fun onWiden(delta: Int) {
        // 负 delta 合法：先加到当前 gap 再按区间钳制，不拒绝、也不一律钳到 0。
        val rawGap = model.gap + delta
        val newGap = rawGap.coerceIn(0, 8)
        val clamped = newGap != rawGap
        // slips 本次未改写，tight 必须保留旧值。
        val slipsSet = false
        val gapSet = true
        val tight = model.tight
        val spaced = newGap >= 6
        // 组合 even：gap 被改写，按旧 slips 与新 gap 共同回读。
        val even = model.slips >= 16 && newGap <= 2
        commit(SlipGapModel(model.slips, newGap, tight, spaced, even), clamped, slipsSet, gapSet)
    }

    private fun onReset() {
        // Reset 清零全部状态，latch 一并解除。
        commit(SlipGapModel(0, 0, false, false, false), false, slipsSet = false, gapSet = false)
    }

    private fun commit(next: SlipGapModel, clamped: Boolean, slipsSet: Boolean, gapSet: Boolean) {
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
        if (gapSet && next.spaced) {
            stats.spacedCount++
        }
        if ((slipsSet || gapSet) && next.even) {
            stats.evenCount++
        }
        model = next
    }

    private fun scorePermille(): Int = floor(score() * 10000.0 + 0.5).toInt()

    companion object {
        /** 空基线宿主。 */
        val Empty = SlipGapHost()
    }
}
