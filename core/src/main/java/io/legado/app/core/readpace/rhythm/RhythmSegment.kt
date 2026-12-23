package io.legado.app.core.readpace.rhythm

/**
 * 一段连续阅读段：相邻动作间隔不超阈值且同书，并入同一段。
 *
 * 为什么段内只保留起止与汇总量：节奏分析关心「一段读了多久、多少字」，不关心逐条动作；
 * 逐条明细留在上游，本件只出可聚合的段视图。
 *
 * @param segmentSeq 段序号，按时刻从 0 递增
 * @param bookId 段所属书
 * @param startMs 段首动作时刻（epoch 毫秒）
 * @param endMs 段末动作时刻（epoch 毫秒）
 * @param activeMs 段跨度（末 - 首，毫秒）；单段动作跨度为 0
 * @param wordCount 段内字数汇总（负字数已钳 0）
 * @param markCount 段内动作条数
 */
data class RhythmSegment(
    val segmentSeq: Int,
    val bookId: String,
    val startMs: Long,
    val endMs: Long,
    val activeMs: Long,
    val wordCount: Long,
    val markCount: Int,
)
