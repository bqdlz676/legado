package io.legado.app.port

/**
 * [io.legado.app.core.port.ShelfPort] 待改造调用点登记册（FU-209）。
 *
 * 口径（R3）：本件只登记「当前书架宿主状态 / 排序过滤内联在视觉件与装载流程、日后应改走
 * 端口」的位置，本轮不迁移任何既有文件；`before` 为现状写法，`after` 为目标端口写法，供
 * 后续接线对照。登记条目均来自仓内真实 grep 命中行，不虚构文件或行号。
 */
object ShelfPortCallSite {

    /** 一条待改造点：[file] 相对路径，[line] 现状行号，[before] 现状写法，[after] 目标写法。 */
    data class Entry(
        val file: String,
        val line: Int,
        val before: String,
        val after: String,
    )

    /** 全部待改造点；新增点追加到表尾，不删除历史登记。 */
    val entries: List<Entry> = listOf(
        Entry(
            file = "app/src/main/java/io/legado/app/ui/main/bookshelf/ShelfBookUi.kt",
            line = 9,
            before = "data class ShelfBookUi(",
            after = "// 卡片模型字段由 ShelfBookRef 映射；端口书目引用不携带 UI 展示字段",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/ui/main/bookshelf/ShelfBookUi.kt",
            line = 27,
            before = "enum class ShelfState {",
            after = "// 视觉态机与 ShelfHostState 分工：前者管画面兜底，后者管书目 / 排序 / 过滤快照",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/ui/main/bookshelf/BookshelfViewModel.kt",
            line = 45,
            before = "}.awaitAll().filterNotNull()",
            after = "// 装载结果收口后改由 shelfPort.update(books, sort, filter) 出宿主快照",
        ),
    )
}
