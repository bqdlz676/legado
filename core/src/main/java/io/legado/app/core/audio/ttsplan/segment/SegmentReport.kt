package io.legado.app.core.audio.ttsplan.segment

/**
 * 朗读分段结果模型（纯 JVM 数据件）。
 *
 * 为什么存在：分段器产出的每一段要带回「是否强切、字数、序号」，整体还要留痕被剔除
 * 的空白段与强切段下标；模型独立成件，便于接线层与测试逐字段对照。
 */

/** 一条朗读段；text 已去首尾空白，标点随段保留在段尾。 */
data class TtsSegment(
    val index: Int,
    val text: String,
    /** 本段是否因超长无标点被硬切；正常按标点 / 空白收口为 false。 */
    val forcedBreak: Boolean,
    val charCount: Int,
)

/** 分段报告：成段列表 + 空白剔除计数 + 强切留痕 + 备注。 */
data class SegmentReport(
    val segments: List<TtsSegment>,
    /** 被剔除的纯空白段数量；空白不进播报队列。 */
    val droppedBlankCount: Int,
    /** 强切段下标留痕；下标对应 [segments] 位置，供接线层标记停顿 / 复核。 */
    val forcedBreakIndexes: List<Int>,
    /** 口径备注：参数非法 / 空文本 / 兜底等留痕说明。 */
    val notes: List<String>,
) {
    /** 成段总数；空文本输入为 0。 */
    val size: Int get() = segments.size
}
