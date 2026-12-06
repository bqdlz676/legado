package io.legado.app.core.shelf.store

import io.legado.app.core.shelf.model.ShelfBook

/**
 * 两批书架条目的差量：新增 id / 移除 id / 字段变化 id；id 列表分别按新批、旧批出现次序排列，确定可测。
 *
 * @param added 新批有、旧批没有的 id
 * @param removed 旧批有、新批没有的 id
 * @param updated 两批都有、且条目整体不相等的 id；逐字段相等不计入
 */
data class ShelfDiff(
    val added: List<String>,
    val removed: List<String>,
    val updated: List<String>,
)

/**
 * 按 id 比对两批条目：added / removed 看 id 集合差；updated 要求同 id 条目整体不相等。
 * 纯函数：同输入两次调用，三个列表逐位一致。
 */
fun diff(old: List<ShelfBook>, new: List<ShelfBook>): ShelfDiff {
    val oldById = old.associateBy { it.id }
    val newById = new.associateBy { it.id }

    val added = new.filter { it.id !in oldById }.map { it.id }
    val removed = old.filter { it.id !in newById }.map { it.id }
    val updated = new.filter {
        val oldBook = oldById[it.id]
        oldBook != null && oldBook != it
    }.map { it.id }

    return ShelfDiff(added = added, removed = removed, updated = updated)
}
