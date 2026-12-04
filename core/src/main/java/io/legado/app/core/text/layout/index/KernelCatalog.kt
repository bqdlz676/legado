package io.legado.app.core.text.layout.index

/**
 * 排版内核元数据登记表。
 *
 * 为什么按包名去重：同一包被重复投递元数据时，首次声明的用途与依赖关系为准；
 * 重复件不覆盖留存条目，只留痕进 [duplicatedCount]，供上层察觉「同一包声明了两遍」。
 * 表本身只做登记与排序，不判合法性——合法性归 [CatalogCheck]，口径分离避免两处漂移。
 */
class KernelCatalog {

    private val entries = LinkedHashMap<String, KernelMeta>()

    /** 重复登记发生次数（同一包名的第二、三…次投递）。 */
    var duplicatedCount: Int = 0
        private set

    /**
     * 登记一条内核元数据。
     *
     * @return 首次登记返回留存条目；重复登记返回首次条目的副本，[KernelMeta.duplicated] 为 true。
     */
    fun register(meta: KernelMeta): KernelMeta {
        val existing = entries[meta.pkg]
        if (existing != null) {
            duplicatedCount += 1
            return existing.copy(duplicated = true)
        }
        entries[meta.pkg] = meta
        return meta
    }

    /** 全部留存条目，按包名字典序稳定排序；空表返回空列表。 */
    fun all(): List<KernelMeta> = entries.values.sortedBy { it.pkg }

    /** 按包名回查；未登记返回 null。 */
    fun byPkg(name: String): KernelMeta? = entries[name]

    /** 留存条目数（不含重复投递件）。 */
    fun size(): Int = entries.size
}
