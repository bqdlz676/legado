package io.legado.app.core.text.layout.transition

/**
 * 转场阶段：淡入 → 停驻 → 淡出 → 完成。
 */
enum class Stage { IN, HOLD, OUT, DONE }

/**
 * 阶段落点：阶段标识 + 阶段内进度 0..1 + 是否发生越界钳制。
 *
 * @property stage 当前阶段。
 * @property progress 阶段内进度 0..1；DONE 恒为 1。
 * @property clamped 入参 elapsedMs 落在 [0, totalMs] 之外被钳制时为 true。
 */
data class TimelineResult(
    val stage: Stage,
    val progress: Double,
    val clamped: Boolean,
)

/**
 * 转场时间轴：把已解析规格的有效三段时长切成阶段，给任意时刻的阶段与段内进度。
 *
 * 〔边界口径〕半开区间：IN [0, in)、HOLD [in, in+hold)、OUT [in+hold, total)、DONE [total, ∞)；
 * 边界时刻归后一段（如 t = in 即 HOLD 进度 0），避免两段在同一帧各算一次进度。
 * 〔越界口径〕elapsedMs <0 钳到 0；>totalMs 钳到 totalMs；两端越界都标 [TimelineResult.clamped]。
 * 〔打断口径〕上层提前点按即直接跳 DONE；本件只按传入时刻落段，不记播放状态、不自动推进。
 *
 * 〔纯度承诺〕纯函数，不读时钟、不持有状态；同一规格同一时刻两次调用结果一致。
 */
object Timeline {

    /** 转场总时长（ms）= 有效三段和；与 [TransitionSpec.totalMs] 同源。 */
    fun totalMs(spec: TransitionSpec): Long = spec.totalMs

    /**
     * 时刻落段。
     *
     * @param spec 已解析规格；取其有效时长。
     * @param elapsedMs 距转场起点的毫秒数；越界钳制并标 clamped。
     */
    fun stageAt(spec: TransitionSpec, elapsedMs: Long): TimelineResult {
        val total = spec.totalMs
        var clamped = false
        var t = elapsedMs
        if (t < 0L) {
            t = 0L
            clamped = true
        }
        if (t > total) {
            t = total
            clamped = true
        }

        val inMs = spec.effectiveFadeInMs
        val holdMs = spec.effectiveHoldMs
        val outMs = spec.effectiveFadeOutMs

        return when {
            t < inMs -> TimelineResult(Stage.IN, segmentProgress(t, inMs), clamped)
            t < inMs + holdMs -> TimelineResult(Stage.HOLD, segmentProgress(t - inMs, holdMs), clamped)
            t < total -> TimelineResult(Stage.OUT, segmentProgress(t - inMs - holdMs, outMs), clamped)
            else -> TimelineResult(Stage.DONE, 1.0, clamped)
        }
    }

    /** 段内进度：段长 0 时整段视为已满，避免除零。 */
    private fun segmentProgress(inside: Long, segmentMs: Long): Double {
        if (segmentMs <= 0L) return 1.0
        return inside.toDouble() / segmentMs.toDouble()
    }
}
