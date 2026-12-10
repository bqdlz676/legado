package io.legado.app.port

/**
 * [FoldHostPort] 调用方改造点登记（FU-214）。
 *
 * 〔口径〕本件登记「哪些既有调用点将来把直连 PeelSpring / peelProgress 通道换成认
 * [FoldHostPort] 接口」；R3 约束：本单不改既有文件调用行，改造由后续接线单逐点落实。
 * 验收口径（R4）：改造后调用方目录 grep 不到实现类名（测试与 Adapter 自身除外）。
 *
 * 〔清单来源〕2026-12-05 基线 `grep -n "peelSpring|peelProgress|PEEL_CORNER"
 * app/src/main/java/io/legado/app/ui/book/read/ink --include=*.kt`；条目路径相对仓库根，
 * 行号为基线命中行。
 */
object FoldHostPortCallSite {

    /**
     * 一处待改造调用点。
     *
     * @param file 既有源文件相对仓库路径
     * @param line 基线命中行号
     * @param entry 入口 / 用途标识（对话标识，不做业务解释）
     */
    data class CallSite(val file: String, val line: Int, val entry: String)

    /** 既有掀角 / 弹簧调用点清单（5 处）。 */
    val sites: List<CallSite> = listOf(
        CallSite(
            "app/src/main/java/io/legado/app/ui/book/read/ink/VerticalPageView.kt",
            100,
            "peelSpring 弹簧装配",
        ),
        CallSite(
            "app/src/main/java/io/legado/app/ui/book/read/ink/VerticalPageView.kt",
            389,
            "角点折起量 corner 计算",
        ),
        CallSite(
            "app/src/main/java/io/legado/app/ui/book/read/ink/VerticalPageView.kt",
            391,
            "折起量 peel = corner * progress",
        ),
        CallSite(
            "app/src/main/java/io/legado/app/ui/book/read/ink/VerticalPageView.kt",
            470,
            "帧推进 peelSpring update",
        ),
        CallSite(
            "app/src/main/java/io/legado/app/ui/book/read/ink/InkReadController.kt",
            274,
            "与翻页共用通道 startPageTurn",
        ),
    )
}
