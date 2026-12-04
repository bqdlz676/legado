package io.legado.app.core.text.layout.bookmark

/**
 * 改名回执：一次 [Rename.rename] 的归宿与标记。
 *
 * @property list 改名后的书签表；未命中或拒绝时原样返回。
 * @property renamed 改名成功。
 * @property notFound id 在表中不存在。
 * @property emptyTitle 新标题空白，拒绝改名（不许把书签改成无名）。
 * @property titleTrimmed 新标题超长，已截断。
 */
data class RenameResult(
    val list: List<Mark>,
    val renamed: Boolean,
    val notFound: Boolean,
    val emptyTitle: Boolean,
    val titleTrimmed: Boolean,
)

/**
 * 书签改名：按 id 定位；空白标题拒绝，超长截断。
 *
 * 为什么空白必须拒绝：书签是读者自己留的锚点，改成无名等于把锚点抹掉；
 * 自动命名只在新建时兜底，改名入口不替用户造一个章名。
 */
object Rename {

    /**
     * @param list 既有书签表；原样读取，返回新表。
     * @param id 目标书签标识。
     * @param title 新标题；空白标 [RenameResult.emptyTitle] 拒改。
     * @param stats 可选记账。
     */
    fun rename(
        list: List<Mark>,
        id: String,
        title: String,
        stats: BookmarkStats? = null,
    ): RenameResult {
        val index = list.indexOfFirst { it.id == id }
        if (index < 0) {
            stats?.recordNotFound()
            return RenameResult(
                list = list.toList(),
                renamed = false,
                notFound = true,
                emptyTitle = false,
                titleTrimmed = false,
            )
        }

        if (title.isBlank()) {
            stats?.recordEmptyTitle()
            return RenameResult(
                list = list.toList(),
                renamed = false,
                notFound = false,
                emptyTitle = true,
                titleTrimmed = false,
            )
        }

        val baseTitle = title.trim()
        val trimmed = baseTitle.length > Mark.TITLE_LIMIT
        val finalTitle = if (trimmed) baseTitle.take(Mark.TITLE_LIMIT) else baseTitle
        if (trimmed) stats?.recordTitleTrimmed()

        val next = list.toMutableList()
        next[index] = next[index].copy(title = finalTitle)
        stats?.recordRenamed()
        stats?.sample(next)

        return RenameResult(
            list = next.toList(),
            renamed = true,
            notFound = false,
            emptyTitle = false,
            titleTrimmed = trimmed,
        )
    }
}
