package io.legado.app.core.dict.ci

/**
 * 词库对账统计：词条数、有拼音数、有释义数、前缀表首字桶数。
 *
 * 口径：有拼音 = 词级拼音非空；有释义 = 释义非空（空串与空白不计）；
 * 前缀表条目数 = 前缀文件入账的首字桶数（不是桶内候选词总数）。统计只读快照，不回写存储。
 */
data class CiStats(
    val totalEntries: Int,
    val pinyinEntries: Int,
    val glossEntries: Int,
    val prefixEntries: Int,
) {

    companion object {

        /** 由存储快照汇总；缺表按 0 计，不抛。 */
        fun from(store: CiStore): CiStats {
            var pinyin = 0
            var gloss = 0
            store.all().forEach { entry ->
                if (!entry.pinyin.isNullOrBlank()) pinyin++
                if (!entry.gloss.isNullOrBlank()) gloss++
            }
            return CiStats(
                totalEntries = store.size(),
                pinyinEntries = pinyin,
                glossEntries = gloss,
                prefixEntries = store.prefixBucketCount(),
            )
        }
    }
    }
}
