package io.legado.app.port

/**
 * [io.legado.app.core.port.SimHostPort] 调用方改造点登记（FU-229）。
 *
 * 〔口径〕本件登记「哪些既有调用点将来把直连 ReplayState 浮点时刻通道换成认
 * [SimHostPort] 接口」；R3 约束：本单不改既有文件调用行，改造由后续接线单逐点落实。
 * 验收口径（R4）：改造后调用方目录 grep 不到实现类名（测试与 Adapter 自身除外）。
 *
 * 〔清单来源〕2026-12-05 基线 grep 命中 `seek(` / `update(` / `ReplayState`
 * `app/src/main/java/io/legado/app/ui/map`；条目路径相对仓库根，行号为基线命中行。
 */
object SimHostPortCallSite {

    /**
     * 一处待改造调用点。
     *
     * @param file 既有源文件相对仓库路径
     * @param line 基线命中行号
     * @param entry 入口 / 用途标识（对话标识，不做业务解释）
     */
    data class CallSite(val file: String, val line: Int, val entry: String)

    /** 既有回放 / 寻址调用点清单。 */
    val sites: List<CallSite> = listOf(
        CallSite(
            "app/src/main/java/io/legado/app/ui/map/globe/replay/ReplayState.kt",
            19,
            "既有回放状态件 ReplayState 装配",
        ),
        CallSite(
            "app/src/main/java/io/legado/app/ui/map/globe/replay/ReplayState.kt",
            54,
            "时刻拖拽定位 seek(turnValue)",
        ),
        CallSite(
            "app/src/main/java/io/legado/app/ui/map/globe/replay/ReplayState.kt",
            64,
            "帧推进 update(dt, turnsPerSec)",
        ),
        CallSite(
            "app/src/main/java/io/legado/app/ui/map/globe/scene/GlobeScene.kt",
            28,
            "场景内 replay 字段装配",
        ),
        CallSite(
            "app/src/main/java/io/legado/app/ui/map/globe/GlobeController.kt",
            118,
            "控制器定位出口 seekTurn",
        ),
        CallSite(
            "app/src/main/java/io/legado/app/ui/map/sandbox/SandboxInteraction.kt",
            127,
            "沙盘金线拖动跳转回合 seek",
        ),
    )
}
