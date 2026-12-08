package io.legado.app.core.motiontiming.plan

import io.legado.app.core.motiontiming.curve.CurvePreset
import io.legado.app.core.motiontiming.curve.EasingCurve

/**
 * 时序编排：把名称 / 时长 / 曲线三表拼成串行计划，相邻段之间留 gap。
 * 三表长度不一致时按最短截断，缺项不抛空指针。
 */
object MotionPlanner {

    /** 默认段间间隔（毫秒）：约一帧，避免两段视觉上粘连。 */
    private const val DEFAULT_GAP_MS = 16L

    /**
     * 生成串行计划列表。
     * @param names 段名表
     * @param durations 各段时长（毫秒）表
     * @param curves 各段预设曲线表
     * @param gapMs 段间间隔（毫秒），负值按 0 处理
     */
    fun sequence(
        names: List<String>,
        durations: List<Long>,
        curves: List<CurvePreset>,
        gapMs: Long = DEFAULT_GAP_MS,
    ): List<MotionPlan> {
        // 三表按最短截断：长度不齐以最短者为准，防止下标越界
        val count = minOf(names.size, durations.size, curves.size)
        // gapMs<0 当 0：负间隔会让后一段压到前一段之上，兜底为紧贴
        val gap = if (gapMs < 0L) 0L else gapMs

        val plans = ArrayList<MotionPlan>(count)
        var cursor = 0L
        for (i in 0 until count) {
            val duration = durations[i]
            plans.add(
                MotionPlan(
                    name = names[i],
                    startMs = cursor,
                    durationMs = duration,
                    curve = EasingCurve(curves[i], duration),
                ),
            )
            // startMs 累加：游标推进到下一段起点 = 本项时长 + gap
            cursor += duration + gap
        }
        return plans
    }
}
