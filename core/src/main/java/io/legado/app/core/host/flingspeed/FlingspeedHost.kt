package io.legado.app.core.host.flingspeed

import kotlin.math.abs

/**
 * 惯性速度估算宿主（纯 JVM，无 IO、无系统时钟、无协程、无随机）。
 *
 * 迁移要点：
 * - 未采集前停在 [SpeedHostState.Empty]；[SpeedEvent.Measure] 完成整数估算；
 * - 耗时 ≤0 或位移超上限进 [SpeedHostState.Failed]，不抛异常、不留空白态；
 * - friction 越界双向钳制到 0–1000，任一被钳即计 clamped 并落 Degraded；
 * - friction=0 不收敛，剩余距离封顶 [SpeedSpec.MAX_REMAINING] 并记 UNBOUNDED；
 * - 所有乘除先判零，中间量走 Long，估算结果再钳回 Int 区间。
 */
class FlingspeedHost {

    /** 当前状态快照（不可变，外部只读）。 */
    var state: SpeedHostState = SpeedHostState.Empty(SpeedSnapshot.Empty)
        private set

    /** 最近一次事件的处置标记。 */
    var mark: SpeedMark = SpeedMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: FlingspeedStats = FlingspeedStats.Empty
        private set

    private var snapshot: SpeedSnapshot = SpeedSnapshot.Empty

    /** 事件入口：Measure 计入事件总数；Reset 只复位结论、不追加事件计数。 */
    fun dispatch(event: SpeedEvent): SpeedHostState {
        return when (event) {
            is SpeedEvent.Measure -> onMeasure(event)
            SpeedEvent.Reset -> onReset()
        }
    }

    private fun onMeasure(event: SpeedEvent.Measure): SpeedHostState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        if (event.durationMs <= 0L) {
            return enterFailed("耗时非法：${event.durationMs} ms", SpeedMark.REJECTED)
        }
        if (abs(event.displacementPx) > SpeedSpec.MAX_DISPLACEMENT) {
            return enterFailed("位移超出上限：${event.displacementPx} px", SpeedMark.REJECTED)
        }

        var clamped = false
        val friction = event.friction.coerceIn(SpeedSpec.FRICTION_MIN, SpeedSpec.FRICTION_MAX)
        if (friction != event.friction) {
            clamped = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }

        val rawVelocity = (event.displacementPx * 1000L) / event.durationMs
        val velocity = rawVelocity.coerceIn(-SpeedSpec.MAX_VELOCITY.toLong(), SpeedSpec.MAX_VELOCITY.toLong()).toInt()
        val velocityClamped = abs(rawVelocity) > SpeedSpec.MAX_VELOCITY
        if (velocityClamped) {
            clamped = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }

        val direction = when {
            velocity > 0 -> 1
            velocity < 0 -> -1
            else -> 0
        }

        var remaining: Long
        var unbounded = false
        when (friction) {
            SpeedSpec.FRICTION_MAX -> remaining = 0L
            SpeedSpec.FRICTION_MIN -> {
                remaining = SpeedSpec.MAX_REMAINING
                unbounded = true
            }
            else -> {
                remaining = (abs(velocity).toLong() * 1000L) / friction
                if (remaining > SpeedSpec.MAX_REMAINING) {
                    remaining = SpeedSpec.MAX_REMAINING
                    unbounded = true
                }
            }
        }

        snapshot = SpeedSnapshot(
            displacementPx = event.displacementPx,
            durationMs = event.durationMs,
            friction = friction,
            velocityPxS = velocity,
            remainingPx = remaining,
            direction = direction,
            nowMs = event.nowMs,
        )
        stats = stats.copy(measureCount = stats.measureCount + 1)

        return when {
            unbounded -> {
                mark = SpeedMark.UNBOUNDED
                stats = stats.copy(degradedCount = stats.degradedCount + 1)
                state = SpeedHostState.Degraded(snapshot, "无摩擦不收敛，剩余距离已封顶")
                state
            }
            clamped -> {
                mark = SpeedMark.CLAMPED
                stats = stats.copy(degradedCount = stats.degradedCount + 1)
                state = SpeedHostState.Degraded(snapshot, "参数越界已钳制")
                state
            }
            else -> {
                mark = SpeedMark.PLAIN
                state = SpeedHostState.Ready(snapshot)
                state
            }
        }
    }

    private fun onReset(): SpeedHostState {
        snapshot = SpeedSnapshot.Empty
        mark = SpeedMark.PLAIN
        state = SpeedHostState.Empty(snapshot)
        return state
    }

    private fun enterFailed(reason: String, failedMark: SpeedMark): SpeedHostState {
        mark = failedMark
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        state = SpeedHostState.Failed(snapshot, reason)
        return state
    }
}
