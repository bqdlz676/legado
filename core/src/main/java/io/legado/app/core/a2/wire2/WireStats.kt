package io.legado.app.core.a2.wire2

/**
 * 传输层计数只读快照：帧数、truncated / emptyFrame / replaced 支路、平均帧长。
 * 与既有统计快照同口径：不可变一帧，对账不读到半更新的数字。
 *
 * @param frames 已解析帧总数（含截断帧与空帧）。
 * @param truncated 截断帧次数。
 * @param emptyFrames 空帧次数。
 * @param replaced 解码被替换的非法序列个数。
 * @param averagePayloadLength 平均帧载荷字节数；零帧时为 0.0，不除零。
 */
data class WireStats(
    val frames: Long,
    val truncated: Long,
    val emptyFrames: Long,
    val replaced: Long,
    val averagePayloadLength: Double,
) {

    companion object {
        /** 空基线：五项归零。 */
        val Empty: WireStats = WireStats(0, 0, 0, 0, 0.0)
    }
}

/** 可变累加器：帧解码与文本解码决策点就地递增，取 [snapshot] 冻结一帧上报；本层不做决策。 */
class WireStatsRecorder {

    private var frames = 0L
    private var truncated = 0L
    private var emptyFrames = 0L
    private var replaced = 0L
    private var payloadTotal = 0L

    /**
     * 登记一帧解析结果。
     * @param outcome 帧留痕分支。
     * @param payloadLength 实收载荷字节数；空帧传 0，截断帧传半截长度。
     */
    fun recordFrame(outcome: FrameOutcome, payloadLength: Int) {
        frames++
        when (outcome) {
            FrameOutcome.TRUNCATED -> truncated++
            FrameOutcome.EMPTY_FRAME -> emptyFrames++
            FrameOutcome.FRAME_OK -> Unit
        }
        if (payloadLength > 0) payloadTotal += payloadLength
    }

    /** 登记一次解码的替换个数；可一次登记一批，避免逐坏序列回调。 */
    fun recordReplaced(count: Int) {
        if (count > 0) replaced += count
    }

    /** 取当前计数只读快照；平均帧长 = 累计载荷 / 帧数，分母为零回落 0.0。 */
    fun snapshot(): WireStats {
        val average = if (frames == 0L) 0.0 else payloadTotal.toDouble() / frames
        return WireStats(frames, truncated, emptyFrames, replaced, average)
    }
}
