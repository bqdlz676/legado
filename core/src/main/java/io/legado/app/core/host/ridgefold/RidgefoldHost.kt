package io.legado.app.core.host.ridgefold

import io.legado.app.core.host.ridgefold.RidgeMark
import io.legado.app.core.host.ridgefold.RidgePoint
import io.legado.app.core.host.ridgefold.RidgeStage
import io.legado.app.core.host.ridgefold.RidgeState
import io.legado.app.core.host.ridgefold.RidgefoldEvent
import io.legado.app.core.host.ridgefold.RidgefoldStats

/**
 * 山脊折线状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，归一与投影规则
 * 收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① 有效点少于 2 无法成脊，projected 为空，计 tooFew。
 * - ② x 钳到 [0,1] 计 clamped；height <0 回落 0 计 invalid。
 * - ③ viewTilt 钳到 [0,1]（0 正视、1 侧视），越界计 clamped。
 * - ④ 投影高度 = height × (1 − viewTilt × 0.6)，钳到 [0,1]，被钳计 clamped。
 * - ⑤ 相同 x 保留 height 更大者，计 deduped。
 * - ⑥ 四态 Ready / Degraded（clamped / invalid / deduped）/ Empty / Failed。
 *
 * 收口取舍：同 x 保留更高者而不是整条丢弃，是为了折点序列不丢峰；x / 倾角 / 投影高度都钳到 [0,1] 闭区间，端点等号原样接受，越界只记 clamped 不删点；有效点不足两条只清空投影并记 tooFew，不造空脊投影；归一与投影分离，换倾角不重算折点。
 */
class RidgefoldHost {

    private companion object {
        /** x 下限（判据②）。 */
        const val X_MIN = 0f

        /** x 上限（判据②）。 */
        const val X_MAX = 1f

        /** 倾角下限（判据③）。 */
        const val TILT_MIN = 0f

        /** 倾角上限（判据③）。 */
        const val TILT_MAX = 1f

        /** 投影俯仰折减系数（判据④）。 */
        const val TILT_FALLOFF = 0.6f

        /** 成脊最少有效点数（判据①）。 */
        const val MIN_POINTS = 2
    }

    /** 当前山脊快照（不可变，外部只读）。 */
    var state: RidgeState = RidgeState(points = emptyList(), viewTilt = 0f, projected = emptyList())
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: RidgeStage = RidgeStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: RidgeMark = RidgeMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: RidgefoldStats = RidgefoldStats.Empty
        private set

    /** 当前归一化折点序列。 */
    private var points: List<RidgePoint> = emptyList()

    /** 当前视点倾角。 */
    private var tilt: Float = 0f

    /** 当前投影高度序列。 */
    private var projected: List<Float> = emptyList()

    /** 降级置位：发生过 clamped / invalid / deduped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: RidgefoldEvent): RidgeState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is RidgefoldEvent.DataReady -> onDataReady(event.points)
            is RidgefoldEvent.SetTilt -> onSetTilt(event.tilt)
            is RidgefoldEvent.Project -> onProject()
            is RidgefoldEvent.Reset -> onReset()
        }
    }

    private fun onDataReady(rawPoints: List<RidgePoint>): RidgeState {
        if (stage == RidgeStage.Failed) {
            return reject()
        }
        for (p in rawPoints) {
            if (p.x.isNaN() || p.x.isInfinite() || p.height.isNaN() || p.height.isInfinite()) {
                fail("折点含非有限浮点值：$p")
                return state
            }
        }

        var invalidPoints = 0
        var xClamped = false
        var deduped = 0
        val byX = LinkedHashMap<Float, RidgePoint>()
        for (raw in rawPoints) {
            val xChanged = raw.x < X_MIN || raw.x > X_MAX
            val x = raw.x.coerceIn(X_MIN, X_MAX)
            if (xChanged) {
                xClamped = true
            }
            val height = if (raw.height < 0f) {
                invalidPoints += 1
                0f
            } else {
                raw.height
            }
            val normalized = RidgePoint(x = x, height = height)
            val existing = byX[x]
            if (existing == null) {
                byX[x] = normalized
            } else {
                deduped += 1
                if (height > existing.height) {
                    byX[x] = normalized
                }
            }
        }

        points = byX.values.toList()
        projected = emptyList()

        if (invalidPoints > 0) {
            degraded = true
            stats = stats.copy(invalidCount = stats.invalidCount + invalidPoints)
        }
        if (xClamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        if (deduped > 0) {
            degraded = true
            stats = stats.copy(dedupedCount = stats.dedupedCount + deduped)
        }
        lastMark = when {
            deduped > 0 -> RidgeMark.DEDUPED
            xClamped -> RidgeMark.CLAMPED
            invalidPoints > 0 -> RidgeMark.INVALID
            else -> RidgeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetTilt(rawTilt: Float): RidgeState {
        if (stage == RidgeStage.Failed) {
            return reject()
        }
        if (rawTilt.isNaN() || rawTilt.isInfinite()) {
            fail("倾角含非有限浮点值：$rawTilt")
            return state
        }
        val clamped = rawTilt < TILT_MIN || rawTilt > TILT_MAX
        tilt = rawTilt.coerceIn(TILT_MIN, TILT_MAX)
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = RidgeMark.CLAMPED
        } else {
            lastMark = RidgeMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onProject(): RidgeState {
        if (stage == RidgeStage.Failed) {
            return reject()
        }
        if (points.size < MIN_POINTS) {
            projected = emptyList()
            stats = stats.copy(tooFewCount = stats.tooFewCount + 1)
            lastMark = RidgeMark.TOO_FEW
            return publish()
        }

        var projectedClamped = false
        projected = points.map { p ->
            val rawHeight = p.height * (1f - tilt * TILT_FALLOFF)
            val clampedHeight = rawHeight.coerceIn(0f, 1f)
            if (clampedHeight != rawHeight) {
                projectedClamped = true
            }
            clampedHeight
        }
        if (projectedClamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        }
        lastMark = RidgeMark.PLAIN
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): RidgeState {
        points = emptyList()
        tilt = 0f
        projected = emptyList()
        degraded = false
        stage = RidgeStage.Empty
        reason = null
        lastMark = RidgeMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == RidgeStage.Failed) {
            return
        }
        stage = when {
            points.isEmpty() -> RidgeStage.Empty
            degraded -> RidgeStage.Degraded
            else -> RidgeStage.Ready
        }
    }

    private fun reject(): RidgeState {
        lastMark = RidgeMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = RidgeStage.Failed
        lastMark = RidgeMark.INVALID
        stats = stats.copy(invalidCount = stats.invalidCount + 1)
    }

    private fun publish(): RidgeState {
        state = RidgeState(points = points, viewTilt = tilt, projected = projected)
        return state
    }
}
