package io.legado.app.core.settingsdeepen.migrate

/**
 * 旧 → 新键映射条目：旧版本键名对应当前版本键名（纯 JVM 不可变）。
 *
 * 为什么新旧键都禁空白且不许相等：空白键无法回源；相等等于没迁移，留在表里只会让
 * 回填与冲突两套逻辑白跑一趟。构造期拦掉，坏清单流不到快照层。
 *
 * @param oldKey 旧版本全限定键名。
 * @param newKey 当前版本全限定键名。
 */
data class MigrationEntry(
    val oldKey: String,
    val newKey: String,
) {
    init {
        require(oldKey.isNotBlank()) { "MigrationEntry.oldKey 禁空白: [$oldKey]" }
        require(newKey.isNotBlank()) { "MigrationEntry.newKey 禁空白: [$newKey]" }
        require(oldKey != newKey) { "旧新键不得相同: $oldKey" }
    }
}

/**
 * 迁移映射表：旧键 → 新键的只读索引（纯 JVM 不可变）。
 *
 * 为什么重复旧键构造期拒绝：一个旧键只能有一个归属新键；两条映射抢同一旧键时，回填取哪条
 * 都靠猜，不如在建表时暴露清单错误。表内条目顺序保留，回查映射按声明顺序列出。
 *
 * @param entries 映射条目清单；同一 [MigrationEntry.oldKey] 不得重复。
 */
data class MigrationMap(val entries: List<MigrationEntry>) {
    private val byOld: Map<String, String>

    init {
        val seen = mutableSetOf<String>()
        entries.forEach { entry ->
            require(seen.add(entry.oldKey)) { "迁移映射旧键重复: ${entry.oldKey}" }
        }
        byOld = entries.associate { it.oldKey to it.newKey }
    }

    /** 旧键查新键；未收录返回 null，不抛异常、不捏造键名。 */
    fun newKeyOf(oldKey: String): String? = byOld[oldKey]

    /** 表内条目数量。 */
    fun size(): Int = entries.size

    companion object {
        /** 空映射表：无旧键可迁；回填与冲突结论均为空。 */
        val Empty: MigrationMap = MigrationMap(emptyList())
    }
}
