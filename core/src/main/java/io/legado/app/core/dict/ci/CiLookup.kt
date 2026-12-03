package io.legado.app.core.dict.ci

import io.legado.app.core.data.source.DegradationLog

/**
 * 前缀查询结果：[words] 命中词快照；[degraded] 为 true 表示本次未走前缀表、
 * 退化为全表有序扫描（前缀表缺失，或表在场但无对应首字桶）。
 */
data class PrefixHits(val words: List<String>, val degraded: Boolean)

/**
 * 词条查询门面：在 [CiStore] 之上暴露精确查与前缀查的只读入口。
 *
 * 契约：未收录词一律返 null / 空表，不编造；查询返回快照副本，上层改不动存储内部表。
 * 本门面不代理字级查询（归 `core.dict.char`），也不做繁简 / 异体归正（归 normalize 层）。
 */
class CiLookup private constructor(private val store: CiStore) {

    /** 精确查词条；未收录返 null。 */
    fun exact(word: String): CiEntry? = store.entryOf(word)

    /**
     * 前缀查词：优先走 `ci_prefix` 首字桶取候选再按前缀过滤；前缀表缺失、
     * 或表在场但无对应首字桶时，退化为按 LDIC 键序全表扫描，结果标 [PrefixHits.degraded]。
     *
     * [limit] 截断条数，≤0 返空表；空前缀返空表（不把全表当前缀命中）。
     */
    fun prefix(prefix: String, limit: Int = Int.MAX_VALUE): PrefixHits {
        if (prefix.isEmpty() || limit <= 0) {
            return PrefixHits(emptyList(), !store.prefixTablePresent)
        }
        if (store.prefixTablePresent) {
            val bucket = store.prefixBucket(prefix.first().toString())
            if (bucket.isNotEmpty()) {
                val hits = bucket.filter { it.startsWith(prefix) }.take(limit)
                return PrefixHits(hits, false)
            }
        }
        val scan = store.all()
            .filter { it.word.startsWith(prefix) }
            .take(limit)
            .map { it.word }
        return PrefixHits(scan, true)
    }

    companion object {
        /** 便捷装载：存储构造收进门面；参数口径同 [CiStore.build]。 */
        fun parse(
            load: (String) -> ByteArray?,
            log: DegradationLog? = null,
        ): CiLookup = CiLookup(CiStore.build(load, log))

        /** 装配 / 测试侧由既有存储快照挂门面；不复制条目，只持只读引用。 */
        fun from(store: CiStore): CiLookup = CiLookup(store)
    }
}
