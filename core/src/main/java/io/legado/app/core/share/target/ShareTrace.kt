package io.legado.app.core.share.target

import kotlin.text.Charsets.UTF_8

/**
 * 导出留痕：目标、字节数估算、耗时毫秒；不可变纯数据。
 *
 * 为什么归 core：字节估算与耗时折算是纯函数，不碰埋点上报 / 存储 / UI；本件不读
 * 系统钟（起止毫秒由入参注入）、不读全局状态，不 import `android.*` 与
 * `io.legado.app.ui.*`（纯度闸机械判红）。埋点上报、历史轨迹持久化归接线层。
 *
 * 〔口径冻结〕
 * - 字节估算按 UTF-8 编码长度计（中文 3 字节 / 字），与落盘 / 传输口径一致；
 *   估算值不含图片二进制，图片体积由图片通道另算。
 * - 耗时 = `endMs - startMs`；起止倒挂时夹到 0，不返负耗时。
 * - 时间戳全部由入参注入，本件不调用任何系统时钟；重复调用同一入参结果逐字段一致。
 *
 * @param target 导出目标。
 * @param bytesEstimate 内容字节数估算（UTF-8）。
 * @param elapsedMs 导出耗时（毫秒，非负）。
 */
data class ShareTrace(
    val target: ShareTarget,
    val bytesEstimate: Int,
    val elapsedMs: Long,
) {

    companion object {

        /**
         * 估算文字列 UTF-8 字节数；空串为 0。
         */
        fun estimateBytes(text: String): Int = text.toByteArray(UTF_8).size

        /**
         * 由起止毫秒与内容文字列留痕；起止倒挂耗时夹到 0。
         *
         * @param target 导出目标。
         * @param text 待导出文字列；字节数按它估算。
         * @param startMs 起始毫秒（接线层注入）。
         * @param endMs 结束毫秒（接线层注入）。
         */
        fun record(target: ShareTarget, text: String, startMs: Long, endMs: Long): ShareTrace =
            ShareTrace(
                target = target,
                bytesEstimate = estimateBytes(text),
                elapsedMs = (endMs - startMs).coerceAtLeast(0),
            )
    }
}
