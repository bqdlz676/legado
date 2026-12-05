package io.legado.app.port

/**
 * [io.legado.app.core.port.TurnEnginePort] 调用方改造点登记（FU-226）。
 *
 * 本件不改既有文件，只登记未来接线位置、消费端口与改造前直连的具体件，供主控逐路径
 * 复核（R7）。验收口径（R4）：接线完成后，调用方目录 grep 不到适配器类与具体
 * 积分 / 控制器实现类名；消费方只持有 core 接口类型。
 *
 * 〔清单来源〕2026-12-05 基线 `grep -n "SpringStep.step\|host.step(\|turnPage(\|evaluate("
 * core/src/main app/src/main --include=*.kt`；条目路径相对仓库根，行号为基线命中行。
 */
object TurnEnginePortCallSite {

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

    /** 既有引擎推进调用点清单（4 处）。 */
    val sites: List<CallSite> = listOf(
        CallSite(
            "core/src/main/java/io/legado/app/core/text/layout/spring/Converge.kt",
            51,
            "弹簧收敛循环内 SpringStep.step 积分推进",
        ),
        CallSite(
            "app/src/main/java/io/legado/app/ui/map/crossing/shell/CrossingShell.kt",
            95,
            "自动推演协程 host.step 逐回合驱动",
        ),
        CallSite(
            "app/src/main/java/io/legado/app/ui/book/read/ink/InkReadController.kt",
            270,
            "既有翻页通道 turnPage(direction)",
        ),
        CallSite(
            "app/src/main/java/io/legado/app/ui/book/read/ink/PageTurnGate.kt",
            75,
            "翻页门禁裁决 evaluate(direction)",
        ),
    )
}
