package io.legado.app.core.host.flingedge

import kotlin.math.abs
import kotlin.math.max

/**
 * 滚动边界判定宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 迁移要点：
 * - 未判定前停在 [EdgeHostState.Empty]；[EdgeEvent.Assess] 完成边界记账；
 * - 视口非正、内容负高、偏移或速度超上限进 [EdgeHostState.Failed]，不抛异常；
 * - 可滚动高度为 0 即内容不足一屏，落 Degraded；越界回弹距离大于 0 同样落 Degraded；
 * - 触顶触底本身属正常滚动，记 EDGE_HIT 标记但不降级；余量与越界量分别取非负。
 */
class FlingedgeHost {

    /** 当前状态快照（不可变，外部只读）。 */
    var state: EdgeHostState = EdgeHostState.Empty(EdgeSnapshot.Empty)
        private set

    /** 最近一次事件的处置标记。 */
    var mark: EdgeMark = EdgeMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: FlingedgeStats = FlingedgeStats.Empty
        private set

    private var snapshot: EdgeSnapshot = EdgeSnapshot.Empty

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: EdgeEvent): EdgeHostState {
        if (event !is EdgeEvent.Reset) {
            stats = stats.copy(eventTotal = stats.eventTotal + 1)
        }
        return when (event) {
            is EdgeEvent.Assess -> onAssess(event)
            EdgeEvent.Reset -> onReset()
        }
    }

    private fun onAssess(event: EdgeEvent.Assess): EdgeHostState {
        if (event.viewportHeight <= 0L || event.viewportHeight > EdgeSpec.MAX_VIEWPORT) {
            return enterFailed("视口高度非法：${event.viewportHeight} px")
        }
        if (event.contentHeight < 0L || event.contentHeight > EdgeSpec.MAX_CONTENT) {
            return enterFailed("内容高度非法：${event.contentHeight} px")
        }
        if (abs(event.offsetPx) > EdgeSpec.MAX_OFFSET) {
            return enterFailed("偏移超出上限：${event.offsetPx} px")
        }
        if (abs(event.velocityPxS) > EdgeSpec.MAX_VELOCITY) {
            return enterFailed("速度超出上限：${event.velocityPxS} px/s")
        }

        val scrollable = max(0L, event.contentHeight - event.viewportHeight)
        val atTop = event.offsetPx <= 0L
        val atBottom = event.offsetPx >= scrollable
        val remainingTop = max(0L, event.offsetPx)
        val remainingBottom = max(0L, scrollable - event.offsetPx)
        val topOvershoot = if (event.offsetPx < 0L) -event.offsetPx else 0L
        val bottomOvershoot = if (event.offsetPx > scrollable) event.offsetPx - scrollable else 0L
        val rebound = topOvershoot + bottomOvershoot
        val direction = when {
            event.velocityPxS > 0 -> 1
            event.velocityPxS < 0 -> -1
            else -> 0
        }

        snapshot = EdgeSnapshot(
            contentHeight = event.contentHeight,
            viewportHeight = event.viewportHeight,
            offsetPx = event.offsetPx,
            velocityPxS = event.velocityPxS,
            scrollablePx = scrollable,
            atTop = atTop,
            atBottom = atBottom,
            remainingTop = remainingTop,
            remainingBottom = remainingBottom,
            topOvershoot = topOvershoot,
            bottomOvershoot = bottomOvershoot,
            reboundPx = rebound,
            direction = direction,
            nowMs = event.nowMs,
        )
        stats = stats.copy(assessCount = stats.assessCount + 1)

        if (atTop || atBottom || rebound > 0L) {
            mark = EdgeMark.EDGE_HIT
            stats = stats.copy(edgeHitCount = stats.edgeHitCount + 1)
        } else {
            mark = EdgeMark.PLAIN
        }

        when {
            scrollable == 0L -> {
                stats = stats.copy(degradedCount = stats.degradedCount + 1)
                state = EdgeHostState.Degraded(snapshot, "内容不足一屏，不可滚动")
            }
            rebound > 0L -> {
                stats = stats.copy(degradedCount = stats.degradedCount + 1)
                state = EdgeHostState.Degraded(snapshot, "偏移越过边界，存在回弹距离")
            }
            else -> state = EdgeHostState.Ready(snapshot)
        }
        return state
    }

    private fun onReset(): EdgeHostState {
        snapshot = EdgeSnapshot.Empty
        mark = EdgeMark.PLAIN
        state = EdgeHostState.Empty(snapshot)
        return state
    }

    private fun enterFailed(reason: String): EdgeHostState {
        mark = EdgeMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        state = EdgeHostState.Failed(snapshot, reason)
        return state
    }
}
