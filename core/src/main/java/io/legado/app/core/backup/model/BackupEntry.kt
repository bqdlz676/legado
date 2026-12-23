package io.legado.app.core.backup.model

/**
 * 备份条目类别（编排层据此决定丢弃优先级与恢复顺序）。
 *
 * 为什么枚举化：类别要参与超限丢弃与恢复排序两条规则；用枚举而非裸字符串，类别拼错在
 * 编译期就能暴露，避免接线层传别名导致同类条目被算成两种东西。
 */
enum class BackupCategory {
    /** 书籍本体条目（书元数据、章节正文等不可再生内容）。 */
    Books,

    /** 阅读进度（bookId + 章节 + 字符偏移）。 */
    Progress,

    /** 书签与正文批注标记。 */
    Marks,

    /** 应用设置、偏好配置。 */
    Settings,

    /** 订阅源 / 规则源。 */
    Sources,

    /** 封面与图片缓存（可再生，超限可最先丢弃）。 */
    Covers,

    /** 无法归入上述类别的杂项。 */
    Other,
}

/**
 * 按路径前缀与扩展名判定条目类别；无法匹配任何规则时归 [BackupCategory.Other]。
 *
 * 判定顺序：先比前缀（目录段），再比扩展名；路径统一转小写并去掉前导斜杠后比对。
 * 前缀规则集中在本函数内，禁在分支外散落别名；新增类别只改此处一处。
 */
fun categoryOf(path: String): BackupCategory {
    val normalized = path.trimStart('/').lowercase()
    val prefix = when {
        normalized.startsWith("books/") -> BackupCategory.Books
        normalized.startsWith("progress/") -> BackupCategory.Progress
        normalized.startsWith("marks/") ||
            normalized.startsWith("bookmarks/") ||
            normalized.startsWith("annotations/") -> BackupCategory.Marks
        normalized.startsWith("settings/") ||
            normalized.startsWith("config/") ||
            normalized.startsWith("preferences/") -> BackupCategory.Settings
        normalized.startsWith("sources/") ||
            normalized.startsWith("rules/") -> BackupCategory.Sources
        normalized.startsWith("covers/") ||
            normalized.startsWith("images/") ||
            normalized.startsWith("thumbs/") -> BackupCategory.Covers
        else -> null
    }
    if (prefix != null) return prefix

    val extension = normalized.substringAfterLast('.', "")
    return when (extension) {
        "jpg", "jpeg", "png", "webp", "gif", "bmp" -> BackupCategory.Covers
        "epub", "txt", "book" -> BackupCategory.Books
        "json" -> BackupCategory.Settings
        else -> BackupCategory.Other
    }
}

/**
 * 单条备份条目（不可变纯数据；编排层只读它，不就地改字段）。
 *
 * @param path 条目回源路径，同一份备份内唯一；丢弃 / 恢复 / 校验都按它对齐。
 * @param sizeBytes 条目字节量；用于体积估算与超限守卫，负数不是合法体积，由上游保证。
 * @param crc32 条目内容的 32 位校验值；`-1` 表示当时未取到字节、未校验（见 plan 包构造器）。
 * @param category 条目类别，由 [categoryOf] 按路径判定。
 */
data class BackupEntry(
    val path: String,
    val sizeBytes: Long,
    val crc32: Long,
    val category: BackupCategory,
)
