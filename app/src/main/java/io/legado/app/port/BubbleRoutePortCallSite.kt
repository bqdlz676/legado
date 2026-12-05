package io.legado.app.port

/**
 * [BubbleRoutePort] 调用方改造点登记（FU-104）。
 *
 * 〔口径〕本件登记「哪些既有调用点将来把直连 InkActionDispatcher / onAction 通道
 * 换成认 [BubbleRoutePort] 接口」；R3 约束：本单不改既有文件调用行，改造由后续接线单
 * 逐点落实。验收口径（R4）：改造后调用方目录 grep 不到实现类名（测试与 Adapter 自身除外）。
 *
 * 〔清单来源〕2026-12-05 基线 `grep -n "onAction|dispatch(|startActivity"
 * app/src/main/java/io/legado/app/ui/book/read/ink --include=*.kt`；条目路径相对仓库根，
 * 行号为基线命中行。
 */
object BubbleRoutePortCallSite {

    /**
     * 一处待改造调用点。
     *
     * @param file 既有源文件相对仓库路径
     * @param line 基线命中行号
     * @param entry 入口 / 用途标识（对话标识，不做业务解释）
     */
    data class CallSite(val file: String, val line: Int, val entry: String)

    /** 既有气泡路由 / 拉起调用点清单（5 处）。 */
    val sites: List<CallSite> = listOf(
        CallSite(
            "app/src/main/java/io/legado/app/ui/book/read/ink/InkActionDispatcher.kt",
            116,
            "动作分发唯一出口 dispatch",
        ),
        CallSite(
            "app/src/main/java/io/legado/app/ui/book/read/ink/InkActionDispatcher.kt",
            119,
            "唯一 startActivity 拉起",
        ),
        CallSite(
            "app/src/main/java/io/legado/app/ui/book/read/ink/InkBubble.kt",
            337,
            "动作 chip onAction 回调",
        ),
        CallSite(
            "app/src/main/java/io/legado/app/ui/book/read/ink/InkBubble.kt",
            316,
            "人物摘要行复用 onAction 通道",
        ),
        CallSite(
            "app/src/main/java/io/legado/app/ui/book/read/ink/InkReadActivity.kt",
            280,
            "web 兜底外部链接 startActivity",
        ),
    )
}
