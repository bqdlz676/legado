package io.legado.app.port

/**
 * [TocPort] 调用方改造点登记（FU-217）。
 *
 * 〔口径〕本件只登记「哪些既有目录件将来把直列章集 / 当前章换成认 [TocPort] 接口」；
 * R3 约束：本单不改既有文件调用行，改造由后续接线单逐点落实。验收口径（R4）：改造后
 * 调用方目录 grep 不到实现类名（测试与 Adapter 自身除外）。
 *
 * 〔清单来源〕2026-12-05 基线目录 `app/src/main/java/io/legado/app/ui/book/toc/`，
 * 取章集装配 / 当前章滚动 / 展开态相关既有件；条目路径相对仓库根。
 */
object TocPortCallSite {

    /**
     * 一处待改造调用点。
     *
     * @param file 既有源文件相对仓库路径
     * @param entry 入口 / 目录用途标识（对话标识，不做业务解释）
     */
    data class CallSite(val file: String, val entry: String)

    /** 既有目录调用点清单（5 处）；现状为直列章集与私有滚动方法。 */
    val sites: List<CallSite> = listOf(
        CallSite(
            "app/src/main/java/io/legado/app/ui/book/toc/ChapterListFragment.kt",
            "目录章列表与回滚当前章",
        ),
        CallSite(
            "app/src/main/java/io/legado/app/ui/book/toc/ChapterListAdapter.kt",
            "目录章条目适配器",
        ),
        CallSite(
            "app/src/main/java/io/legado/app/ui/book/toc/TocActivity.kt",
            "目录宿主页",
        ),
        CallSite(
            "app/src/main/java/io/legado/app/ui/book/toc/TocListState.kt",
            "目录章集装配状态",
        ),
        CallSite(
            "app/src/main/java/io/legado/app/ui/book/toc/TocViewModel.kt",
            "目录展开态与章集ViewModel",
        ),
    )
}
