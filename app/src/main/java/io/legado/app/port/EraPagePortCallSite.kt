package io.legado.app.port

/**
 * [io.legado.app.core.port.EraPagePort] 待改造调用点登记册（FU-208）。
 *
 * 口径（R3）：本件只登记「当前纪年页直读 Intent extra / 内联拼装标签、日后应改走端口」的
 * 位置，本轮不迁移任何既有文件；`before` 为现状写法，`after` 为目标端口写法，供后续接线
 * 对照。登记条目均来自仓内真实 grep 命中行，不虚构文件或行号。
 */
object EraPagePortCallSite {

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
            file = "app/src/main/java/io/legado/app/ui/book/read/ink/InkTimelineActivity.kt",
            line = 59,
            before = "val year = intent.getIntExtra(EXTRA_YEAR, Int.MIN_VALUE)",
            after = "// 年份入参改由 eraPagePort.page(year) 出快照，渲染件不再直读 Intent extra",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/ui/book/read/ink/InkTimelineActivity.kt",
            line = 63,
            before = "InkTimelineScreen(initialYear = year, label = label)",
            after = "// 页面标签改由 EraPage.dynastyLabel / ganzhi / zodiac 喂给渲染件",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/help/chrono/Chronology.kt",
            line = 46,
            before = "data class Era(val name: String, val dynasty: String, val startYear: Int, val endYear: Int)",
            after = "// 朝代标注口径复用既有纪年图层；端口不复制 Era 字段，只承载结论文案",
        ),
    )
}
