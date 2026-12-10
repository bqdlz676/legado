package io.legado.app.core.host.flingstop

import kotlin.math.abs

/**
 * 惯性停止帧表宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 迁移要点：
 * - 未规划前停在 [StopHostState.Empty]；[StopEvent.Plan] 排出前 8 帧；
 * - 初速度超上限进 [StopHostState.Failed]，不抛异常、不留空白态；
 * - friction 越界双向钳制到 0–1000，被钳即计 clamped 并落 Degraded；
 * - 八帧内速度收口记 stopFrame 为帧号；仍在滑动记 [StopSpec.STOP_FRAME_NONE] 并落 Degraded；
 * - 帧位移与下一帧速度均走 Long 中间量，除前判零。
 */
class FlingstopHost {

    /** 当前状态快照（不可变，外部只读）。 */
    var state: StopHostState = StopHostState.Empty(StopSnapshot.Empty)
        private set

    /** 最近一次事件的处置标记。 */
    var mark: StopMark = StopMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: FlingstopStats = FlingstopStats.Empty
        private set

    private var snapshot: StopSnapshot = StopSnapshot.Empty

    /** 事件入口：规划事件计入事件总数；Reset 只回空基线，不进事件总数。 */
    fun dispatch(event: StopEvent): StopHostState {
        return when (event) {
            is StopEvent.Plan -> {
                stats = stats.copy(eventTotal = stats.eventTotal + 1)
                onPlan(event)
            }
            StopEvent.Reset -> onReset()
        }
    }

    private fun onPlan(event: StopEvent.Plan): StopHostState {
        if (abs(event.velocityPxS) > StopSpec.MAX_VELOCITY) {
            mark = StopMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            state = StopHostState.Failed(snapshot, "初速度超出上限：${event.velocityPxS} px/s")
            return state
        }

        var clamped = false
        val friction = event.friction.coerceIn(StopSpec.FRICTION_MIN, StopSpec.FRICTION_MAX)
        if (friction != event.friction) {
            clamped = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }

        if (abs(event.velocityPxS) < StopSpec.VELOCITY_EPSILON) {
            snapshot = StopSnapshot(
                velocityPxS = event.velocityPxS,
                friction = friction,
                frames = zeroFrames(),
                stopFrame = StopSpec.STOP_FRAME_ZERO,
                stopped = true,
                nowMs = event.nowMs,
            )
            mark = StopMark.PLAIN
            stats = stats.copy(planCount = stats.planCount + 1)
            state = if (clamped) degraded("保留系数越界已钳制") else StopHostState.Ready(snapshot)
            return state
        }

        var v = event.velocityPxS
        val frames = mutableListOf<FrameDwell>()
        var stopFrame = StopSpec.STOP_FRAME_NONE
        var stopped = false
        for (index in 1..StopSpec.FRAME_COUNT) {
            val delta = (v.toLong() * StopSpec.FRAME_INTERVAL_MS / 1000L).toInt()
            frames.add(FrameDwell(frameIndex = index, velocityPxS = v, deltaPx = delta))
            val nextV = (v.toLong() * friction / 1000L).toInt()
            if (abs(nextV) < StopSpec.VELOCITY_EPSILON) {
                stopFrame = index
                stopped = true
                v = nextV
                break
            }
            v = nextV
        }
        while (frames.size < StopSpec.FRAME_COUNT) {
            frames.add(FrameDwell(frameIndex = frames.size + 1, velocityPxS = 0, deltaPx = 0))
        }

        snapshot = StopSnapshot(
            velocityPxS = event.velocityPxS,
            friction = friction,
            frames = frames.toList(),
            stopFrame = stopFrame,
            stopped = stopped,
            nowMs = event.nowMs,
        )
        stats = stats.copy(planCount = stats.planCount + 1)

        return when {
            !stopped -> {
                mark = StopMark.OUT_OF_TABLE
                stats = stats.copy(degradedCount = stats.degradedCount + 1)
                state = StopHostState.Degraded(snapshot, "八帧后仍在滑动，停止帧号出表")
                state
            }
            clamped -> {
                mark = StopMark.CLAMPED
                stats = stats.copy(degradedCount = stats.degradedCount + 1)
                state = StopHostState.Degraded(snapshot, "保留系数越界已钳制")
                state
            }
            else -> {
                mark = StopMark.PLAIN
                state = StopHostState.Ready(snapshot)
                state
            }
        }
    }

    private fun onReset(): StopHostState {
        snapshot = StopSnapshot.Empty
        mark = StopMark.PLAIN
        state = StopHostState.Empty(snapshot)
        return state
    }

    private fun degraded(reason: String): StopHostState {
        mark = StopMark.CLAMPED
        stats = stats.copy(degradedCount = stats.degradedCount + 1)
        return StopHostState.Degraded(snapshot, reason)
    }

    private fun zeroFrames(): List<FrameDwell> {
        val list = mutableListOf<FrameDwell>()
        for (index in 1..StopSpec.FRAME_COUNT) {
            list.add(FrameDwell(frameIndex = index, velocityPxS = 0, deltaPx = 0))
        }
        return list.toList()
    }
}
