package io.legado.app.port

/**
 * [io.legado.app.core.port.SfxPort] 待改造调用点登记册（FU-705）。
 *
 * 口径（R3）：本件只登记「当前直连既有音效池、日后应改走端口触发面」的位置，本轮不迁移
 * 任何既有文件；`before` 为现状写法，`after` 为目标端口写法。登记条目均来自仓内真实
 * grep 命中行，不虚构文件或行号。
 */
object SfxPortCallSite {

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
            file = "app/src/main/java/io/legado/app/audio/InkSoundPool.kt",
            line = 115,
            before = "fun play(name: String) {",
            after = "// UI 触发点改走 sfxPort.trigger(SfxId.X)，枚举标识替代裸字符串键",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/audio/InkSoundPool.kt",
            line = 133,
            before = "p.playSound(id, 1f, 1)",
            after = "// 底层播放归既有池；端口面只传 SfxId，不暴露 soundId 句柄",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/audio/SfxAssetRegistry.kt",
            line = 20,
            before = "assetKey = SfxAssetKeys.SFX_TAP_BUTTON,",
            after = "// 枚举键值与本表逐字对齐；新增音效条目须先改 SfxId 封闭枚举",
        ),
    )
}
