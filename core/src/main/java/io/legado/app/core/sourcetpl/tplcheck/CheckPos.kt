package io.legado.app.core.sourcetpl.tplcheck

/**
 * 原文位置坐标：全局下标 + 行号 + 列号（纯数据，不可变）。
 *
 * 〔为什么同时存下标与行列〕下标供程序切片取原文，行列供人在编辑器里定位；
 * 两者由同一原文一次性算出，避免上层重复扫串。
 *
 * @param index 原文全局下标，从 0 起
 * @param line 行号，从 1 起
 * @param col 列号，从 1 起
 */
data class CheckPos(
    val index: Int,
    val line: Int,
    val col: Int,
) {
    companion object {
        /**
         * 由原文与下标算行列号。
         * 〔口径〕换行只认 `\n`；`\r` 不计入换行，兼容 Windows 风格行尾时列号不回退。
         * 下标越界时钳到串尾，不抛异常。
         */
        fun at(raw: String, index: Int): CheckPos {
            val safeIndex = index.coerceIn(0, raw.length)
            var line = 1
            var lastBreak = -1
            for (i in 0 until safeIndex) {
                if (raw[i] == '\n') {
                    line += 1
                    lastBreak = i
                }
            }
            val col = safeIndex - lastBreak
            return CheckPos(index = safeIndex, line = line, col = col)
        }
    }
}
