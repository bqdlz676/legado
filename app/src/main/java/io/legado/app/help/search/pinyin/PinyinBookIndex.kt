package io.legado.app.help.search.pinyin

/**
 * NAV-PINYIN-01 · 离线拼音书名 / 作者检索索引（纯 JVM，断网可用）。
 *
 * 规格 §6.1 NAV-PINYIN-01：断网仍可按拼音 / 书名 / 作者检索书架与已下载书籍；
 * 本地索引随包内置；`honglou` 命中《红楼梦》；索引缺失回落书名子串搜；索引损坏重建期间
 * 仅书名 / 作者子串搜。
 *
 * 口径：
 * - 拼音音节表为内置轻量兜底；宿主装配可注入更全的读音映射（既有 `char_pinyin.txt` /
 *   `ci_pinyin.bin` 字典读音层派生），注入表优先于内置兜底；
 * - 查询为拉丁字母 → 走拼音归一（书名 / 作者音节串包含）；查询含汉字 → 回落子串包含；
 * - 读音表缺字时保留原字，不猜音；拼音分支落空不崩，子串分支照常兜底。
 */
object PinyinBookIndex {

    /** 索引条目：书名 + 作者（与书架 Book 的 name / author 对应，不引数据实体类型）。 */
    data class BookEntry(
        val title: String,
        val author: String,
        val origin: String = "",
    )

    /** 内置兜底音节表：覆盖常见书名用字；缺字走原字保留，宿主可注入全量表补缺。 */
    private val BUILTIN_PINYIN: Map<Char, String> = mapOf(
        '红' to "hong", '楼' to "lou", '梦' to "meng", '贾' to "jia", '宝' to "bao",
        '林' to "lin", '黛' to "dai", '玉' to "yu", '薛' to "xue", '钗' to "chai",
        '秦' to "qin", '雪' to "xue", '山' to "shan", '水' to "shui", '西' to "xi",
        '游' to "you", '记' to "ji", '三' to "san", '国' to "guo", '演' to "yan",
        '义' to "yi", '武' to "wu", '宋' to "song", '江' to "jiang", '湖' to "hu",
        '岳' to "yue", '飞' to "fei", '狐' to "hu", '鬼' to "gui", '聊' to "liao",
        '斋' to "zhai", '笔' to "bi", '花' to "hua", '月' to "yue", '风' to "feng",
        '云' to "yun", '天' to "tian", '下' to "xia", '人' to "ren", '名' to "ming",
        '传' to "chuan", '厢' to "xiang", '看' to "kan", '剑' to "jian",
        '侠' to "xia", '情' to "qing", '缘' to "yuan", '春' to "chun", '秋' to "qiu",
        '史' to "shi", '诗' to "shi", '文' to "wen", '集' to "ji", '论' to "lun",
        '曹' to "cao", '芹' to "qin",
    )

    /** 单字读音：注入表优先 → 内置兜底；缺字返 null（调用方保留原字）。 */
    fun pinyinOf(char: Char, override: Map<Char, String>): String? =
        override[char] ?: BUILTIN_PINYIN[char]

    /** 文本 → 音节串（连写，无空格）；非汉字原样保留；缺音字保留原字。 */
    fun romanize(text: String, override: Map<Char, String> = emptyMap()): String {
        if (text.isBlank()) return ""
        val sb = StringBuilder(text.length)
        for (c in text) {
            when {
                c.isHanzi() -> sb.append(pinyinOf(c, override) ?: c)
                c.isLetterOrDigit() -> sb.append(c.lowercaseChar())
                else -> sb.append(c)
            }
        }
        return sb.toString()
    }

    /** 查询是否为纯拉丁 / 数字拼音串（无汉字）。 */
    fun isLatinQuery(query: String): Boolean =
        query.none { it.isHanzi() } && query.any { it.isLetterOrDigit() }

    /**
     * 单条命中判定。
     * @return 0 书名拼音命中 / 1 作者拼音命中 / 2 书名字串命中 / 3 作者子串命中；-1 未命中
     */
    fun score(entry: BookEntry, query: String, override: Map<Char, String> = emptyMap()): Int {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return 0
        val title = entry.title.trim()
        val author = entry.author.trim()

        if (isLatinQuery(q)) {
            val titlePy = romanize(title, override)
            val authorPy = romanize(author, override)
            when {
                titlePy.contains(q) -> return 0
                authorPy.contains(q) -> return 1
                // 索引损坏 / 缺音导致拼音落空：回落子串（汉字子串对拉丁查询天然不中，仅兜底不崩）
                else -> {
                    if (title.lowercase().contains(q)) return 2
                    if (author.lowercase().contains(q)) return 3
                    return -1
                }
            }
        }

        // 汉字查询：书名 / 作者子串包含（既有六字段口径的书名作者两字段）
        return when {
            title.lowercase().contains(q) -> 2
            author.lowercase().contains(q) -> 3
            else -> -1
        }
    }

    /**
     * 候选集匹配 + 排序（拼音优先于子串，书名优先于作者）+ 截断。
     * 候选为空 / 查询为空 → 空列表；缺音索引不抛异常。
     */
    fun search(
        entries: List<BookEntry>,
        query: String,
        limit: Int = 50,
        override: Map<Char, String> = emptyMap(),
    ): List<BookEntry> {
        if (entries.isEmpty() || query.isBlank()) return emptyList()
        val cap = if (limit > 0) limit else 50
        return entries.mapIndexed { index, e -> index to score(e, query, override) }
            .filter { it.second >= 0 }
            .sortedWith(compareBy({ it.second }, { it.first }))
            .take(cap)
            .map { (index, _) -> entries[index] }
    }

    private fun Char.isHanzi(): Boolean = this in '\u4e00'..'\u9fff'
}
