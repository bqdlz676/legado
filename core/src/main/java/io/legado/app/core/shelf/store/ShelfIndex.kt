package io.legado.app.core.shelf.store

import io.legado.app.core.shelf.model.ShelfBook
import io.legado.app.core.shelf.model.ShelfGroup

/**
 * 书架内存索引：按 id / 状态桶 / 关键词查询当前批次条目；rebuild 可整体换批而不新建对象。
 *
 * 〔纯函数边界〕索引只对构造时传入的批次负责；查询不产生 IO、不触发回源。
 * 关键词命中口径：标题或作者归一（去首尾空白 + 小写）后包含归一关键词即命中；
 * 空关键词视为不过滤，返回全量。结果保留输入次序，确定性可测。
 */
class ShelfIndex(books: List<ShelfBook>) {

    private var current: List<ShelfBook> = books.toList()

    /** 整体重建索引：旧批次随即失效，后续查询只看新批次。 */
    fun rebuild(books: List<ShelfBook>) {
        current = books.toList()
    }

    /** 按 id 精确查找；未命中返回 null。 */
    fun byId(id: String): ShelfBook? = current.firstOrNull { it.id == id }

    /** 按状态桶取成员；保留输入次序。 */
    fun byGroup(g: ShelfGroup): List<ShelfBook> = current.filter { it.group == g }

    /** 标题 / 作者 / 关键词归一：小写、去首尾空白、剔除内部所有空白后再比较。 */
    private fun normText(s: String): String = Regex("\\s+").replace(s.trim().lowercase(), "")

    /** 按标题 / 作者关键词模糊匹配；忽略大小写与所有空白；空关键词返回全量。 */
    fun byKeyword(k: String): List<ShelfBook> {
        val norm = normText(k)
        if (norm.isEmpty()) return current.toList()
        return current.filter {
            normText(it.title).contains(norm) ||
                normText(it.author).contains(norm)
        }
    }
}
