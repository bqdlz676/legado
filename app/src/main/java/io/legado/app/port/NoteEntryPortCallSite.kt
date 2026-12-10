package io.legado.app.port

/**
 * [NoteEntryPort] 调用方改造点登记（FU-216）。
 *
 * 〔口径〕本件只登记「哪些既有调用点将来把直连 HighlightNoteDialog 换成认 [NoteEntryPort]
 * 接口」；R3 约束：本单不改既有文件调用行，改造由后续接线单逐点落实。验收口径（R4）：
 * 改造后调用方目录 grep 不到实现类名（测试与 Adapter 自身除外）。
 *
 * 〔清单来源〕2026-12-05 基线 `grep -rln "HighlightNoteDialog|openHighlightNoteDialog"
 * app/src/main --include=*.kt`，排除实现件自身 `ui/book/read/HighlightNoteDialog.kt`
 * 与端口登记件；条目路径相对仓库根。
 */
object NoteEntryPortCallSite {

    /**
     * 一处待改造调用点。
     *
     * @param file 既有源文件相对仓库路径
     * @param entry 入口 / 批注用途标识（对话标识，不做业务解释）
     */
    data class CallSite(val file: String, val entry: String)

    /** 既有批注弹窗入口调用点清单（3 处）；现状为直连 HighlightNoteDialog。 */
    val sites: List<CallSite> = listOf(
        CallSite(
            "app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt",
            "阅读页批注入口",
        ),
        CallSite(
            "app/src/main/java/io/legado/app/ui/book/toc/HighlightFragment.kt",
            "目录高亮列表批注入口",
        ),
        CallSite(
            "app/src/main/java/io/legado/app/ui/book/toc/TocActivity.kt",
            "目录宿主批注入口",
        ),
    )
}
