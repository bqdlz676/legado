package io.legado.app.core.a2.packx2

/**
 * 一块资源的索引条目：[index] 块号，[offset] 在资源中的起始字节，[length] 块长度。
 * [clamped] 表示取块时块号越界，被收敛到最近一端；内核只记索引，不持有块体副本。
 */
data class Chunk(
    val index: Int,
    val offset: Long,
    val length: Int,
    val clamped: Boolean,
)

/**
 * 分包结果。[chunks] 为索引表；[emptyInput] 标记入资源为空（长度 ≤0），
 * 此时索引表恒为空，避免上层对空表取首块。
 */
data class PackingResult(
    val chunks: List<Chunk>,
    val emptyInput: Boolean,
)

/**
 * 资源分包器：按固定大小切块并生成索引表。
 * 为什么内核只给索引表：块体数据由装配端按偏移回取，内核不整份复制资源，
 * 大资源下内存占用与块数线性相关，而不是与资源体量绑定。
 */
object Chunker {

    /** 默认块大小：64 KiB。为什么取这个量级：太小则索引表过长，太大则单块校验与回退成本高。 */
    const val DEFAULT_CHUNK_SIZE: Int = 64 * 1024

    /**
     * 按 [totalLength] 切出索引表。[chunkSize] ≤0 时回退默认值；
     * 长度 ≤0 返空表并标 [PackingResult.emptyInput]，不伪造零长块。
     */
    fun split(totalLength: Long, chunkSize: Int = DEFAULT_CHUNK_SIZE): PackingResult {
        if (totalLength <= 0L) return PackingResult(emptyList(), true)
        val size = if (chunkSize <= 0) DEFAULT_CHUNK_SIZE else chunkSize
        val count = ((totalLength + size - 1) / size).toInt()
        val chunks = ArrayList<Chunk>(count)
        for (i in 0 until count) {
            val offset = i.toLong() * size
            val remaining = totalLength - offset
            val length = if (remaining >= size) size else remaining.toInt()
            chunks.add(Chunk(i, offset, length, false))
        }
        return PackingResult(chunks, false)
    }

    /**
     * 按块号取块。越界时收敛到首块或末块并标 [Chunk.clamped]，不返 null 抛错；
     * 空资源返 null，由上层按 emptyInput 分支处理。
     */
    fun at(result: PackingResult, index: Int): Chunk? {
        val chunks = result.chunks
        if (chunks.isEmpty()) return null
        if (index < 0) return chunks.first().copy(clamped = true)
        if (index >= chunks.size) return chunks.last().copy(clamped = true)
        return chunks[index]
    }
}
