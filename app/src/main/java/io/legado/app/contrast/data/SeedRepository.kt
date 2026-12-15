package io.legado.app.contrast.data

import android.content.Context

/**
 * 对照版数据入口：只读打包进 assets 的核心小数据（GL-018），全部 5 个文件、总计 < 300 KB。
 * 资产缺失走 runCatching 兜底返回 null，由界面走错误态（GL-039 不 throw）。
 */
class SeedRepository(context: Context) {

    private val assets = context.assets

    val books: List<Book> = listOf(
        Book("zuozhuan", "春秋左传·选", "左丘明", "春秋", "books/zuozhuan.txt", "隐公元年 · 郑伯克段于鄢 ／ 僖公三十年 · 烛之武退秦师"),
        Book("lunyu", "论语·选", "孔门弟子", "春秋", "books/lunyu.txt", "学而第一"),
    )

    val terms: List<String> = Disambiguator.COMPOUND_TERMS + Disambiguator.SINGLE_TERMS

    private val dictionaryCache: Map<String, DictEntry> by lazy {
        load("lexicon/char_dict.tsv") { SeedParsers.parseCharDict(it) } ?: emptyMap()
    }
    private val statesCache: List<StateEntity> by lazy {
        load("lexicon/states.tsv") { SeedParsers.parseStates(it) } ?: emptyList()
    }
    private val erasCache: List<EraEntry> by lazy {
        load("chronology/lu_chronology.tsv") { SeedParsers.parseEras(it) } ?: emptyList()
    }

    fun dict(ch: String): DictEntry? = dictionaryCache[ch]

    fun states(): List<StateEntity> = statesCache

    fun eras(): List<EraEntry> = erasCache

    /** 返回 null 表示资源缺失（由界面走错误态 + 兜底提示，不崩溃）。 */
    fun bookText(book: Book): String? = runCatching {
        assets.open(book.asset).bufferedReader(Charsets.UTF_8).use { it.readText() }
    }.getOrNull()

    private fun <T> load(path: String, parse: (String) -> T): T? = runCatching {
        assets.open(path).bufferedReader(Charsets.UTF_8).use { parse(it.readText()) }
    }.getOrNull()
}