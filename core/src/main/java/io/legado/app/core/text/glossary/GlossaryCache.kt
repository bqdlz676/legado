package io.legado.app.core.text.glossary

/**
 * 按类别签名缓存已装配的 [GlossaryCatalog.GlossaryBundle]，固定容量 LRU。
 *
 * 为什么需要：装配要流式过台账并建 Trie，翻页链路不能每次扫描都重建；同一类组合（如
 * 只读典故 + 人物）复用同一索引。签名即类别集合本身，空集代表全量。
 *
 * 〔并发口径〕不引锁库：两张表都是不可变快照，更新时整体构造新 Map / 新顺序表后用
 * [Volatile] 字段整体替换；读侧看到的要么是旧快照要么是新快照，不会读到半截容器。
 * 同签名并发未命中时各装配一份（幂等，最坏多建一次索引），不做互斥序列化。
 */
class GlossaryCache(private val capacity: Int = DEFAULT_CAPACITY) {

    @Volatile
    private var bundles: Map<Set<GlossaryKind>, GlossaryCatalog.GlossaryBundle> = emptyMap()

    @Volatile
    private var accessOrder: List<Set<GlossaryKind>> = emptyList()

    /**
     * 取签名对应索引；未命中时调 [loader] 装配并回写。命中返回缓存实例，不重建。
     */
    fun getOrLoad(signature: Set<GlossaryKind>, loader: () -> GlossaryCatalog.GlossaryBundle): GlossaryCatalog.GlossaryBundle {
        val key = signature.toSet()
        bundles[key]?.let { cached ->
            touch(key)
            return cached
        }
        val bundle = loader()
        put(key, bundle)
        return bundle
    }

    /** 清空全部缓存；下次取用重新装配。 */
    fun invalidate() {
        bundles = emptyMap()
        accessOrder = emptyList()
    }

    /** 命中后把签名挪到最近使用端；顺序表整体替换。 */
    private fun touch(key: Set<GlossaryKind>) {
        val nextOrder = mutableListOf<Set<GlossaryKind>>()
        for (signature in accessOrder) {
            if (signature != key) nextOrder += signature
        }
        nextOrder += key
        accessOrder = nextOrder
    }

    /** 写入并按容量淘汰最久未用签名；Map 与顺序表在同一次替换里收敛。 */
    private fun put(key: Set<GlossaryKind>, bundle: GlossaryCatalog.GlossaryBundle) {
        val nextMap = mutableMapOf<Set<GlossaryKind>, GlossaryCatalog.GlossaryBundle>()
        nextMap.putAll(bundles)
        nextMap[key] = bundle
        val nextOrder = mutableListOf<Set<GlossaryKind>>()
        for (signature in accessOrder) {
            if (signature != key) nextOrder += signature
        }
        nextOrder += key
        while (nextMap.size > capacity) {
            val victim = nextOrder.first()
            nextMap.remove(victim)
            nextOrder = nextOrder.drop(1).toMutableList()
        }
        bundles = nextMap
        accessOrder = nextOrder
    }

    companion object {
        /** 默认缓存槽位：全量 + 典故人物 + 人物地名 + 名物度量四档常用组合。 */
        const val DEFAULT_CAPACITY: Int = 4
    }
}
