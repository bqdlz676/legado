package io.legado.app.core.host.inkosmanthus

import io.legado.app.core.host.inkosmanthus.InkosmanthusEvent
import io.legado.app.core.host.inkosmanthus.InkosmanthusMark
import io.legado.app.core.host.inkosmanthus.InkosmanthusStage
import io.legado.app.core.host.inkosmanthus.InkosmanthusState
import io.legado.app.core.host.inkosmanthus.InkosmanthusStats
import io.legado.app.core.host.inkosmanthus.RingQuery

/**
 * 辉光环序迁移器（纯 JVM，可单测）：按冻结衰减规则产出状态与阶段，不读系统时钟。
 * 判据①环序 0 取满环亮度；②几何衰减 DECAY^ring；③亮度随环序单调不增；
 * ④超界走兜底地板亮度；⑤负环序拒绝、maxRings≤0 落 Failed；⑥四态分流。
 */
class InkosmanthusHost {

    /** 当前辉光快照（不可变，外部只读）。 */
    var state: InkosmanthusState = InkosmanthusState(
        last = null,
        brightness = 0f,
        history = emptyList(),
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InkosmanthusStage = InkosmanthusStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InkosmanthusMark = InkosmanthusMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InkosmanthusStats = InkosmanthusStats.Empty
        private set

    /** 是否出现过 rejected / degraded；一旦出现持续保持 Degraded。 */
    private var degradedSeen: Boolean = false

    /** 最大环数非法后落 Failed，须复位解除。 */
    private var failedSeen: Boolean = false

    /** 事件入口；事件总数无条件累计。 */
    fun dispatch(event: InkosmanthusEvent): InkosmanthusState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InkosmanthusEvent.Query -> onQuery(event.maxRings, event.ring)
            is InkosmanthusEvent.Reset -> onReset()
        }
    }

    private fun onQuery(maxRings: Int, ring: Int): InkosmanthusState {
        // 判据⑤：最大环数非法，落 Failed。
        if (maxRings <= 0) {
            lastMark = InkosmanthusMark.REJECTED
            failedSeen = true
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            refreshStage()
            return state
        }
        // 判据⑤：环序为负拒绝，亮度保持 0。
        if (ring < 0) {
            lastMark = InkosmanthusMark.REJECTED
            degradedSeen = true
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            refreshStage()
            return state
        }
        // 判据④：环序超界走兜底地板亮度。
        val brightness = if (ring >= maxRings) {
            GLOW_FLOOR
        } else {
            // 判据②：几何衰减。
            (MAX_BRIGHT * Math.pow(DECAY.toDouble(), ring.toDouble())).toFloat()
        }
        val query = RingQuery(ring = ring, maxRings = maxRings, brightness = brightness)
        val kept = state.history.toMutableList()
        kept.add(query)
        if (kept.size > MAX_HISTORY) {
            kept.removeAt(0)
        }
        state = state.copy(last = query, brightness = brightness, history = kept)
        lastMark = if (ring >= maxRings) InkosmanthusMark.DEGRADED else InkosmanthusMark.PLAIN
        if (ring >= maxRings) {
            degradedSeen = true
            stats = stats.copy(degradedCount = stats.degradedCount + 1)
        }
        stats = stats.copy(queriedCount = stats.queriedCount + 1)
        refreshStage()
        return state
    }

    private fun onReset(): InkosmanthusState {
        state = InkosmanthusState(last = null, brightness = 0f, history = emptyList())
        failedSeen = false
        lastMark = InkosmanthusMark.CLEARED
        refreshStage()
        return state
    }

    /** 按失败 / 降级 / 空态落四态；统计累计值不在复位时清零。 */
    private fun refreshStage() {
        stage = when {
            failedSeen -> InkosmanthusStage.Failed
            degradedSeen -> InkosmanthusStage.Degraded
            state.last == null -> InkosmanthusStage.Empty
            else -> InkosmanthusStage.Ready
        }
    }

    companion object {
        /** 判据①：满环亮度与几何衰减系数。 */
        const val MAX_BRIGHT: Float = 1f
        const val DECAY: Float = 0.85f

        /** 判据④：超界兜底地板亮度。 */
        const val GLOW_FLOOR: Float = 0.12f

        /** 查询序列容量上界，超出即丢最旧。 */
        const val MAX_HISTORY: Int = 16
    }
}
