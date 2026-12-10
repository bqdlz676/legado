package io.legado.app.core.host.hitjump

import io.legado.app.core.host.hitjump.HitjumpStats
import io.legado.app.core.host.hitjump.HitjumpStatsRecorder
import io.legado.app.core.host.hitjump.JumpEvent
import io.legado.app.core.host.hitjump.JumpHit
import io.legado.app.core.host.hitjump.JumpHostState
import io.legado.app.core.host.hitjump.JumpMark
import io.legado.app.core.host.hitjump.JumpSnapshot
import io.legado.app.core.host.hitjump.JumpStage

/**
 * 命中跳转游标状态机（纯 JVM，无网络、无渲染、不读系统时钟）。
 *
 * 迁移口径（对应派单判据）：
 * - Next / Prev 沿清单步进；首条 Prev、末条 Next 头尾回绕并置 wrapped；
 * - JumpTo 序号越界落 [JumpHostState.Failed]，游标不动，计 rejected；
 * - 空清单步进被拦截；SetHits 清空后按是否曾有命中落 Degraded / Empty；
 * - Arrived 收口 pendingJump；Reset 回到初始空态，统计不清零。
 */
class HitjumpHost {

    private var hits: List<JumpHit> = emptyList()
    private var cursor: Int = -1
    private var wrapped: Boolean = false
    private var pendingJump: Boolean = false
    private var hasHitsEver: Boolean = false
    private var state: JumpHostState = JumpHostState.Empty(emptySnapshot())
    private var lastMark: JumpMark = JumpMark.OK
    private var lastReason: String = ""
    private val recorder = HitjumpStatsRecorder()

    /**
     * 投递一个跳转事件，返回迁移后的状态。
     * 事件先计入累计统计再分流，游标回绕与越界判定收口在本层，阅读层只按态取定位快照。
     */
    fun dispatch(event: JumpEvent): JumpHostState {
        return when (event) {
            is JumpEvent.SetHits -> { recorder.recordEvent(); onSetHits(event.hits) }
            JumpEvent.Next -> { recorder.recordEvent(); onNext() }
            JumpEvent.Prev -> { recorder.recordEvent(); onPrev() }
            is JumpEvent.JumpTo -> { recorder.recordEvent(); onJumpTo(event.index) }
            JumpEvent.Arrived -> { recorder.recordEvent(); onArrived() }
            // Reset 只回空基线，不计入事件总数。
            JumpEvent.Reset -> onReset()
        }
    }

    /** 当前状态只读副本。 */
    fun state(): JumpHostState = state

    /** 当前宿主显式状态。 */
    fun stage(): JumpStage = when (state) {
        is JumpHostState.Ready -> JumpStage.Ready
        is JumpHostState.Degraded -> JumpStage.Degraded
        is JumpHostState.Empty -> JumpStage.Empty
        is JumpHostState.Failed -> JumpStage.Failed
    }

    /** 最近一次事件的处置标记。 */
    fun lastMark(): JumpMark = lastMark

    /** 最近一次拦截原因码；正常通过为空串。 */
    fun lastReason(): String = lastReason

    /** 当前累计统计只读快照。 */
    fun stats(): HitjumpStats = recorder.snapshot()

    private fun onSetHits(hitsIn: List<JumpHit>): JumpHostState {
        hits = hitsIn
        if (hits.isNotEmpty()) {
            hasHitsEver = true
            cursor = 0
            wrapped = false
            pendingJump = false
            state = JumpHostState.Ready(snapshot())
        } else {
            cursor = -1
            wrapped = false
            pendingJump = false
            state = if (hasHitsEver) JumpHostState.Degraded(snapshot()) else JumpHostState.Empty(snapshot())
        }
        lastMark = JumpMark.OK
        lastReason = ""
        return state
    }

    private fun onNext(): JumpHostState {
        if (hits.isEmpty()) {
            return reject("noHits")
        }
        var target = cursor + 1
        var wrapFlag = false
        if (target >= hits.size) {
            target = 0
            wrapFlag = true
        }
        applyStep(target, wrapFlag)
        return state
    }

    private fun onPrev(): JumpHostState {
        if (hits.isEmpty()) {
            return reject("noHits")
        }
        var target = cursor - 1
        var wrapFlag = false
        if (target < 0) {
            target = hits.lastIndex
            wrapFlag = true
        }
        applyStep(target, wrapFlag)
        return state
    }

    private fun onJumpTo(index: Int): JumpHostState {
        if (index < 0 || index >= hits.size) {
            recorder.recordRejected()
            state = JumpHostState.Failed("outOfRange", snapshot())
            lastMark = JumpMark.INVALID
            lastReason = "outOfRange"
            return state
        }
        cursor = index
        pendingJump = true
        recorder.recordJumped()
        state = JumpHostState.Ready(snapshot())
        lastMark = JumpMark.OK
        lastReason = ""
        return state
    }

    private fun onArrived(): JumpHostState {
        pendingJump = false
        recorder.recordArrived()
        state = when (state) {
            is JumpHostState.Ready -> JumpHostState.Ready(snapshot())
            else -> state
        }
        lastMark = JumpMark.OK
        lastReason = ""
        return state
    }

    private fun onReset(): JumpHostState {
        hits = emptyList()
        cursor = -1
        wrapped = false
        pendingJump = false
        hasHitsEver = false
        state = JumpHostState.Empty(snapshot())
        lastMark = JumpMark.OK
        lastReason = ""
        return state
    }

    private fun applyStep(target: Int, wrapFlag: Boolean) {
        cursor = target
        wrapped = wrapFlag
        pendingJump = true
        recorder.recordStepped()
        if (wrapFlag) {
            recorder.recordWrapped()
        }
        state = JumpHostState.Ready(snapshot())
        lastMark = JumpMark.OK
        lastReason = ""
    }

    private fun reject(reason: String): JumpHostState {
        recorder.recordRejected()
        lastMark = JumpMark.INVALID
        lastReason = reason
        return state
    }

    private fun snapshot(): JumpSnapshot {
        if (hits.isEmpty()) {
            return JumpSnapshot(targetIndex = -1, segmentIndex = -1, offsetInSegment = 0, wrapped = wrapped, pendingJump = pendingJump, hitCount = 0)
        }
        val hit = hits[cursor]
        return JumpSnapshot(
            targetIndex = cursor,
            segmentIndex = hit.segmentIndex,
            offsetInSegment = hit.offsetInSegment,
            wrapped = wrapped,
            pendingJump = pendingJump,
            hitCount = hits.size,
        )
    }

    private fun emptySnapshot(): JumpSnapshot = JumpSnapshot(
        targetIndex = -1,
        segmentIndex = -1,
        offsetInSegment = 0,
        wrapped = false,
        pendingJump = false,
        hitCount = 0,
    )
}
