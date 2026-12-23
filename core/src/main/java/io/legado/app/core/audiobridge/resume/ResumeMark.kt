package io.legado.app.core.audiobridge.resume

/**
 * 朗读断点锚点（纯 JVM 数据件）。
 *
 * 为什么存在：断点要能定位到「书 + 章 + 句 + 句内偏移」四级坐标；savedAtMs 由调用方
 * 入参盖戳，本件不读系统时钟，保证同输入两次结果一致。
 *
 * 〔划界〕本件只承载坐标与时间戳，不读写文件、不接本地持久化；持久化由接线层完成。
 */
data class ResumeMark(
    val bookId: String,
    val chapterIndex: Int,
    val sentenceIndex: Int,
    val charOffset: Int,
    val savedAtMs: Long,
)
