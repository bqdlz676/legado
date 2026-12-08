package io.legado.app.core.host.shelfmeniscus2

import kotlin.math.floor

/**
 * 弯月面液位校准宿主：纯 JVM 纯函数式状态机。
 *
 * 为什么无时钟无随机：状态迁移完全由事件序列决定，确定性可复算；
 * 不依赖平台类型、文件 IO、反射、线程与协程。
 */
class MeniscusHost {

    private var model: MeniscusModel = MeniscusModel()
    private val stats: MeniscusStats = MeniscusStats()

    /** 对外只读快照；键序与 Model 字段声明顺序一致，scorePermille 收尾。 */
    fun snapshot(): Map<String, Int> = mapOf(
        "edge" to model.edge,
        "depth" to model.depth,
        "ragged" to if (model.ragged) 1 else 0,
        "brimming" to if (model.brimming) 1 else 0,
        "scorePermille" to scorePermille(),
    )

    /** 累计统计只读快照。 */
    fun statsSnapshot(): Map<String, Int> = mapOf(
        "eventTotal" to stats.eventTotal,
        "rejectedCount" to stats.rejectedCount,
        "clampedCount" to stats.clampedCount,
        "raggedCount" to stats.raggedCount,
        "brimmingCount" to stats.brimmingCount,
        "idempotentCount" to stats.idempotentCount,
        "successCount" to stats.successCount,
    )

    /** 综合校准分：边沿权重 0.4，深度权重 0.6。 */
    fun score(): Double = 0.4 * (model.edge / 240.0) + 0.6 * (model.depth / 96.0)

    /** 当前不可变状态。 */
    fun state(): MeniscusModel = model

    /** 投递一个事件；eventTotal 先记，拒绝路径只再加 rejectedCount。 */
    fun dispatch(event: MeniscusEvent) {
        stats.eventTotal++
        when (event) {
            is MeniscusEvent.Adjust -> onAdjust(event.edge, event.depth)
            is MeniscusEvent.Raise -> onRaise(event.delta)
            is MeniscusEvent.Trim -> onTrim(event.delta)
            MeniscusEvent.Reset -> onReset()
        }
    }

    private fun onAdjust(rawEdge: Int, rawDepth: Int) {
        if (rawEdge < 0 || rawDepth < 0) {
            stats.rejectedCount++
            return
        }
        val newEdge = rawEdge.coerceIn(0, 240)
        val newDepth = rawDepth.coerceIn(0, 96)
        val clamped = newEdge != rawEdge || newDepth != rawDepth
        // 守卫口径：edge/depth 本次都被改写，才回读对应 flag；未改写字段保留旧值。
        val edgeSet = true
        val depthSet = true
        val ragged = if (edgeSet) newEdge > EDGE_RAGGED_MIN else model.ragged
        val brimming = if (depthSet) newDepth >= DEPTH_BRIM_MIN else model.brimming
        commit(MeniscusModel(newEdge, newDepth, ragged, brimming), clamped)
    }

    private fun onRaise(delta: Int) {
        if (delta < 0) {
            stats.rejectedCount++
            return
        }
        if (delta == 0) {
            commit(model, false)
            return
        }
        val newEdge = model.edge
        val rawDepth = model.depth + delta
        val newDepth = rawDepth.coerceIn(0, 96)
        val clamped = newDepth != rawDepth
        // edge 本次未改写，ragged 必须保留旧值；depth 改写后才回读 brimming。
        val edgeSet = false
        val depthSet = true
        val ragged = if (edgeSet) newEdge > EDGE_RAGGED_MIN else model.ragged
        val brimming = if (depthSet) newDepth >= DEPTH_BRIM_MIN else model.brimming
        commit(MeniscusModel(model.edge, newDepth, ragged, brimming), clamped)
    }

    private fun onTrim(delta: Int) {
        if (delta < 0) {
            stats.rejectedCount++
            return
        }
        if (delta == 0) {
            commit(model, false)
            return
        }
        val newEdge = model.edge
        val rawDepth = model.depth - delta
        val newDepth = rawDepth.coerceIn(0, 96)
        val clamped = newDepth != rawDepth
        // 同 Raise：edge 未改写，ragged 保留旧值。
        val edgeSet = false
        val depthSet = true
        val ragged = if (edgeSet) newEdge > EDGE_RAGGED_MIN else model.ragged
        val brimming = if (depthSet) newDepth >= DEPTH_BRIM_MIN else model.brimming
        commit(MeniscusModel(model.edge, newDepth, ragged, brimming), clamped)
    }

    private fun onReset() {
        commit(MeniscusModel(0, 0, false, false), false)
    }

    private fun commit(next: MeniscusModel, clamped: Boolean) {
        val unchanged = next == model
        if (unchanged && !clamped) {
            stats.idempotentCount++
            return
        }
        stats.successCount++
        if (clamped) {
            stats.clampedCount++
        }
        if (next.ragged) {
            stats.raggedCount++
        }
        if (next.brimming) {
            stats.brimmingCount++
        }
        model = next
    }

    private fun scorePermille(): Int = floor(score() * 10000.0 + 0.5).toInt()

    companion object {
        /** 破烂门槛：边沿超过此值记 ragged。 */
        const val EDGE_RAGGED_MIN = 180

        /** 满溢门槛：深度达到此值记 brimming。 */
        const val DEPTH_BRIM_MIN = 80

        /** 空基线宿主。 */
        val Empty = MeniscusHost()
    }
}
