package io.legado.app.port

/**
 * [io.legado.app.core.port.SearchEntryPort] 调用方改造点登记（FU-224）。
 *
 * 本件不改既有文件，只登记未来接线位置、消费端口与改造前直连的具体件，供主控逐路径
 * 复核（R7）。验收口径（R4）：接线完成后，调用方目录 grep 不到适配器类与具体
 * Router / Activity 实现类名；消费方只持有 core 接口类型。
 *
 * 〔清单来源〕2026-12-05 基线 `grep -n "openSearchActivity\|openShelfSearch\|enqueue"
 * app/src/main/java/io/legado/app/ui/main app/src/main/java/io/legado/app/ui/book/read
 * --include=*.kt`；条目路径相对仓库根，行号为基线命中行。
 */
object SearchEntryPortCallSite {

    /**
     * 一处待改造调用点。
     *
     * @param file 既有源文件相对仓库路径
     * @param line 基线命中行号
     * @param entry 入口 / 用途标识（对话标识，不做业务解释）
     */
    data class CallSite(
        val file: String,
        val line: Int,
        val entry: String,
    )

    /** 既有检索入口调用点清单（5 处；书架槽 2 处、阅读页 3 处）。 */
    val sites: List<CallSite> = listOf(
        CallSite(
            "app/src/main/java/io/legado/app/ui/main/bookshelf/ShelfSearchHandoff.kt",
            73,
            "书架槽路由 openShelfSearch",
        ),
        CallSite(
            "app/src/main/java/io/legado/app/ui/main/MainActivity.kt",
            144,
            "跨页检索 extras 排队 enqueue",
        ),
        CallSite(
            "app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt",
            2282,
            "阅读页检索拉起 openSearchActivity",
        ),
        CallSite(
            "app/src/main/java/io/legado/app/ui/book/read/ReadMenu.kt",
            557,
            "阅读菜单检索回调 openSearchActivity(null)",
        ),
        CallSite(
            "app/src/main/java/io/legado/app/ui/book/read/SearchMenu.kt",
            148,
            "检索菜单回调 openSearchActivity(query)",
        ),
    )
}
