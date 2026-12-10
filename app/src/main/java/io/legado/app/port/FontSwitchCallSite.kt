package io.legado.app.port

/**
 * [io.legado.app.core.port.FontSwitchPort] 待改造调用点登记册（FU-218）。
 *
 * 口径（R3）：本件只登记「当前直接读写字体配置、日后应改走端口切换」的位置，本轮不迁移
 * 任何既有文件；`before` 为现状写法，`after` 为目标端口写法。登记条目均来自仓内真实
 * grep 命中行，不虚构文件或行号。
 */
object FontSwitchCallSite {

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
            file = "app/src/main/java/io/legado/app/ui/book/read/config/ReadStyleDialog.kt",
            line = 219,
            before = "ReadBookConfig.textFont = path",
            after = "// 切字改调 fontSwitchPort.switchFont(FontRef(path, variant))；行高重算留 Host",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/ui/book/read/page/provider/ChapterProvider.kt",
            line = 281,
            before = "typeface = getTypeface(ReadBookConfig.textFont)",
            after = "// 当前字体标识改读 fontSwitchPort.currentFont()；视觉侧不重量行高",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/help/config/ReadBookConfig.kt",
            line = 469,
            before = "var textFont: String",
            after = "// 字体标识对外形态对齐 core.port.FontRef",
        ),
    )
}
