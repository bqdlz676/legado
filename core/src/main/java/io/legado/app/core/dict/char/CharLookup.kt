package io.legado.app.core.dict.char

import io.legado.app.core.data.source.DegradationLog

/**
 * 字书查询门面：在 [CharDictIndex] 之上暴露音 / 形 / 异体的只读查询。
 *
 * 契约：未收录字一律返 null / 空表，不编造；每次未命中查询累计进 [misses]，
 * 供上层统计阅读文本里有多少字字书未覆盖。查询返回快照副本，上层改不动索引内部表。
 *
 * 说文与用例分别由 [ShuowenIndex] / [UsageIndex] 直接查询，本门面不代理，
 * 避免字级字典与古注层在装配期互相持表。
 */
class CharLookup(private val dict: CharDictIndex) {
    private var misses = 0

    @Synchronized
    private fun markMiss() {
        misses++
    }

    /** 查单字条目；未收录返 null。 */
    fun of(ch: String): CharEntry? {
        val entry = dict.of(ch)
        if (entry == null) markMiss()
        return entry
    }

    /** 某字读音列表；未收录返空表。 */
    fun pinyinOf(ch: String): List<String> = of(ch)?.pinyin.orEmpty()

    /** 某字关联字形；未收录返空表。 */
    fun variantsOf(ch: String): List<String> = of(ch)?.variants.orEmpty()

    /** 某字部首；本批源表无独立部首列，当前恒为 null，留待说文层回填。 */
    fun radicalOf(ch: String): String? = of(ch)?.radical

    /** 累计未命中查询次数；上层据此评估字书覆盖率缺口。 */
    @Synchronized
    fun misses(): Int = misses

    companion object {
        /** 便捷装载：索引构造收进门面；参数口径同 [CharDictIndex.build]。 */
        fun parse(
            load: (String) -> Sequence<String>?,
            log: DegradationLog? = null,
        ): CharLookup = CharLookup(CharDictIndex.build(load, log))
    }
}
