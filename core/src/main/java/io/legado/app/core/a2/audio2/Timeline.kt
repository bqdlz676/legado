package io.legado.app.core.a2.audio2

/**
 * 朗读时间轴（纯 JVM 内核，零平台依赖）。
 * 为什么时长估算不绑 TTS 引擎：真实发音时长受音色 / 停顿影响，内核只按字数与语速出
 * 估算轴；引擎回调的实际时长由接线层另算，本件不发声、不读时钟。
 */
object Timeline {

    /** 默认语速：字 / 分钟；语速非法时回落它。 */
    const val DEFAULT_RATE: Int = 300

    /** 最短可听时长（ms）：短于它的段被抬到该地板并标 clamped，避免一闪而过听不清。 */
    const val DEFAULT_MIN_AUDIBLE_MS: Long = 300L

    /**
     * 时间轴上的单段（不可变纯数据）。
     * @param index 段序，对齐 [Segment.Segment.index]。
     * @param text 段文本。
     * @param startMs 段在全书中的起始累计时刻（ms）。
     * @param endMs 段结束累计时刻（ms）。
     * @param durationMs 段时长；被抬到最短可听地板时为地板值。
     * @param clamped 估算时长短于最短可听、已被抬地板。
     * @param resplit 对齐分段回执的二次硬切标记。
     */
    data class TimedSegment(
        val index: Int,
        val text: String,
        val startMs: Long,
        val endMs: Long,
        val durationMs: Long,
        val clamped: Boolean,
        val resplit: Boolean,
    )

    /**
     * 时间轴结果（不可变纯数据）。
     * @param segments 带时长的段，顺序与入参分段一致。
     * @param totalMs 全轴累计时长（ms）。
     * @param invalid 语速 ≤0；true 时已回落默认语速，估算口径不可信。
     * @param rate 实际采用的语速（字 / 分钟）。
     */
    data class Timeline(
        val segments: List<TimedSegment>,
        val totalMs: Long,
        val invalid: Boolean,
        val rate: Int,
    )

    /**
     * 由分段回执估算累计时间轴。
     * @param segments 分段回执的段列表。
     * @param charsPerMin 语速（字 / 分钟）；≤0 判 [Timeline.invalid] 并回落 [DEFAULT_RATE]。
     * @param minAudibleMs 最短可听时长（ms）；负值回落 [DEFAULT_MIN_AUDIBLE_MS]。
     */
    fun timeline(
        segments: List<Segment.Segment>,
        charsPerMin: Int = DEFAULT_RATE,
        minAudibleMs: Long = DEFAULT_MIN_AUDIBLE_MS,
    ): Timeline {
        val invalid = charsPerMin <= 0
        val safeRate = if (invalid) DEFAULT_RATE else charsPerMin
        val safeMin = if (minAudibleMs < 0) DEFAULT_MIN_AUDIBLE_MS else minAudibleMs

        val timed = ArrayList<TimedSegment>()
        var cursor = 0L
        for (seg in segments) {
            val raw = (seg.text.length.toDouble() / safeRate * 60_000).toLong()
            val clamped = raw < safeMin
            val duration = if (clamped) safeMin else raw
            timed.add(
                TimedSegment(
                    index = seg.index,
                    text = seg.text,
                    startMs = cursor,
                    endMs = cursor + duration,
                    durationMs = duration,
                    clamped = clamped,
                    resplit = seg.resplit,
                ),
            )
            cursor += duration
        }

        return Timeline(segments = timed, totalMs = cursor, invalid = invalid, rate = safeRate)
    }
}
