package io.legado.app.core.data.progsync

/**
 * 阅读进度云同步 · 一次上传 / 下载的文档信封（纯 JVM 内核）。
 *
 * 〔结构〕一个文档只装一种 [kind] 的若干条 [entries]；[deviceId] 标识产生该文档的设备，
 * [capturedAt] 为采集时刻（epoch 毫秒），[schemaVersion] 落线协议结构版本。
 *
 * 〔向前兼容〕[extras] 收本版本不认识的根级字段：旧设备解码新版文档时未知字段不丢，回写时
 * 原样带出。条目级未知字段保留在各 [ProgSyncEntry.extras]。
 */
data class ProgSyncDocument(
    val kind: ProgSyncKind,
    val deviceId: String,
    val capturedAt: Long,
    val entries: List<ProgSyncEntry>,
    val schemaVersion: Int = kind.schemaVersion,
    val extras: Map<String, Any?> = emptyMap(),
)
