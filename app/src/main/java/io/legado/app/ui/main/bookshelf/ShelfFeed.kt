package io.legado.app.ui.main.bookshelf

import io.legado.app.data.entities.Book

/**
 * 书架首屏数据源合并（纯 JVM，无 Android 依赖，宿主单测可直接喂 `List<Book>`）。
 *
 * 首屏「未分组 / 根」视图 = 非本地未分组（`BookDao.flowRoot`）
 *  + 本地未分组（`BookDao.flowLocalNoGroup`）。
 *
 * 互斥口径：`flowRoot` 排除 local 位，`flowLocalNoGroup` 仅含 local 位；两路结果按 local 位
 * 天然不相交，合并不再按 bookUrl 二次去重。本函数只做拼接：不判重、不改字段、不排序
 * （全局按最近阅读时间排序仍由 Fragment 侧既有 `map sortedByDescending` 负责）。
 */
object ShelfFeed {

    /**
     * 合并根视图与本地未分组两路。
     *
     * @param root 非本地未分组书目（`flowRoot`）。
     * @param local 本地未分组书目（`flowLocalNoGroup`）。
     * @return 新列表：root 在前、local 在后，各自原有顺序保留；数量守恒；与入参无别名。
     */
    fun merge(root: List<Book>, local: List<Book>): List<Book> {
        if (root.isEmpty()) return local.toList()
        if (local.isEmpty()) return root.toList()
        return ArrayList<Book>(root.size + local.size).apply {
            addAll(root)
            addAll(local)
        }
    }
}
