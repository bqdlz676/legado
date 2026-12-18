package io.legado.app.ui.map.chapter

/**
 * 包内单个挂载资产条目：一个场景、一段 UI、一座建筑或一条音频。
 *
 * 字段口径对齐 core/pack 的成员摘要约定：[memberPath] 相对包根，[size] 为字节数，
 * [memberDigest] 为成员字节的小写十六进制摘要；未登记摘要的成员留空串，读侧按未复核处理。
 */
data class ChapterPackAsset(
    val memberPath: String,
    val size: Long,
    val memberDigest: String,
)
