package io.legado.app.core.importing

/**
 * 落库记录（纯 JVM 快照）。
 *
 * @param id 条目 id；落库前由存储端口分配，空串表示尚未写入。
 * @param kind 归一后的导入类型。
 * @param title 记录标题（文本首行 / OCR 首行）。
 * @param bodyPreview 正文预览，截断保留，不进全量正文。
 * @param uri 来源定位串，可空。
 * @param sourceApp 来源 App，可空。
 * @param fingerprint 内容指纹，用于重复分享去重比对。
 * @param duplicated 是否回挂到既有记录；重复分享不重复建条目。
 */
data class IngestRecord(
    val id: String,
    val kind: ImportKind,
    val title: String,
    val bodyPreview: String?,
    val uri: String?,
    val sourceApp: String?,
    val fingerprint: String,
    val duplicated: Boolean = false,
)
