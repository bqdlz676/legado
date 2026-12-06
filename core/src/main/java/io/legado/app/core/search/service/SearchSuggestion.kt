package io.legado.app.core.search.service

import io.legado.app.core.search.index.Tokenizer

/**
 * 前缀建议：按输入前缀从词典里挑候选词，纯函数、确定性。
 *
 * 〔排序口径〕按归一化后的字典序升序，不绑词频——建议层只负责「补全可能的词形」，
 * 热门词加权归检索打分层，两件事不混。同形去重；[limit] 夹在 1..20，防止调用方误传
 * 0 / 负数 / 超大数把建议列表撑爆。
 *
 * 〔归一化〕前缀与词典词都过 [Tokenizer.normalize]，保证全半角、大小写不同写法也能
 * 对上同一候选。
 */
fun suggest(prefix: String, vocabulary: Collection<String>, limit: Int = 8): List<String> {
    val effectiveLimit = limit.coerceIn(1, 20)
    val normalizedPrefix = Tokenizer.normalize(prefix)
    return vocabulary.asSequence()
        .map { Tokenizer.normalize(it) }
        .filter { it.startsWith(normalizedPrefix) }
        .distinct()
        .sorted()
        .take(effectiveLimit)
        .toList()
}
