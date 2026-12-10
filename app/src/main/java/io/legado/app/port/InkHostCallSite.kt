package io.legado.app.port

/**
 * [io.legado.app.core.port.InkHostPort] 待改造调用点登记册（FU-219）。
 *
 * 口径（R3）：本件只登记「当前持有画板状态 / 工具 / 撤销深度、日后应改走端口快照」的
 * 位置，本轮不迁移任何既有文件；`before` 为现状写法，`after` 为目标端口写法。登记条目
 * 均来自仓内真实 grep 命中行，不虚构文件或行号。
 */
object InkHostCallSite {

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
            file = "app/src/main/java/io/legado/app/ui/components/inkslate/InkSlateModel.kt",
            line = 173,
            before = "val strokes: List<Stroke> = emptyList(),",
            after = "// 快照笔迹集合对齐 inkHostPort.snapshot().strokes（core.port.InkStroke）",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/ui/components/inkslate/InkSlateModel.kt",
            line = 175,
            before = "val tool: InkTool = InkTool.BRUSH,",
            after = "// 当前工具对齐 inkHostPort.snapshot().tool（core.port.InkHostTool）",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/ui/components/inkslate/InkSlateModel.kt",
            line = 186,
            before = "val canUndo: Boolean get() = strokes.isNotEmpty() || currentStroke != null",
            after = "// 撤销深度改读 inkHostPort.snapshot().undoDepth，上限 MAX_UNDO_DEPTH",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/ui/book/read/page/InkView.kt",
            line = 73,
            before = "private val strokes = ArrayList<Stroke>()",
            after = "// 笔迹源改读 inkHostPort.snapshot().strokes",
        ),
    )
}
