package io.legado.app.core.host.driftlock

/**
 * 陀螺仪视差漂移 · 锁定迁移器（纯 JVM，可单测）。
 *
 * 收口要点（对应派单主题：位移与锁定位开关 → 是否允许漂移、锁定后归零步长、恢复所需帧数）：
 * - 未锁定：允许漂移，归零步长与恢复帧数均为 0；
 * - 已锁定：禁止漂移；按固定步长朝零方向收缩，单轴步长 = min(|分量|, 步长上限)，符号随分量；
 * - 恢复帧数 = 曼哈顿距离向上取整 / 步长上限；距离为 0 记 [LockStage.Empty]；
 * - 位移越界钳到量程内并记 [LockStage.Degraded]；非法通道事件记 [LockStage.Failed]；
 * - 全整数运算：帧数除法先判距离非零，步长与距离均为 Int，累计和走 Int 累加。
 */
class LockHost {

    private companion object {
        const val STEP_PER_FRAME = 8
        const val DISP_LIMIT = 100_000
    }

    /** 当前锁定快照（不可变，外部只读）；空 / 非法态下为零哨兵，不做 null 兜底。 */
    var state: LockState = LockState(
        dx = 0,
        dy = 0,
        locked = false,
        driftAllowed = true,
        stepX = 0,
        stepY = 0,
        recoverFrames = 0,
        lockedAbs = 0,
    )
        private set

    /** 宿主显式状态。 */
    var stage: LockStage = LockStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: LockVerdict = LockVerdict.PLAIN
        private set

    /** Failed 携带的原因；常规态为空串，不做 null 兜底。 */
    var reason: String = ""
        private set

    /** 最近一次事件带入的时间戳；0 表示尚未收到事件，宿主不自行取钟。 */
    var lastEventMs: Long = 0L
        private set

    /** 只读累计统计，不参与状态判定。 */
    var stats: LockStats = LockStats.Empty
        private set

    /** 事件入口：每收到一条事件先计入总量，再分派到对应处置分支。 */
    fun dispatch(event: LockEvent): LockState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is LockEvent.Toggle -> onToggle(event.dx, event.dy, event.locked, event.nowMs)
            is LockEvent.Invalid -> onInvalid(event.reason, event.nowMs)
            LockEvent.Reset -> onReset()
        }
        return state
    }

    private fun onToggle(dx: Int, dy: Int, locked: Boolean, nowMs: Long) {
        lastEventMs = nowMs
        stats = stats.copy(toggleCount = stats.toggleCount + 1)
        val clampedX = clampDisp(dx)
        val clampedY = clampDisp(dy)
        val clamped = clampedX != dx || clampedY != dy
        val abs = absInt(clampedX) + absInt(clampedY)
        when {
            !locked -> onUnlock(clampedX, clampedY, abs, clamped)
            abs == 0 -> onLockedZero(clampedX, clampedY, clamped)
            else -> onLockedNonZero(clampedX, clampedY, abs, clamped)
        }
    }

    /** 未锁定：放开漂移，步长与帧数清零。 */
    private fun onUnlock(dx: Int, dy: Int, abs: Int, clamped: Boolean) {
        stage = if (clamped) LockStage.Degraded else LockStage.Ready
        lastMark = if (clamped) LockVerdict.CLAMPED else LockVerdict.PLAIN
        reason = ""
        publish(dx, dy, locked = false, driftAllowed = true, stepX = 0, stepY = 0, recoverFrames = 0, lockedAbs = abs)
        stats = stats.copy(unlockCount = stats.unlockCount + 1)
    }

    /** 已锁定且已归零：无漂移可拦，步长帧数为 0。 */
    private fun onLockedZero(dx: Int, dy: Int, clamped: Boolean) {
        stage = if (clamped) LockStage.Degraded else LockStage.Empty
        lastMark = if (clamped) LockVerdict.CLAMPED else LockVerdict.PLAIN
        reason = ""
        publish(dx, dy, locked = true, driftAllowed = false, stepX = 0, stepY = 0, recoverFrames = 0, lockedAbs = 0)
        stats = stats.copy(lockCount = stats.lockCount + 1, zeroedCount = stats.zeroedCount + 1)
    }

    /** 已锁定且有位移：出归零步长与恢复帧数，拦住漂移。 */
    private fun onLockedNonZero(dx: Int, dy: Int, abs: Int, clamped: Boolean) {
        val stepX = stepComponent(dx)
        val stepY = stepComponent(dy)
        val recoverFrames = framesFor(abs)
        stage = if (clamped) LockStage.Degraded else LockStage.Ready
        lastMark = if (clamped) LockVerdict.CLAMPED else LockVerdict.PLAIN
        reason = ""
        publish(dx, dy, locked = true, driftAllowed = false, stepX, stepY, recoverFrames, abs)
        stats = stats.copy(
            lockCount = stats.lockCount + 1,
            blockedCount = stats.blockedCount + 1,
            recoveredFramesTotal = stats.recoveredFramesTotal + recoverFrames,
            peakLockedAbs = maxAbs(stats.peakLockedAbs, abs),
        )
    }

    private fun onInvalid(reason: String, nowMs: Long) {
        lastEventMs = nowMs
        stage = LockStage.Failed
        lastMark = LockVerdict.INVALID
        this.reason = reason
        publish(0, 0, locked = false, driftAllowed = false, stepX = 0, stepY = 0, recoverFrames = 0, lockedAbs = 0)
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun onReset() {
        stage = LockStage.Empty
        lastMark = LockVerdict.PLAIN
        reason = ""
        publish(0, 0, locked = false, driftAllowed = true, stepX = 0, stepY = 0, recoverFrames = 0, lockedAbs = 0)
    }

    /** 位移钳制到 [-DISP_LIMIT, DISP_LIMIT]。 */
    private fun clampDisp(value: Int): Int = when {
        value > DISP_LIMIT -> DISP_LIMIT
        value < -DISP_LIMIT -> -DISP_LIMIT
        else -> value
    }

    /** 单轴归零步长：朝零方向，长度不超过步长上限，也不超过分量本身。 */
    private fun stepComponent(value: Int): Int {
        val a = absInt(value)
        val step = if (a > STEP_PER_FRAME) STEP_PER_FRAME else a
        return if (value >= 0) step else -step
    }

    /** 恢复帧数：曼哈顿距离向上取整除以步长上限；调用方已保证距离非零。 */
    private fun framesFor(distance: Int): Int =
        (distance + STEP_PER_FRAME - 1) / STEP_PER_FRAME

    private fun publish(
        dx: Int,
        dy: Int,
        locked: Boolean,
        driftAllowed: Boolean,
        stepX: Int,
        stepY: Int,
        recoverFrames: Int,
        lockedAbs: Int,
    ) {
        state = LockState(
            dx = dx,
            dy = dy,
            locked = locked,
            driftAllowed = driftAllowed,
            stepX = stepX,
            stepY = stepY,
            recoverFrames = recoverFrames,
            lockedAbs = lockedAbs,
        )
    }

    private fun absInt(value: Int): Int = if (value < 0) -value else value

    private fun maxAbs(left: Int, right: Int): Int = if (left >= right) left else right
}
