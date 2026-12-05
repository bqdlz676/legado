package io.legado.app.core.host.searchhitnav

import io.legado.app.core.host.searchhitnav.Cursor
import io.legado.app.core.host.searchhitnav.NavEvent
import io.legado.app.core.host.searchhitnav.NavGroup
import io.legado.app.core.host.searchhitnav.NavMark
import io.legado.app.core.host.searchhitnav.NavStage
import io.legado.app.core.host.searchhitnav.NavState
import io.legado.app.core.host.searchhitnav.SearchHitNavStats

/**
 * 命中跳转状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单 §4 判据）：
 * - Next / Prev 沿拍平序列步进：组内到底进下一组首个，反向同理；
 * - 首条 Prev 回绕末条、末条 Next 回绕首条，回绕置 wrapped=true，Arrived 后复位；
 * - JumpTo 越界不动作，mark=[NavMark.INVALID]，cursor 不变；
 * - pendingJump 在 JumpTo / Next / Prev 后置 true，Arrived 后 false；pendingJump 为 true
 *   时再发跳转只更新目标，不叠加；
 * - 零命中 cursor=null，Next / Prev 只记 REJECTED，不崩；
 * - 三态 Ready / Degraded（命中列表为空但曾有过）/ Empty（从未有命中）。
 */
class SearchHitNavHost {

    /** 当前跳转快照（不可变，外部只读）。 */
    var state: NavState = NavState(cursor = null, pendingJump = false, wrapped = false)
        private set

    /** 宿主显式三态。 */
    var stage: NavStage = NavStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: NavMark = NavMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: SearchHitNavStats = SearchHitNavStats.Empty
        private set

    /** 分组命中原文，供 JumpTo 越界校验。 */
    private var groups: List<NavGroup> = emptyList()

    /** 拍平后的游标序列：组内连续，跨组相接。 */
    private var flat: List<Cursor> = emptyList()

    /** 是否曾收到过非空命中：Degraded / Empty 靠这个标志判，不能看列表长度。 */
    private var hasHitsEver: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: NavEvent): NavState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is NavEvent.SetHits -> onSetHits(event.groups)
            NavEvent.Prev -> onPrev()
            NavEvent.Next -> onNext()
            is NavEvent.JumpTo -> onJumpTo(event.groupIndex, event.hitIndex)
            NavEvent.Arrived -> onArrived()
            NavEvent.Reset -> onReset()
        }
    }

    private fun onSetHits(groups: List<NavGroup>): NavState {
        this.groups = groups
        flat = groups.flatMapIndexed { gi, group ->
            group.hits.indices.map { hi -> Cursor(gi, hi) }
        }
        if (flat.isNotEmpty()) {
            hasHitsEver = true
            state = NavState(cursor = flat.first(), pendingJump = false, wrapped = false)
            stage = NavStage.Ready
        } else {
            state = NavState(cursor = null, pendingJump = false, wrapped = false)
            stage = if (hasHitsEver) NavStage.Degraded else NavStage.Empty
        }
        lastMark = NavMark.PLAIN
        lastHint = null
        return state
    }

    private fun onNext(): NavState {
        if (flat.isEmpty()) {
            rejectEmpty()
            return state
        }
        val idx = flat.indexOf(state.cursor)
        var target = idx + 1
        var wrappedFlag = false
        if (target >= flat.size) {
            target = 0
            wrappedFlag = true
        }
        applyStep(flat[target], wrappedFlag)
        return state
    }

    private fun onPrev(): NavState {
        if (flat.isEmpty()) {
            rejectEmpty()
            return state
        }
        val idx = flat.indexOf(state.cursor)
        var target = idx - 1
        var wrappedFlag = false
        if (target < 0) {
            target = flat.lastIndex
            wrappedFlag = true
        }
        applyStep(flat[target], wrappedFlag)
        return state
    }

    private fun onJumpTo(groupIndex: Int, hitIndex: Int): NavState {
        val group = groups.getOrNull(groupIndex)
        if (group == null || hitIndex < 0 || hitIndex >= group.hits.size) {
            lastMark = NavMark.INVALID
            lastHint = "OUT_OF_RANGE"
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            return state
        }
        // pendingJump 已为 true 时再发跳转：只更新目标，标志保持 true，不叠加。
        state = state.copy(cursor = Cursor(groupIndex, hitIndex), pendingJump = true, wrapped = false)
        lastMark = NavMark.PLAIN
        lastHint = null
        stats = stats.copy(successCount = stats.successCount + 1)
        return state
    }

    private fun onArrived(): NavState {
        state = state.copy(pendingJump = false, wrapped = false)
        lastMark = NavMark.PLAIN
        lastHint = null
        return state
    }

    private fun onReset(): NavState {
        groups = emptyList()
        flat = emptyList()
        hasHitsEver = false
        state = NavState(cursor = null, pendingJump = false, wrapped = false)
        stage = NavStage.Empty
        lastMark = NavMark.PLAIN
        lastHint = null
        return state
    }

    private fun applyStep(target: Cursor, wrappedFlag: Boolean) {
        state = state.copy(cursor = target, pendingJump = true, wrapped = wrappedFlag)
        lastMark = if (wrappedFlag) NavMark.WRAPPED else NavMark.PLAIN
        lastHint = null
        stats = stats.copy(
            successCount = stats.successCount + 1,
            wrappedCount = stats.wrappedCount + if (wrappedFlag) 1 else 0,
        )
    }

    private fun rejectEmpty() {
        lastMark = NavMark.REJECTED
        lastHint = "NO_HITS"
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }
}
