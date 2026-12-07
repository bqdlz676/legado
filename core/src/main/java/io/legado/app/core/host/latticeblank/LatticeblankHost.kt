package io.legado.app.core.host.latticeblank

/**
 * 菱格压印 · 空态收口状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单主题：菱边为 0 / 版心非法 / 压深为 0 三种空态 → 文案键 + 建议）：
 * - 逐项判定三种空态并收集命中项；无命中落 [BlankStage.Ready]；
 * - 单项命中落 [BlankStage.Empty]，携带该空态文案键与建议；
 * - 多项命中落 [BlankStage.Degraded]，合并为复合空态键；Fault 落 [BlankStage.Failed]。
 */
class LatticeblankHost {

    /** 当前空态快照（不可变，外部只读）。 */
    var state: BlankLayout = BlankLayout(key = "", suggestion = "", hitCount = 0, nowMs = 0L)
        private set

    /** 宿主显式状态。 */
    var stage: BlankStage = BlankStage.Ready
        private set

    /** Failed 携带的原因；常规态为空串哨兵，不做 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BlankVerdict = BlankVerdict.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: LatticeblankStats = LatticeblankStats.Empty
        private set

    /** 事件入口。 */
    fun dispatch(event: BlankEvent): BlankLayout {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is BlankEvent.Check -> onCheck(event.edge, event.width, event.height, event.depth, event.nowMs)
            is BlankEvent.Fault -> onFault(event.reason, event.nowMs)
            BlankEvent.Reset -> onReset()
        }
        return state
    }

    private fun onCheck(edge: Int, width: Int, height: Int, depth: Int, nowMs: Long) {
        val hits = collectHits(edge, width, height, depth)
        stats = stats.copy(checkCount = stats.checkCount + 1)
        when (hits.size) {
            0 -> {
                stats = stats.copy(readyCount = stats.readyCount + 1)
                stage = BlankStage.Ready
                lastMark = BlankVerdict.PLAIN
                reason = ""
                publish(KEY_READY, SUGGEST_READY, 0, nowMs)
            }
            1 -> {
                val hit = hits[0]
                stats = stats.copy(blankCount = stats.blankCount + 1)
                stage = BlankStage.Empty
                lastMark = BlankVerdict.BLANK
                reason = ""
                publish(hit.first, hit.second, 1, nowMs)
            }
            else -> {
                stats = stats.copy(compoundCount = stats.compoundCount + 1)
                stage = BlankStage.Degraded
                lastMark = BlankVerdict.COMPOUND
                reason = ""
                publish(KEY_COMPOUND, SUGGEST_COMPOUND, hits.size, nowMs)
            }
        }
    }

    private fun onFault(reason: String, nowMs: Long) {
        stats = stats.copy(failedCount = stats.failedCount + 1)
        stage = BlankStage.Failed
        lastMark = BlankVerdict.INVALID
        this.reason = reason
        publish("", "", 0, nowMs)
    }

    private fun onReset() {
        stage = BlankStage.Ready
        lastMark = BlankVerdict.PLAIN
        reason = ""
        publish("", "", 0, nowMs = 0L)
    }

    /** 逐项收集空态命中；每项为「文案键 → 建议」。 */
    private fun collectHits(edge: Int, width: Int, height: Int, depth: Int): List<Pair<String, String>> {
        val hits = mutableListOf<Pair<String, String>>()
        if (edge == 0) {
            hits.add(KEY_EDGE_ZERO to SUGGEST_EDGE_ZERO)
        }
        if (width <= 0 || height <= 0) {
            hits.add(KEY_FRAME_INVALID to SUGGEST_FRAME_INVALID)
        }
        if (depth == 0) {
            hits.add(KEY_DEPTH_ZERO to SUGGEST_DEPTH_ZERO)
        }
        return hits
    }

    private fun publish(key: String, suggestion: String, hitCount: Int, nowMs: Long) {
        state = BlankLayout(key = key, suggestion = suggestion, hitCount = hitCount, nowMs = nowMs)
    }

    private companion object {
        const val KEY_READY = ""
        const val KEY_EDGE_ZERO = "lattice.blank.edge_zero"
        const val KEY_FRAME_INVALID = "lattice.blank.frame_invalid"
        const val KEY_DEPTH_ZERO = "lattice.blank.depth_zero"
        const val KEY_COMPOUND = "lattice.blank.compound"

        const val SUGGEST_READY = "排版有效，可落版压印"
        const val SUGGEST_EDGE_ZERO = "菱边需大于 0，请调整压印单元尺寸"
        const val SUGGEST_FRAME_INVALID = "版心宽高需为正数，请核对页面尺寸"
        const val SUGGEST_DEPTH_ZERO = "压深需大于 0，请补充压印深度"
        const val SUGGEST_COMPOUND = "多项空态并存，请逐项补齐菱边、版心与压深"
    }
}
