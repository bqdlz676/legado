package io.legado.app.core.importer.queue

import io.legado.app.core.importer.model.ImportSource

/**
 * 同名同大小判重器。
 *
 * 为什么判重要看大小：同名文件可能是不同版本——修订版、截断重导、重新保存，内容已经
 * 变化；若只看名字就挡掉，新版本永远进不来。只有「名字相同且字节大小相同」才认定是
 * 同一份；名字相同但大小有差，视为不同版本，放行。大小为 0（未知）时不据此误判。
 */
class Deduplicator {

    /** 本次会话已记忆的条目：(展示名, 字节大小)。 */
    private val memory = mutableListOf<Pair<String, Long>>()

    /**
     * [src] 是否重复：与上层账本 [known] 或本次记忆中任一条目同名同大小即判重；
     * 同名大小不同不算重复（不同版本）。
     */
    fun isDuplicate(src: ImportSource, known: List<Pair<String, Long>>): Boolean =
        matches(src.displayName, src.sizeBytes, known) || matches(src.displayName, src.sizeBytes, memory)

    /** 记入本次会话记忆，供后续条目比对。 */
    fun remember(src: ImportSource) {
        memory += src.displayName to src.sizeBytes
    }

    private fun matches(name: String, size: Long, entries: List<Pair<String, Long>>): Boolean =
        entries.any { (otherName, otherSize) ->
            // 0 表示大小未知：任一侧未知都不据此判重，避免两个未知大小同名条目 0==0 被误拦。
            otherName == name && size > 0 && otherSize > 0 && otherSize == size
        }
}
