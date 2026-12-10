package io.legado.app.port

/**
 * [io.legado.app.core.port.Resource2Port] 待改造调用点登记册（FU-114）。
 *
 * 口径（R3）：本件只登记「当前直调平台资源句柄、日后应改走端口」的位置，本轮不迁移任何
 * 既有文件；`before` 为现状写法，`after` 为目标端口写法，供后续接线对照。登记条目均来自
 * 仓内真实 grep 命中行，不虚构文件或行号。
 */
object Resource2CallSite {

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
            file = "app/src/main/java/io/legado/app/service/ExportBookService.kt",
            line = 922,
            before = "appCtx.assets.open(\"epub/fonts.css\").readBytes()",
            after = "resourcePort.readBytes(\"epub/fonts.css\")",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/ui/font/AndroidFontSource.kt",
            line = 20,
            before = "assets.list(dir)?.toList().orEmpty()",
            after = "resourcePort.list(dir)",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/ui/config/ConfigActivity.kt",
            line = 103,
            before = "String(assets.open(assetName).readBytes())",
            after = "resourcePort.readBytes(assetName)?.decodeToString()",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/ui/dict/rule/DictRuleActivity.kt",
            line = 137,
            before = "assets.open(\"web/help/md/dictRuleHelp.md\").readBytes().decodeToString()",
            after = "resourcePort.readBytes(\"web/help/md/dictRuleHelp.md\")?.decodeToString()",
        ),
    )
}
