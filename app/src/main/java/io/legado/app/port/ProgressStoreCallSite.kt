package io.legado.app.port

/**
 * [io.legado.app.core.port.ProgressStore] 待改造调用点登记册（FU-211）。
 *
 * 口径（R3）：本件只登记「当前直写 / 直读仓内进度字段、日后应改走端口」的位置，本轮不迁移
 * 任何既有文件；`before` 为现状写法，`after` 为目标端口写法。登记条目均来自仓内真实
 * grep 命中行，不虚构文件或行号。
 */
object ProgressStoreCallSite {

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
            file = "app/src/main/java/io/legado/app/ui/book/read/ReadBookViewModel.kt",
            line = 136,
            before = "ReadBook.saveCurrentBookProgress() //启用恢复进度提示",
            after = "progressStore.save(book.bookUrl, rawPosition, durChapterIndex)",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/model/ReadBook.kt",
            line = 755,
            before = "fun saveCurrentBookProgress() {",
            after = "// 内部改调 progressStore.save(bookId, offset, chapterIndex)",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/model/ReadBook.kt",
            line = 737,
            before = "fun setProgress(progress: BookProgress) {",
            after = "// 内部改调 progressStore.load(bookId) 回填 SavedProgress",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/ui/book/read/ReadBookViewModel.kt",
            line = 301,
            before = "if (progress.durChapterIndex == book.durChapterIndex && progress.durChapterPos == book.durChapterPos) {",
            after = "val saved = progressStore.load(book.bookUrl) ?: return@syncBookProgress",
        ),
    )
}
