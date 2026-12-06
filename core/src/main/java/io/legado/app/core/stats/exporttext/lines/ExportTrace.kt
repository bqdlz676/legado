package io.legado.app.core.stats.exporttext.lines

/**
 * 一次导出留痕：行数、字节估算、是否截断。
 *
 * 为什么带字节估算——接线层写文件前可据此判断是否需要分流；
 * 估算按 UTF-8 口径：ASCII 1 字节，其余 BMP 字符 3 字节。
 * 本件不读系统钟、不读 IO、不取随机数。
 *
 * @param rowCount 导出行数（末行带换行时行数等于换行符数）。
 * @param byteEstimate 估算字节数。
 * @param truncated 是否发生过截断。
 */
data class ExportTrace(
    val rowCount: Int,
    val byteEstimate: Int,
    val truncated: Boolean,
) {
    companion object {

        /** UTF-8 单字符估算字节：小于 128 记 1，其余记 3。 */
        private fun bytesOf(ch: Char): Int = if (ch.code < 128) 1 else 3

        /** 估算文本 UTF-8 字节数。 */
        fun estimateBytes(text: String): Int {
            var b = 0
            for (ch in text) b += bytesOf(ch)
            return b
        }

        /**
         * 由成品文本留痕。
         * @param text 导出成品文本（行尾带 `\n`）。
         * @param truncated 是否截断。
         */
        fun of(text: String, truncated: Boolean): ExportTrace {
            val rows = if (text.isEmpty()) 0 else text.count { it == '\n' }
            return ExportTrace(
                rowCount = rows,
                byteEstimate = estimateBytes(text),
                truncated = truncated,
            )
        }
    }
}
