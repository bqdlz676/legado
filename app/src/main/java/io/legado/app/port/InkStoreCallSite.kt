package io.legado.app.port

/**
 * [io.legado.app.core.port.InkStore] 待改造调用点登记册（FU-220）。
 *
 * 口径（R3）：本件只登记「当前持有 / 追加笔迹、日后应改走端口存取」的位置，本轮不迁移
 * 任何既有文件；`before` 为现状写法，`after` 为目标端口写法。登记条目均来自仓内真实
 * grep 命中行，不虚构文件或行号。
 */
object InkStoreCallSite {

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
            before = "val strokes: List<Stroke> = emptyList()",
            after = "// 初始化改调 inkStore.load(pageId) 回填笔迹列表",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/ui/components/inkslate/InkSlateModel.kt",
            line = 235,
            before = "strokes = strokes + finished,",
            after = "// 落盘改调 inkStore.save(pageId, strokes + finished)",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/ui/book/read/page/InkView.kt",
            line = 73,
            before = "private val strokes = ArrayList<Stroke>()",
            after = "// 笔迹源改调 inkStore.load(pageId)",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/ui/components/inkslate/InkSlateModel.kt",
            line = 90,
            before = "data class Stroke(",
            after = "// 对外持久化形态对齐 core.port.InkStroke",
        ),
    )
}
