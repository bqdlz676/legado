package io.legado.app.core.audiobridge.cue

/**
 * 音效候选事件（纯 JVM 数据件）。
 *
 * 为什么存在：一次触发候选携带类别、稳定锚点 refId 与事件时间 atMs；refId 是同事件
 * 去重的锚点——翻页用页 id、章节切换用章 id、达标用目标 id。
 *
 * 〔划界〕atMs 由调用方入参盖戳，本件不读系统时钟；同输入两次裁决结果一致。
 */
data class CueEvent(
    val kind: CueKind,
    val refId: String,
    val atMs: Long,
)
