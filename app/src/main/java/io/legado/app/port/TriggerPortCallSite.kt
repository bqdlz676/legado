package io.legado.app.port

/**
 * [io.legado.app.core.port.TriggerPort] 调用方改造点登记（FU-227）。
 *
 * 本件不改既有文件，只登记未来接线位置、消费端口与改造前直连的具体件，供主控逐路径
 * 复核（R7）。验收口径（R4）：接线完成后，调用方目录 grep 不到适配器类与具体
 * EventTrigger / TriggerEngine 实现类名；消费方只持有 core 接口类型。
 *
 * 〔清单来源〕2026-12-05 基线 `grep -n "EventTrigger.fire\|TriggerEngine.evaluate"
 * app/src/main --include=*.kt`；条目路径相对仓库根，行号为基线命中行。
 */
object TriggerPortCallSite {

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

    /** 既有触发调用点清单（2 处）。 */
    val sites: List<CallSite> = listOf(
        CallSite(
            "app/src/main/java/io/legado/app/help/sim/SimEngine.kt",
            403,
            "战役回合 EventTrigger.fire 收集 FiredEvent",
        ),
        CallSite(
            "app/src/main/java/io/legado/app/ui/map/crossing/engine/CampaignController.kt",
            332,
            "条件触发器 TriggerEngine.evaluate 求值命中",
        ),
    )
}
