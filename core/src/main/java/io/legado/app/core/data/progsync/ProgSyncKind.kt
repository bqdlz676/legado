package io.legado.app.core.data.progsync

/**
 * 阅读进度云同步 · 四类同步数据的稳定类别登记（纯 JVM 内核，零平台依赖）。
 *
 * 〔口径回源〕规格《落文-原文-03-阅读进度云同步》第 11–15 行「同步内容」逐条：
 *  - 阅读进度（bookId + chapterId + 字符偏移）；
 *  - 生字本（vocab_log 表全量 JSON）；
 *  - 画板批注（InkPage 表全量 JSON）；
 *  - 书签 / 高亮。
 *
 * 〔为什么单独登记 wireId 与 schemaVersion〕
 *  - [wireId] 是落进 WebDAV JSON 文档根字段 `kind` 的稳定字符串：类别改名 / 重排枚举序号
 *    都不能改变线上已存在文档的解析口径，故不用枚举 `ordinal()` 当线协议值。
 *  - [schemaVersion] 是该类别载荷结构的版本号：后续字段增删走「版本号 + 未知字段保留」向前
 *    兼容，旧版本设备收到新版本文档时不崩、不丢未知字段（见 [ProgSyncCodec]）。
 *
 * 〔边界〕本件只做类别与版本登记，不含任何读写库、网络、时钟调用；vocab_log / InkPage 两张
 * 表在本基线尚未建表，对应数据源端口见 `port/VocabLogSource.kt` / `port/InkPageSource.kt`。
 */
enum class ProgSyncKind(
    /** 线协议稳定标识，落 JSON 根 `kind` 字段；新增类别只追加，不复用旧字符串。 */
    val wireId: String,
    /** 该类别载荷 schema 版本号；结构破坏性升级时 +1。 */
    val schemaVersion: Int,
) {

    /** 阅读进度：bookId + chapterId + 字符偏移（规格第 12 行）。 */
    READ_PROGRESS("read_progress", 1),

    /** 生字本：vocab_log 全量 JSON（规格第 13 行）；表未建，数据源端口后置。 */
    VOCAB_LOG("vocab_log", 1),

    /** 画板批注：InkPage 全量 JSON（规格第 14 行）；表未建，数据源端口后置。 */
    INK_PAGE("ink_page", 1),

    /** 书签 / 高亮：两类标记合并在同一个载荷类别内，条目标记字段再细分。 */
    BOOKMARK_HIGHLIGHT("bookmark_highlight", 1);

    companion object {
        /** 线协议字符串反查枚举；未知 / 空串返回 `null`，由上层跳过该文档而不是抛异常。 */
        fun fromWireId(id: String?): ProgSyncKind? =
            entries.firstOrNull { it.wireId == id }
    }
}
