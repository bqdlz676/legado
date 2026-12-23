package io.legado.app.core.backup.verify.index

/**
 * 索引排序：稳定排序；时间倒序为主，同名按书 id 兜底。
 *
 * 为什么显式比较器而不依赖哈希遍历序：输出顺序必须确定，同输入同输出；Kotlin
 * [sortedWith] 对比较键全等的条目保留原顺序（稳定），登记顺序即兜底次序。
 * 比较链：产生时刻倒序 → 书名升序 → 书 id 升序 → 分卷号升序 → 体积升序，
 * 全部键全等才视为并列。
 */
object IndexSort {

    /** 稳定排序：时间倒序，同名按 id 兜底。 */
    fun byTimeDescending(entries: List<BackupEntry>): List<BackupEntry> =
        entries.sortedWith(
            compareByDescending<BackupEntry> { it.createdAtMs }
                .thenBy { it.title }
                .thenBy { it.bookId }
                .thenBy { it.volumeIndex }
                .thenBy { it.sizeBytes },
        )
}
