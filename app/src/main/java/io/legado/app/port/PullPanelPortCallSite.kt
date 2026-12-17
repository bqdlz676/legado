package io.legado.app.port

/**
 * [io.legado.app.core.port.PullPanelPort] 待改造调用点登记册（FU-212）。
 *
 * 口径（R3）：本件只登记「当前自持拖拽偏移、日后应改走端口快照 + 共用 SheetPort
 * 吸附口径」的位置，本轮不迁移任何既有文件；`before` 为现状写法，`after` 为目标
 * 端口写法。登记条目均来自仓内真实 grep 命中行，不虚构文件或行号。
 */
object PullPanelPortCallSite {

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
            file = "app/src/main/java/io/legado/app/ui/components/InkHalfSheetBare.kt",
            line = 80,
            before = "var dragOffsetPx by remember { mutableStateOf(0f) }",
            after = "// 快照改由 pullPanel.snapshot() 提供 offsetPx / mode",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/ui/components/InkHalfSheetBare.kt",
            line = 116,
            before = "if (delta > 0f) dragOffsetPx += delta",
            after = "// 跟手偏移只更新快照输入；吸附判定交 pullPanel.settle(..., sheetPort)",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/ui/components/InkHalfSheetBare.kt",
            line = 124,
            before = ".offset { IntOffset(0, dragOffsetPx.roundToInt()) }",
            after = "// 渲染消费 pullPanel.snapshot().offsetPx（px），不本地判阈值",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/ui/components/InkHalfSheet.kt",
            line = 111,
            before = "var dragOffsetPx by remember { mutableStateOf(0f) }",
            after = "// 对照旧件：拖拽态改挂端口快照，阈值口径并入 SheetPort 单源",
        ),
    )
}
