package io.legado.app.core.readpace.rhythm

/**
 * 一条原始阅读动作记录：某时刻在某书读了若干字。
 *
 * 为什么时刻由入参携带而不是内核读钟：纯 JVM 层不碰系统时钟，同一批记录两次切分结果
 * 必须完全一致，离线可重放、测试可固定断言。
 *
 * @param markId 记录标识；留痕回源用
 * @param bookId 所属书标识；换书必断段
 * @param atMs 动作时刻（epoch 毫秒）；小于 0 视为脏时刻，切分层剔除留痕
 * @param words 本次读到的字数；小于 0 在汇总时钳为 0，不允许负字数进节奏统计
 */
data class RhythmMark(
    val markId: String,
    val bookId: String,
    val atMs: Long,
    val words: Long,
)
