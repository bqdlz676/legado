package io.legado.app.core.textmetrics.speed

import kotlin.math.roundToLong

/** 进度与剩余时长：按总时长与完成比例推算剩余毫秒。 */
object ProgressEta {

    /**
     * 剩余毫秒：totalMs * (1 - progress)。
     * progress 夹 0f..1f；结果再夹 0..totalMs，杜绝负剩余或超出总时长。
     */
    fun remaining(totalMs: Long, progress: Float): Long {
        if (totalMs <= 0) return 0L // 总时长为 0 时无剩余，直接回 0，避免进入负区间计算
        val p = progress.coerceIn(0f, 1f)
        val remain = ((1f - p) * totalMs).roundToLong()
        return remain.coerceIn(0L, totalMs)
    }
}
