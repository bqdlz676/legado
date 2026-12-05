package io.legado.app.port

/**
 * [io.legado.app.core.port.DuckWindowPort] 待改造调用点登记册（FU-702）。
 *
 * 口径（R3）：本件只登记「当前在焦点回调里直判 ducking、日后应改走端口时间窗」的位置，
 * 本轮不迁移任何既有文件；`before` 为现状写法，`after` 为目标端口写法。
 * 登记条目均来自仓内真实 grep 命中行，不虚构文件或行号。
 */
object DuckWindowPortCallSite {

    /** 一条待改造点：[file] 相对路径，[line] 现状行号，[before] 现状写法，[after] 目标写法。 */
    data class Entry(
        val file: String,
        val line: Int,
        val before: String,
        val after: String,
    )

    /** 全部待改造点；新增点追加到表尾，不删除历史登记。 */
    val entries: List<Entry> = listOf(
        Entry(
            file = "app/src/main/java/io/legado/app/service/AudioPlayService.kt",
            line = 865,
            before = "AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {",
            after = "// ducking 降压时间窗改走 duckWindowPort.duckWindow(atMs, ms)，阶段窗冲突时音频优先",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/service/BaseReadAloudService.kt",
            line = 985,
            before = "AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {",
            after = "// 朗读通道 ducking 窗改走 duckWindowPort.duckWindow(atMs, ms)，不反写 FU-701 阶段判定",
        ),
    )
}
