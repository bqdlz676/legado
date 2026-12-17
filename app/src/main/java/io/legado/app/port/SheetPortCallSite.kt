package io.legado.app.port

/**
 * [SheetPort] 调用方改造点登记（FU-203）。
 *
 * 〔口径〕本件登记「哪些既有调用点将来把直连 InkHalfSheet / InkHalfSheetBare 换成认
 * [SheetPort] 接口」；R3 约束：本单不改既有文件调用行，改造由后续接线单逐点落实。
 * 验收口径（R4）：改造后调用方目录 grep 不到实现类名（测试与 Adapter 自身除外）。
 *
 * 〔清单来源〕2026-12-05 基线 `grep -rln "InkHalfSheetBare(|InkHalfSheet("
 * app/src/main --include=*.kt`，排除实现件自身 `ui/components/InkHalfSheet.kt` 与
 * `ui/components/InkHalfSheetBare.kt`；条目路径相对仓库根。
 */
object SheetPortCallSite {

    /** 一处待改造调用点。 */
    data class CallSite(val file: String, val entry: String)

    /** 既有半屏 Sheet 调用点清单（14 处）；现状均为直连既有半屏视觉件。 */
    val sites: List<CallSite> = listOf(
        CallSite("app/src/main/java/io/legado/app/ui/autoTask/AutoTaskEditScreen.kt", "自动任务编辑 Sheet"),
        CallSite("app/src/main/java/io/legado/app/ui/autoTask/AutoTaskScreen.kt", "自动任务列表 Sheet"),
        CallSite("app/src/main/java/io/legado/app/ui/autoTask/ImportAutoTaskDialog.kt", "导入任务弹窗 Sheet"),
        CallSite("app/src/main/java/io/legado/app/ui/book/read/HighlightNoteDialog.kt", "划线批注弹窗 Sheet"),
        CallSite("app/src/main/java/io/legado/app/ui/book/read/ink/InkBubble.kt", "气泡详情 Sheet"),
        CallSite("app/src/main/java/io/legado/app/ui/book/read/ink/ReaderSheetOverlay.kt", "阅读页 Sheet 浮层"),
        CallSite("app/src/main/java/io/legado/app/ui/book/source/debug/SourceDebugScreen.kt", "源调试屏 Sheet"),
        CallSite("app/src/main/java/io/legado/app/ui/book/source/edit/SourceEditScreen.kt", "源编辑屏 Sheet"),
        CallSite("app/src/main/java/io/legado/app/ui/book/source/manage/SourceManageSheets.kt", "源管理 Sheet"),
        CallSite("app/src/main/java/io/legado/app/ui/components/HandleFileSheet.kt", "文件处理 Sheet"),
        CallSite("app/src/main/java/io/legado/app/ui/dict/DictDialog.kt", "词典弹窗 Sheet"),
        CallSite("app/src/main/java/io/legado/app/ui/dict/rule/DictRuleScreen.kt", "词典规则屏 Sheet"),
        CallSite("app/src/main/java/io/legado/app/ui/replace/ReplaceRuleScreen.kt", "替换规则屏 Sheet"),
        CallSite("app/src/main/java/io/legado/app/ui/replace/edit/ReplaceEditScreen.kt", "替换编辑屏 Sheet"),
    )
}
