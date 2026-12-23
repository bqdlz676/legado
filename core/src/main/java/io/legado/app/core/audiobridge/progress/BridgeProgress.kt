package io.legado.app.core.audiobridge.progress

/**
 * 朗读进度快照（纯 JVM 数据件）。
 *
 * 为什么存在：桥向外交付一份不可变进度快照给接线层渲染；空队列时 empty=true、
 * fraction=0.0，而不是抛异常或返回 null 让上层猜空态。
 *
 * 〔口径〕fraction 恒钳在 [0.0, 1.0]；totalSentences 为队列段数；empty 标记空队列。
 */
data class BridgeProgress(
    val chapterIndex: Int,
    val sentenceIndex: Int,
    val fraction: Double,
    val totalSentences: Int,
    val empty: Boolean,
)
