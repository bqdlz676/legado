package io.legado.app.core.audiobridge.progress

/**
 * 朗读进度段定位（纯 JVM 数据件）。
 *
 * 为什么存在：进度桥要在「章号 + 句号 + 句内偏移」三级坐标上做换算与跨句跳转；
 * 每段一行不可变坐标，进度口径集中在本件，不散落在桥内部各处。
 *
 * 〔划界〕本件只承载坐标，不读播放器 / 设备 / 时钟；坐标合法性由桥与归档件裁决。
 */
data class ProgressSegment(
    val chapterIndex: Int,
    val sentenceIndex: Int,
    val charOffset: Int,
    val label: String,
)
