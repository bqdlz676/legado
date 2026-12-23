package io.legado.app.core.host.driftdamp

/**
 * 陀螺仪视差漂移 · 阻尼迁移器（纯 JVM，可单测）。
 *
 * 收口要点（对应派单主题：当前位移与目标位移 + 阻尼千分比 → 下一帧位移、残余距离、是否静止）：
 * - 每帧收敛量 = (目标 - 当前) × 阻尼 / 1000，整数截断；下一帧 = 当前 + 收敛量；
 * - 残余距离取曼哈顿距离；残余 ≤ [STILL_THRESHOLD] 判静止；
 * - 阻尼为负记 [DampStage.Failed]；阻尼 > 1000 钳到 1000 记 [DampStage.Degraded]；
 *   当前与目标均为零记 [DampStage.Empty]；其余合法请求记 [DampStage.Ready]；
 * - 全整数运算：差值与乘积先抬 Long 中间量，分母为常量 1000 非零，回写 Int 前不丢精度口径。
 */
class DampHost {

    private companion object {
        const val DAMP_LIMIT = 1000
        const val STILL_THRESHOLD = 1
    }

    /** 当前阻尼快照（不可变，外部只读）；空 / 非法态下为零哨兵，不做 null 兜底。 */
    var state: DampState = DampState(
        currentX = 0,
        currentY = 0,
        targetX = 0,
        targetY = 0,
        nextX = 0,
        nextY = 0,
        residual = 0,
        still = true,
        dampingPerMille = 0,
    )
        private set

    /** 宿主显式状态。 */
    var stage: DampStage = DampStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: DampVerdict = DampVerdict.PLAIN
        private set

    /** 最近一次事件带入的时间戳；0 表示尚未收到事件，宿主不自行取钟。 */
    var lastEventMs: Long = 0L
        private set

    /** 只读累计统计，不参与状态判定。 */
    var stats: DampStats = DampStats.Empty
        private set

    /** 事件入口：每收到一条事件先计入总量，再分派到对应处置分支。 */
    fun dispatch(event: DampEvent): DampState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is DampEvent.Damp -> onDamp(
                event.currentX,
                event.currentY,
                event.targetX,
                event.targetY,
                event.dampingPerMille,
                event.nowMs,
            )
            DampEvent.Reset -> onReset()
        }
        return state
    }

    private fun onDamp(
        currentX: Int,
        currentY: Int,
        targetX: Int,
        targetY: Int,
        damping: Int,
        nowMs: Long,
    ) {
        lastEventMs = nowMs
        stats = stats.copy(dampCount = stats.dampCount + 1)
        when {
            damping < 0 -> onInvalid(currentX, currentY, targetX, targetY, damping)
            damping > DAMP_LIMIT -> onDegraded(currentX, currentY, targetX, targetY)
            currentX == 0 && currentY == 0 && targetX == 0 && targetY == 0 ->
                onEmpty(currentX, currentY, targetX, targetY, damping)
            else -> onReady(currentX, currentY, targetX, targetY, damping)
        }
    }

    /** 非法阻尼：位置不推进，原样记录非法千分比，标记 Failed。 */
    private fun onInvalid(currentX: Int, currentY: Int, targetX: Int, targetY: Int, damping: Int) {
        val residual = manhattan(targetX, targetY, currentX, currentY)
        stage = DampStage.Failed
        lastMark = DampVerdict.INVALID
        publish(currentX, currentY, targetX, targetY, currentX, currentY, residual, still = false, damping)
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    /** 阻尼越界：钳到满阻尼 1000，一帧收敛到目标，标记 Degraded。 */
    private fun onDegraded(currentX: Int, currentY: Int, targetX: Int, targetY: Int) {
        val residual = manhattan(targetX, targetY, targetX, targetY)
        stage = DampStage.Degraded
        lastMark = DampVerdict.CLAMPED
        publish(currentX, currentY, targetX, targetY, targetX, targetY, residual, still = true, DAMP_LIMIT)
        stats = stats.copy(degradedCount = stats.degradedCount + 1, stillCount = stats.stillCount + 1)
    }

    /** 零位移：当前与目标均为原点，无需收敛，标记 Empty。 */
    private fun onEmpty(currentX: Int, currentY: Int, targetX: Int, targetY: Int, damping: Int) {
        stage = DampStage.Empty
        lastMark = DampVerdict.PLAIN
        publish(currentX, currentY, targetX, targetY, currentX, currentY, residual = 0, still = true, damping)
        stats = stats.copy(emptyCount = stats.emptyCount + 1, stillCount = stats.stillCount + 1)
    }

    /** 合法阻尼：按千分比推进一帧，算残余距离与静止标记。 */
    private fun onReady(currentX: Int, currentY: Int, targetX: Int, targetY: Int, damping: Int) {
        val nextX = currentX + stepToward(currentX, targetX, damping)
        val nextY = currentY + stepToward(currentY, targetY, damping)
        val residual = manhattan(targetX, targetY, nextX, nextY)
        val still = residual <= STILL_THRESHOLD
        stage = DampStage.Ready
        lastMark = DampVerdict.PLAIN
        publish(currentX, currentY, targetX, targetY, nextX, nextY, residual, still, damping)
        stats = stats.copy(
            readyCount = stats.readyCount + 1,
            stillCount = stats.stillCount + if (still) 1 else 0,
            activeCount = stats.activeCount + if (still) 0 else 1,
            peakResidual = maxAbs(stats.peakResidual, residual),
            totalResidual = stats.totalResidual + residual,
        )
    }

    private fun onReset() {
        stage = DampStage.Empty
        lastMark = DampVerdict.PLAIN
        publish(0, 0, 0, 0, 0, 0, residual = 0, still = true, dampingPerMille = 0)
    }

    /** 单轴收敛量：差值先转 Long，乘阻尼后除常量 1000（非零），截断回 Int。 */
    private fun stepToward(current: Int, target: Int, damping: Int): Int {
        val delta = (target - current).toLong()
        val raw = delta * damping.toLong() / DAMP_LIMIT.toLong()
        return raw.toInt()
    }

    private fun manhattan(targetX: Int, targetY: Int, nextX: Int, nextY: Int): Int =
        absInt(targetX - nextX) + absInt(targetY - nextY)

    private fun publish(
        currentX: Int,
        currentY: Int,
        targetX: Int,
        targetY: Int,
        nextX: Int,
        nextY: Int,
        residual: Int,
        still: Boolean,
        dampingPerMille: Int,
    ) {
        state = DampState(
            currentX = currentX,
            currentY = currentY,
            targetX = targetX,
            targetY = targetY,
            nextX = nextX,
            nextY = nextY,
            residual = residual,
            still = still,
            dampingPerMille = dampingPerMille,
        )
    }

    private fun absInt(value: Int): Int = if (value < 0) -value else value

    private fun maxAbs(left: Int, right: Int): Int = if (left >= right) left else right
}
