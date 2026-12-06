package io.legado.app.core.audio.ttsplan.queue

/**
 * 播放队列项（纯 JVM 数据件）。
 *
 * 为什么存在：队列去重、定位、删除都以稳定 id 为准；addedAtMs 由调用方按 nowMs 入参
 * 传入，本件不读系统时钟，保证同输入两次结果一致。
 */
data class QueueItem(
    val id: String,
    val title: String,
    val addedAtMs: Long,
)
