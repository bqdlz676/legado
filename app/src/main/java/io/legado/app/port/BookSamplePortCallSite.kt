package io.legado.app.port

/**
 * [io.legado.app.core.port.BookSamplePort] 待改造调用点登记册（FU-401）。
 *
 * 口径（R3）：本件只登记「当前直调平台 assets 取内置书目、日后应改走端口」的位置，本轮
 * 不迁移任何既有文件；`before` 为现状写法，`after` 为目标端口写法，供后续接线对照。
 * 登记条目均来自仓内真实 grep 命中行，不虚构文件或行号。
 */
object BookSamplePortCallSite {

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
            file = "app/src/main/java/io/legado/app/help/DefaultData.kt",
            line = 88,
            before = "fun importBundledBooks() {",
            after = "// 内置样本改由 bookSamplePort.samples() 注入，导入书架逻辑留在调用方",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/help/DefaultData.kt",
            line = 93,
            before = "val names = appCtx.assets.list(\"books\") ?: emptyArray()",
            after = "// 书目列举改走 bookSamplePort.samples()，调用方不再直调 assets.list",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/help/DefaultData.kt",
            line = 98,
            before = "appCtx.assets.open(\"books/\$n\").use { ins ->",
            after = "// 样本正文改由 SampleRef.bytes 给出，调用方不再直调 assets.open",
        ),
    )
}
