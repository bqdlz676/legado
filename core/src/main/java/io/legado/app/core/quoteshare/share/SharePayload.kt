package io.legado.app.core.quoteshare.share

/**
 * 分享载荷：标题、正文、原始引文、落款及截断标记。
 * 纯数据结构，不绑定任何平台分享 API；truncated 标识正文是否被裁短。
 */
data class SharePayload(
    val title: String,
    val body: String,
    val quote: String,
    val footer: String,
    val truncated: Boolean
)
