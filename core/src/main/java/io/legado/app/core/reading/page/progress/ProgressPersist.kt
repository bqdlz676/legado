package io.legado.app.core.reading.page.progress

/**
 * 进度快照持久化：version=1 串形 `v1:<current>:<total>:<firstChar>`。
 *
 * 〔回落口径〕非法串（null / 空白 / 段数不足 / 非数字 / 版本不符）走默认
 * [PageProgress.Empty]，不抛异常；恢复后再由 [PageProgress.of] 夹取一次。
 */
object ProgressPersist {

    private const val VERSION = "v1"
    private const val SEGMENT_COUNT = 4

    /** 落快照；字段为负 / 越界的进度先不兜底，落盘值以调用方夹取后的为准。 */
    fun snapshot(progress: PageProgress): String =
        listOf(
            VERSION,
            progress.currentPage.toString(),
            progress.totalPages.toString(),
            progress.firstCharIndex.toString(),
        ).joinToString(":")

    /** 读快照；任何脏输入回落空进度，不抛异常。 */
    fun restore(raw: String?): PageProgress {
        if (raw.isNullOrBlank()) return PageProgress.Empty
        val parts = raw.trim().split(":")
        if (parts.size != SEGMENT_COUNT || parts[0] != VERSION) return PageProgress.Empty

        val current = parts[1].toIntOrNull() ?: return PageProgress.Empty
        val total = parts[2].toIntOrNull() ?: return PageProgress.Empty
        val first = parts[3].toIntOrNull() ?: return PageProgress.Empty
        return PageProgress.of(current, total, first)
    }
}
