package io.legado.app.ui2.backuppage.state

/**
 * 备份范围六开关：书籍条目、阅读进度、书签标注、阅读设置、书源规则、封面缓存。
 * 纯数据类，零 Compose 依赖；开关取值由上层草稿层持有，本件只计数与估算体积。
 *
 * 默认书籍 / 进度 / 标注 / 设置勾选，书源与封面不勾：封面体积大且可重建，
 * 书源可从网络重新订阅，减少默认备份包体积。
 */
data class BackupScopeUi(
    val books: Boolean = true,
    val progress: Boolean = true,
    val marks: Boolean = true,
    val settings: Boolean = true,
    val sources: Boolean = false,
    val covers: Boolean = false,
) {

    /** 当前勾选的开关个数，0..6；全不勾时上层禁止发起备份。 */
    fun selectedCount(): Int = listOf(books, progress, marks, settings, sources, covers).count { it }

    /** 按勾选范围估算包体积的人读文案；负体积回落 0，不抛异常。 */
    fun estimateText(totalBytes: Long): String = formatBackupBytes(totalBytes)

    companion object {
        /** 六个开关的稳定键名，视图行与上层草稿层按此对齐。 */
        const val KEY_BOOKS = "books"
        const val KEY_PROGRESS = "progress"
        const val KEY_MARKS = "marks"
        const val KEY_SETTINGS = "settings"
        const val KEY_SOURCES = "sources"
        const val KEY_COVERS = "covers"
    }
}

/**
 * 体积格式化：B / KB / MB 三档，1024 进位；负输入按 0 处理。
 * 抽成顶层函数，预览卡与历史列表共用，避免两处各写一套进位规则。
 */
fun formatBackupBytes(totalBytes: Long): String {
    val bytes = totalBytes.coerceAtLeast(0L)
    return when {
        bytes < KB -> "$bytes B"
        bytes < MB -> "${bytes / KB} KB"
        else -> "${bytes / MB} MB"
    }
}

private const val KB = 1024L
private const val MB = KB * 1024L
