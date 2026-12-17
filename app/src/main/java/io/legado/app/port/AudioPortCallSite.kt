package io.legado.app.port

/**
 * [io.legado.app.core.port.AudioPort] 待改造调用点登记册（FU-703）。
 *
 * 口径（R3）：本件只登记「当前直调平台播放器实例、日后应改走端口」的位置，本轮不迁移
 * 任何既有文件；`before` 为现状写法，`after` 为目标端口写法。登记条目均来自仓内真实
 * grep 命中行，不虚构文件或行号。
 */
object AudioPortCallSite {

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
            line = 146,
            before = "ExoPlayerHelper.createHttpExoPlayer(this)",
            after = "// 播放器实例改由 audioPort 持有，调用方只认 AudioPort 接口",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/service/AudioPlayService.kt",
            line = 460,
            before = "exoPlayer.setPlaybackSpeed(playSpeed)",
            after = "// 倍率改走 audioPort.play(id, vol, speed)，speed 为倍率口径",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/service/AudioPlayService.kt",
            line = 335,
            before = "exoPlayer.playWhenReady = false",
            after = "// 停止改走 audioPort.stop(id)，状态由 audioPort.state(id) 查询",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/model/AudioPlay.kt",
            line = 692,
            before = "fun setSpeed(speed: Float) {",
            after = "// 倍率档位与单位由 AudioPort 契约钉死（1f = 原速），调用方不再各调播放器",
        ),
    )
}
