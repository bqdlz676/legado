package io.legado.app.port

/**
 * [io.legado.app.core.port.ShelfMutatePort] 待改造调用点登记册（FU-210）。
 *
 * 口径（R3）：本件只登记「当前直写书架删除、日后应改走端口软删 + 撤销窗口」的位置，
 * 本轮不迁移任何既有文件；`before` 为现状写法，`after` 为目标端口写法。登记条目均
 * 来自仓内真实 grep 命中行，不虚构文件或行号。
 */
object ShelfMutateCallSite {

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
            file = "app/src/main/java/io/legado/app/ui/main/bookshelf/InkShelfFragment.kt",
            line = 311,
            before = "private fun deleteBook(ui: ShelfBookUi) {",
            after = "// 内部改调 shelfMutate.softDelete(book.bookUrl) 登记 5s 撤销窗口",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/ui/main/bookshelf/InkShelfFragment.kt",
            line = 314,
            before = "appDb.bookDao.delete(book)",
            after = "shelfMutate.softDelete(book.bookUrl) // 窗口内可 undoDelete 撤销",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/ui/book/manage/BookshelfManageViewModel.kt",
            line = 97,
            before = "fun deleteBook(books: List<Book>, deleteOriginal: Boolean = false) {",
            after = "// 批量改调 shelfMutate.softDelete 逐条登记票据，撤销窗口统一收口",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/ui/book/manage/BookshelfManageViewModel.kt",
            line = 100,
            before = "appDb.bookDao.delete(*books.toTypedArray())",
            after = "// 窗口外收口改调 shelfMutate.commitDelete(book.bookUrl)",
        ),
    )
}
