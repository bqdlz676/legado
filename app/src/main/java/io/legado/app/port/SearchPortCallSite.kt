package io.legado.app.port

/**
 * [io.legado.app.core.port.SearchPort] 待改造调用点登记册（FU-223）。
 *
 * 口径（R3）：本件只登记「当前直调检索模型、日后应改走端口 query」的位置，本轮不
 * 迁移任何既有文件；`before` 为现状写法，`after` 为目标端口写法。登记条目均来自仓内
 * 真实 grep 命中行，不虚构文件或行号。
 */
object SearchPortCallSite {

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
            file = "app/src/main/java/io/legado/app/ui/main/search/InkSearchViewModel.kt",
            line = 105,
            before = "fun submit() {",
            after = "// 提交检索改调 searchPort.query(key, scope, page)",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/ui/main/search/InkSearchViewModel.kt",
            line = 228,
            before = "searchModel?.search(searchID, key)",
            after = "val page = searchPort.query(key, searchScope, pageCursor.currentPage())",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/model/webBook/SearchModel.kt",
            line = 57,
            before = "fun search(searchId: Long, key: String) {",
            after = "// 编排入口改由 SearchPort.query 承接 scope / page 入参",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/model/webBook/SearchModel.kt",
            line = 109,
            before = "withTimeout(30000L) {",
            after = "// 超时收口：保留已采条目，SearchPage.partial = true",
        ),
    )
}
