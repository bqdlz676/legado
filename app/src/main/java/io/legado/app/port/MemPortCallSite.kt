package io.legado.app.port

/**
 * [io.legado.app.core.port.MemPort] 待改造调用点登记册（FU-502）。
 *
 * 口径（R3）：本件只登记「当前直读 Runtime 内存、日后可归并到端口只读观测」的位置，
 * 本轮不迁移任何既有文件；`before` 为现状写法，`after` 为目标端口写法。
 * 登记条目均来自仓内真实 grep 命中行，不虚构文件或行号。
 */
object MemPortCallSite {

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
            file = "app/src/main/java/io/legado/app/help/CrashHandler.kt",
            line = 119,
            before = "map[\"heapSize\"] = Runtime.getRuntime().maxMemory().toString()",
            after = "// 内存峰值只读观测改走 memPort.peak()，CI 侧采样 ≥1s，不影响运行时",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/utils/LogUtils.kt",
            line = 127,
            before = "append(\"heapSize=\").append(Runtime.getRuntime().maxMemory()).append(\"\\n\")",
            after = "// 日志内存读数改走 memPort.peak()，字节口径，不在高频路径挂回调",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/ui/map/globe/astro/data/StarCatalog.kt",
            line = 124,
            before = "Runtime.getRuntime().freeMemory() >= rows * PYRAMID_ROW_BYTES",
            after = "// 合并守卫所需空闲内存归既有评估；峰值观测改走 memPort.peak() 只读面",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/ui/book/read/ink/InkSpec.kt",
            line = 101,
            before = "val heapGb = Runtime.getRuntime().maxMemory() / 1024.0 / 1024.0 / 1024.0",
            after = "// 堆容量换算保留既有口径；CI 峰值度量经 memPort 只读透出",
        ),
    )
}
