package io.legado.app.core.a2.tocx2

/**
 * 漂移条目：旧目录里的一条章记录，待按标题在新目录里重定位。
 *
 * @param title 章标题；重定位的唯一锚点
 * @param oldOffset 旧目录记录的偏移；负数是脏数据
 */
data class DriftItem(
    val title: String,
    val oldOffset: Int,
)

/**
 * 重定位后的章记录。
 *
 * @param title 章标题原文
 * @param oldOffset 重定位前的旧偏移，留痕对账用
 * @param newOffset 重定位后偏移；unresolved / invalid 时保留旧偏移
 * @param unresolved 标题在新目录中找不到；不猜位置，保留旧偏移
 * @param invalid 偏移为负值的脏数据；保留旧偏移，不参与对账
 */
data class RelocatedItem(
    val title: String,
    val oldOffset: Int,
    val newOffset: Int,
    val unresolved: Boolean,
    val invalid: Boolean,
)

/**
 * 章节偏移漂移修复：按标题重定位。
 *
 * 为什么锚定标题而不是偏移：正文改版后字距、插页、注脚都会让旧偏移整体
 * 平移，直接拿旧偏移套新文本必错位；标题是跨版本稳定的语义锚点，先用标题
 * 找回章，再取新目录里的偏移。
 */
object Drift {

    /**
     * 批量重定位。
     *
     * @param items 旧目录条目序列
     * @param current 新目录标题到偏移的映射；键重复时以映射最后一次为准
     */
    fun relocate(items: List<DriftItem>, current: Map<String, Int>): List<RelocatedItem> {
        return items.map { item ->
            if (item.oldOffset < 0) {
                // 负值是脏偏移：判 invalid，保留旧值，不参与重定位分支。
                RelocatedItem(
                    title = item.title,
                    oldOffset = item.oldOffset,
                    newOffset = item.oldOffset,
                    unresolved = false,
                    invalid = true,
                )
            } else {
                val hit = current[item.title]
                when {
                    hit == null -> RelocatedItem(
                        title = item.title,
                        oldOffset = item.oldOffset,
                        newOffset = item.oldOffset,
                        unresolved = true,
                        invalid = false,
                    )

                    hit < 0 -> RelocatedItem(
                        title = item.title,
                        oldOffset = item.oldOffset,
                        newOffset = item.oldOffset,
                        unresolved = false,
                        invalid = true,
                    )

                    else -> RelocatedItem(
                        title = item.title,
                        oldOffset = item.oldOffset,
                        newOffset = hit,
                        unresolved = false,
                        invalid = false,
                    )
                }
            }
        }
    }
}
