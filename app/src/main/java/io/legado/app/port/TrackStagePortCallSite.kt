package io.legado.app.port

/**
 * [io.legado.app.core.port.TrackStagePort] 调用方改造点登记（FU-701）。
 *
 * 〔口径〕本件登记「哪些既有调用点将来把直连 AudioPlay 切章通道换成认
 * [TrackStagePort] 接口」；R3 约束：本单不改既有文件调用行，改造由后续接线单逐点落实。
 * 验收口径（R4）：改造后调用方目录 grep 不到实现类名（测试与 Adapter 自身除外）。
 *
 * 〔清单来源〕2026-12-05 基线 grep 命中 `skipTo(` / `prev()` / `next()` /
 * `adjustProgress(` `app/src/main/java/io/legado/app/model/AudioPlay.kt`；
 * 条目路径相对仓库根，行号为基线命中行。
 */
object TrackStagePortCallSite {

    /**
     * 一处待改造调用点。
     *
     * @param file 既有源文件相对仓库路径
     * @param line 基线命中行号
     * @param entry 入口 / 用途标识（对话标识，不做业务解释）
     */
    data class CallSite(val file: String, val line: Int, val entry: String)

    /** 既有切轨 / 进度调用点清单。 */
    val sites: List<CallSite> = listOf(
        CallSite(
            "app/src/main/java/io/legado/app/model/AudioPlay.kt",
            725,
            "跳章切轨入口 skipTo(index)",
        ),
        CallSite(
            "app/src/main/java/io/legado/app/model/AudioPlay.kt",
            745,
            "上一轨入口 prev()",
        ),
        CallSite(
            "app/src/main/java/io/legado/app/model/AudioPlay.kt",
            765,
            "下一轨入口 next()",
        ),
        CallSite(
            "app/src/main/java/io/legado/app/model/AudioPlay.kt",
            714,
            "轨内进度调整 adjustProgress(position)",
        ),
        CallSite(
            "app/src/main/java/io/legado/app/ui/book/audio/AudioPlayActivity.kt",
            107,
            "目录选择回跳 AudioPlay.skipTo",
        ),
    )
}
