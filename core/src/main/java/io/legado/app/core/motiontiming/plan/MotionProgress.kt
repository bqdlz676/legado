package io.legado.app.core.motiontiming.plan

/**
 * 段内进度查询：早于起点回 0f，晚于终点回 1f，段内交曲线换算。
 * 只做数值比较，不读取系统时钟。
 */
object MotionProgress {

    /**
     * 求 elapsedMs 时刻该段的归一化进度。
     * @param plan 目标段
     * @param elapsedMs 相对时序零点的已流逝毫秒
     */
    fun at(plan: MotionPlan, elapsedMs: Long): Float {
        // 早于起点回 0f：动画尚未开始，不出现负进度
        if (elapsedMs < plan.startMs) return 0f
        val endMs = plan.startMs + plan.durationMs
        // 超出终点回 1f：动画已结束，不做外推
        if (elapsedMs >= endMs) return 1f
        val local = elapsedMs - plan.startMs
        return plan.curve.progressAt(local)
    }
}
