package io.legado.app.core.text.layout.importer

import kotlin.math.minOf

/**
 * 导入分块：块序号与半开字节区间 [startByte, endByte)。
 *
 * 为什么区间半开：与分页、切片层的游标口径一致，空块即两端相等，相邻块之间
 * 不重叠、不留缝。
 */
data class Chunk(
    val index: Int,
    val startByte: Long,
    val endByte: Long,
    val tags: Set<Tag> = emptySet(),
) {
    /** 块字节数；非法区间记 0，避免负长度污染平均块大小等统计。 */
    val size: Long get() = if (endByte >= startByte) endByte - startByte else 0L

    /** 非法区间不进进度与解析队列，由调用方跳过。 */
    val isValid: Boolean get() = Tag.INVALID !in tags

    /** 空块保留在清单里，但不参与进度计数。 */
    val isEmptyChunk: Boolean get() = Tag.EMPTY_CHUNK in tags

    enum class Tag { INVALID, EMPTY_CHUNK, RESPLIT }

    companion object {
        /** 单次可注入内存上限：默认 4 MiB；一次读入超大块会把低端机堆内存打爆。 */
        const val DEFAULT_MAX_CHUNK_BYTES: Long = 4L * 1024 * 1024

        /**
         * 规划一块：
         * - startByte <0 或 endByte < startByte：标 [Tag.INVALID]，跳过；
         * - endByte == startByte：标 [Tag.EMPTY_CHUNK]，保留但不计进度；
         * - 长度超上限：按上限拆成多块，各块标 [Tag.RESPLIT]，末块收尾。
         */
        fun plan(
            index: Int,
            startByte: Long,
            endByte: Long,
            maxChunkBytes: Long = DEFAULT_MAX_CHUNK_BYTES,
        ): List<Chunk> {
            if (startByte < 0 || endByte < startByte) {
                return listOf(Chunk(index, startByte, endByte, setOf(Tag.INVALID)))
            }
            if (endByte == startByte) {
                return listOf(Chunk(index, startByte, endByte, setOf(Tag.EMPTY_CHUNK)))
            }
            val length = endByte - startByte
            if (length <= maxChunkBytes) {
                return listOf(Chunk(index, startByte, endByte, emptySet()))
            }
            val pieces = mutableListOf<Chunk>()
            var cursor = startByte
            while (cursor < endByte) {
                val next = minOf(cursor + maxChunkBytes, endByte)
                pieces.add(Chunk(index, cursor, next, setOf(Tag.RESPLIT)))
                cursor = next
            }
            return pieces
        }
    }
}
