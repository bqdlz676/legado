package io.legado.app.core.backup.plan

import io.legado.app.core.backup.model.BackupCategory
import io.legado.app.core.backup.model.BackupEntry
import io.legado.app.core.backup.model.BackupPlan
import io.legado.app.core.backup.model.categoryOf
import io.legado.app.core.backup.model.crc32

/**
 * 备份计划构造器：逐条收集条目，去重、归类、排序后产出 [BackupPlan]。
 *
 * 为什么用可变构造器而不是一次性传列表：收集过程中条目来源分散（书库、进度、书签、
 * 设置、源、封面），构造器只负责登记与整理，不碰落盘、不读字节内容；字节与校验值
 * 在登记时一次性算好，后续计划流转不再接触原始字节。
 */
class PlanBuilder {

    private val collected = mutableListOf<BackupEntry>()
    private val seenPaths = mutableSetOf<String>()

    /**
     * 登记一条条目。
     *
     * @param path 条目路径；重复路径保留先出现的那条，后到的同路径条目直接忽略。
     * @param sizeBytes 条目字节量，由调用方给出。
     * @param bytes 条目原始字节；为 null 表示当时未取到内容，校验值记 [UNCHECKED_CRC]
     *   （-1），恢复侧不得把它当作已校验完好条目放行。
     */
    fun add(path: String, sizeBytes: Long, bytes: ByteArray?) {
        if (path in seenPaths) return
        seenPaths += path
        val checksum = bytes?.let { crc32(it) } ?: UNCHECKED_CRC
        collected += BackupEntry(
            path = path,
            sizeBytes = sizeBytes,
            crc32 = checksum,
            category = categoryOf(path),
        )
    }

    /**
     * 产出计划：条目按路径字典序升序排列；[includeCovers] 为 false 时剔除全部封面类条目。
     *
     * @param includeCovers 是否保留封面条目。
     * @param compress 是否压缩，仅透传给计划，供体积估算使用。
     */
    fun build(includeCovers: Boolean, compress: Boolean): BackupPlan {
        val sorted = collected.sortedBy { it.path }
        val kept = if (includeCovers) {
            sorted
        } else {
            sorted.filterNot { it.category == BackupCategory.Covers }
        }
        return BackupPlan(entries = kept, includeCovers = includeCovers, compress = compress)
    }

    companion object {
        /** 未校验校验值标记：负数，与合法的 0..0xFFFFFFFF 校验值区间不相交。 */
        const val UNCHECKED_CRC: Long = -1L
    }
}
