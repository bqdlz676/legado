package io.legado.app.core.host.driftvec

/**
 * 陀螺仪视差漂移 · 矢量迁移器（纯 JVM，可单测）。
 *
 * 收口要点（对应派单主题：倾斜角 x/y 与最大位移 → 目标位移 dx/dy、是否触及边界）：
 * - 位移按倾角比例折算：分量 = 倾角 × 最大位移 / 90，整数截断，再钳到单轴量程内；
 * - 倾角越界（超出 -90…90）钳到界内并记 [VecStage.Degraded]；
 * - 最大位移为 0 记 [VecStage.Empty]；为负记 [VecStage.Failed]；其余合法采样记 [VecStage.Ready]；
 * - 触及边界 = 任一分量绝对值等于最大位移；
 * - 全整数运算：乘积先转 Long 中间量再除，除数字面量非零，回写 Int 前再钳界。
 */
class DriftvecHost {

    private companion object {
        const val ANGLE_LIMIT = 90
    }

    /** 当前矢量快照（不可变，外部只读）；空 / 非法态下为 (0,0) 哨兵，不做 null 兜底。 */
    var state: VecState = VecState(0, 0, 0, 0, 0, boundaryTouched = false, clamped = false)
        private set

    /** 宿主显式状态。 */
    var stage: VecStage = VecStage.Empty
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: VecVerdict = VecVerdict.PLAIN
        private set

    /** 最近一次事件带入的时间戳；0 表示尚未收到事件，宿主不自行取钟。 */
    var lastEventMs: Long = 0L
        private set

    /** 只读累计统计，不参与状态判定。 */
    var stats: DriftvecStats = DriftvecStats.Empty
        private set

    /** 事件入口：每收到一条事件先计入总量，再分派到对应处置分支。 */
    fun dispatch(event: VecEvent): VecState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        when (event) {
            is VecEvent.Tilt -> onTilt(event.angleX, event.angleY, event.maxDisplacement, event.nowMs)
            VecEvent.Reset -> onReset()
        }
        return state
    }

    private fun onTilt(angleX: Int, angleY: Int, maxDisplacement: Int, nowMs: Long) {
        lastEventMs = nowMs
        stats = stats.copy(tiltCount = stats.tiltCount + 1)
        when {
            maxDisplacement < 0 -> onInvalid(angleX, angleY, maxDisplacement)
            maxDisplacement == 0 -> onEmpty(angleX, angleY)
            else -> onReadyOrDegraded(angleX, angleY, maxDisplacement)
        }
    }

    /** 非法配置：最大位移为负，出 (0,0) 哨兵，标记 Failed。 */
    private fun onInvalid(angleX: Int, angleY: Int, maxDisplacement: Int) {
        stage = VecStage.Failed
        lastMark = VecVerdict.INVALID
        publish(angleX, angleY, maxDisplacement, dx = 0, dy = 0, touched = false, clamped = false)
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    /** 空量程：最大位移为 0，两轴位移恒为 0，不触边界。 */
    private fun onEmpty(angleX: Int, angleY: Int) {
        stage = VecStage.Empty
        lastMark = VecVerdict.PLAIN
        publish(angleX, angleY, maxDisplacement = 0, dx = 0, dy = 0, touched = false, clamped = false)
        stats = stats.copy(emptyCount = stats.emptyCount + 1)
    }

    /** 合法量程：先钳倾角，再按比例折算两轴位移，判定边界命中。 */
    private fun onReadyOrDegraded(angleX: Int, angleY: Int, maxDisplacement: Int) {
        val clampedX = clampAngle(angleX)
        val clampedY = clampAngle(angleY)
        val clamped = clampedX != angleX || clampedY != angleY
        val dx = displacementOf(clampedX, maxDisplacement)
        val dy = displacementOf(clampedY, maxDisplacement)
        val touched = dx == maxDisplacement || dx == -maxDisplacement ||
            dy == maxDisplacement || dy == -maxDisplacement
        stage = if (clamped) VecStage.Degraded else VecStage.Ready
        lastMark = if (clamped) VecVerdict.CLAMPED else VecVerdict.PLAIN
        publish(clampedX, clampedY, maxDisplacement, dx, dy, touched, clamped)
        stats = stats.copy(
            readyCount = stats.readyCount + if (clamped) 0 else 1,
            degradedCount = stats.degradedCount + if (clamped) 1 else 0,
            boundaryHits = stats.boundaryHits + if (touched) 1 else 0,
            peakAbsDx = maxAbs(stats.peakAbsDx, absInt(dx)),
            peakAbsDy = maxAbs(stats.peakAbsDy, absInt(dy)),
        )
    }

    private fun onReset() {
        stage = VecStage.Empty
        lastMark = VecVerdict.PLAIN
        publish(angleX = 0, angleY = 0, maxDisplacement = 0, dx = 0, dy = 0, touched = false, clamped = false)
    }

    /** 倾角钳制到 [-90, 90]。 */
    private fun clampAngle(value: Int): Int = when {
        value > ANGLE_LIMIT -> ANGLE_LIMIT
        value < -ANGLE_LIMIT -> -ANGLE_LIMIT
        else -> value
    }

    /** 单轴位移：Long 中间量防溢出，分母为常量 90 非零；结果再钳到单轴量程。 */
    private fun displacementOf(angle: Int, max: Int): Int {
        val raw = angle.toLong() * max.toLong() / ANGLE_LIMIT.toLong()
        val ceiling = max.toLong()
        val floor = -ceiling
        val capped = when {
            raw > ceiling -> ceiling
            raw < floor -> floor
            else -> raw
        }
        return capped.toInt()
    }

    private fun publish(
        angleX: Int,
        angleY: Int,
        maxDisplacement: Int,
        dx: Int,
        dy: Int,
        touched: Boolean,
        clamped: Boolean,
    ) {
        state = VecState(
            angleX = angleX,
            angleY = angleY,
            maxDisplacement = maxDisplacement,
            dx = dx,
            dy = dy,
            boundaryTouched = touched,
            clamped = clamped,
        )
    }

    private fun absInt(value: Int): Int = if (value < 0) -value else value

    private fun maxAbs(left: Int, right: Int): Int = if (left >= right) left else right
}
