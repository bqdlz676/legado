package io.legado.app.port

/**
 * [TurnHostPort] 调用方改造点登记（FU-213）。
 *
 * 〔口径〕本件登记「哪些既有调用点将来把直连控制器 / 门禁翻页通道换成认
 * [TurnHostPort] 接口」；R3 约束：本单不改既有文件调用行，改造由后续接线单逐点落实。
 * 验收口径（R4）：改造后调用方目录 grep 不到实现类名（测试与 Adapter 自身除外）。
 *
 * 〔清单来源〕2026-12-05 基线 `grep -n "turnPage(|evaluate(|startPageTurn"
 * app/src/main/java/io/legado/app/ui/book/read/ink --include=*.kt`；条目路径相对仓库根，
 * 行号为基线命中行。
 */
object TurnHostPortCallSite {

    /**
     * 一处待改造调用点。
     *
     * @param file 既有源文件相对仓库路径
     * @param line 基线命中行号
     * @param entry 入口 / 用途标识（对话标识，不做业务解释）
     */
    data class CallSite(val file: String, val line: Int, val entry: String)

    /** 既有翻页 / 门禁调用点清单（5 处）。 */
    val sites: List<CallSite> = listOf(
        CallSite(
            "app/src/main/java/io/legado/app/ui/book/read/ink/InkReadController.kt",
            270,
            "既有翻页通道 turnPage",
        ),
        CallSite(
            "app/src/main/java/io/legado/app/ui/book/read/ink/InkReadController.kt",
            494,
            "门禁放行后 turnPage(command.direction)",
        ),
        CallSite(
            "app/src/main/java/io/legado/app/ui/book/read/ink/PageTurnGate.kt",
            75,
            "门禁裁决 evaluate",
        ),
        CallSite(
            "app/src/main/java/io/legado/app/ui/book/read/ink/VerticalPageView.kt",
            153,
            "掀角动画起手 startPageTurn",
        ),
        CallSite(
            "app/src/main/java/io/legado/app/ui/book/read/ink/GestureRouter.kt",
            32,
            "边缘点按 host.turnPage(it)",
        ),
    )
}
