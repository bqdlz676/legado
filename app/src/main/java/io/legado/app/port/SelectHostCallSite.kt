package io.legado.app.port

/**
 * [io.legado.app.core.port.SelectHostPort] 待改造调用点登记册（FU-302）。
 *
 * 口径（R3）：本件只登记「当前持有选区状态 / 两端定位、日后应改走端口快照」的位置，
 * 本轮不迁移任何既有文件；`before` 为现状写法，`after` 为目标端口写法。登记条目均来自
 * 仓内真实 grep 命中行，不虚构文件或行号。
 */
object SelectHostCallSite {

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
            file = "app/src/main/java/io/legado/app/ui/book/read/page/ReadView.kt",
            line = 198,
            before = "var isTextSelected = false",
            after = "// 选区开关对齐 selectHostPort.snapshot() 的空 / 非空范围态",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/ui/book/read/page/ReadView.kt",
            line = 717,
            before = "val startPos = textPos.copy()",
            after = "// 起始手柄位置对齐 selectHostPort.snapshot().handles[0]（SelectHandle）",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/ui/book/read/page/ReadView.kt",
            line = 735,
            before = "curPage.selectStartMoveIndex(startPos)",
            after = "// 起始端定位改调 selectHostPort.selectRange(range)",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/ui/book/read/page/ReadView.kt",
            line = 882,
            before = "private fun selectText(x: Float, y: Float) {",
            after = "// 选词入口走 selectHostPort；手势冲突按 长按 > 掀角 > 缩放 裁决",
        ),
    )
}
