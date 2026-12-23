package io.legado.app.core.a2.lexicon2

/**
 * 词库双序视图与范围过滤；纯函数，不持有索引状态。
 *
 * 为什么排序单列一件：倒排归并是写入期职责，双序遍历是读取期职责；分开后索引件
 * 不必为每种排序维护一份副本，视图随取随排，避免写入与排序两条状态线漂移。
 */
object LexiconOrder {

    /** 音序排序：先按音序键，同票按字头。 */
    fun byPinyin(entries: List<LexiconEntry>): List<LexiconEntry> =
        entries.sortedWith(compareBy({ it.pinyin }, { it.head }))

    /** 笔画排序：先按笔画数，同票按字头。 */
    fun byStrokes(entries: List<LexiconEntry>): List<LexiconEntry> =
        entries.sortedWith(compareBy({ it.strokes }, { it.head }))

    /** 字头排序：同字头保持表内顺序，供目录类视图稳定罗列。 */
    fun byHead(entries: List<LexiconEntry>): List<LexiconEntry> =
        entries.sortedBy { it.head }

    /** 笔画落在 [min]..[max] 闭区间内的词条；区间越界返回空列表。 */
    fun strokeRange(entries: List<LexiconEntry>, min: Int, max: Int): List<LexiconEntry> =
        entries.filter { it.strokes in min..max }

    /** 音序以给定前缀开头的词条；前缀为空返回空列表。 */
    fun pinyinPrefix(entries: List<LexiconEntry>, prefix: String): List<LexiconEntry> =
        if (prefix.isEmpty()) emptyList() else entries.filter { it.pinyin.startsWith(prefix) }

    /** 按字头分组：字头到其下词条列表，组内保持表内顺序。 */
    fun groupByHead(entries: List<LexiconEntry>): Map<String, List<LexiconEntry>> =
        entries.groupBy { it.head }

    /** 取某字头下的词条；字头不存在返回空列表。 */
    fun wordsFor(entries: List<LexiconEntry>, head: String): List<LexiconEntry> =
        entries.filter { it.head == head }

    /** 全部归字条（variantOf 非空），供异体字专项视图取用。 */
    fun variantEntries(entries: List<LexiconEntry>): List<LexiconEntry> =
        entries.filter { it.variantOf != null }

    /** 去重后的字头列表，按音序键排列；空表返回空列表。 */
    fun distinctHeads(entries: List<LexiconEntry>): List<String> =
        entries.map { it.head }.distinct().sorted()

    /** 按音序键分组：同音序聚到一组，组内保持表内顺序。 */
    fun groupByPinyin(entries: List<LexiconEntry>): Map<String, List<LexiconEntry>> =
        entries.groupBy { it.pinyin }

    /** 按笔画数分组：同笔画聚到一组，供笔画目录分层罗列。 */
    fun strokeBuckets(entries: List<LexiconEntry>): Map<Int, List<LexiconEntry>> =
        entries.groupBy { it.strokes }

    /** 正体字头列表（不带归一字段），去重后按字头排列。 */
    fun canonicalHeads(entries: List<LexiconEntry>): List<String> =
        entries.filter { it.variantOf == null }.map { it.head }.distinct().sorted()

    /** 词条条数；空表返回 0，不抛空指针。 */
    fun count(entries: List<LexiconEntry>): Int = entries.size

    /** 最大笔画数；空表返回 0，避免排序目录取极值时除零。 */
    fun maxStrokes(entries: List<LexiconEntry>): Int =
        if (entries.isEmpty()) 0 else entries.maxOf { it.strokes }

    /** 最小笔画数；空表返回 0，避免排序目录取极值时除零。 */
    fun minStrokes(entries: List<LexiconEntry>): Int =
        if (entries.isEmpty()) 0 else entries.minOf { it.strokes }

    /** 笔画不超过 [max] 的词条字头，去重后按字头排列。 */
    fun headsUnderStroke(entries: List<LexiconEntry>, max: Int): List<String> =
        entries.filter { it.strokes <= max }.map { it.head }.distinct().sorted()

    /** 按笔画分组字头：笔画到其下字头列表，组内去重并按字头排列。 */
    fun headsByStroke(entries: List<LexiconEntry>): Map<Int, List<String>> =
        entries.groupBy { it.strokes }
            .mapValues { (_, list) -> list.map { it.head }.distinct().sorted() }

    /** 取指定音序前缀下的词条字头；前缀为空返回空列表。 */
    fun headsByPinyinPrefix(entries: List<LexiconEntry>, prefix: String): List<String> =
        pinyinPrefix(entries, prefix).map { it.head }.distinct().sorted()
}
