package io.legado.app.core.lexicon.ref

import io.legado.app.core.data.source.DegradationLog

/**
 * 典章 / 类书条目索引：吃两张 `entries.tsv` 的行序列（装载由装配层注入，core 不碰文件系统），
 * 建两条只读倒排表：`域 → 分类 → 条目` 与 `域 → 书 → 条目`，另存全量条目供检索 / 统计。
 *
 * 为什么行序列入参：core 零平台依赖、可纯 JVM 单测；装配层负责读盘解码，把 `relPath`
 * 对应的行序列交进来，本件只做确定性解析与分组。reader 返 null 表示缺件 / 不可读，
 * 本件该域落空表兜底并记 [DegradationLog]，另一域照常入账，不抛、不静默丢行。
 *
 * 两表列序（均 6 列，以表头行 / `#` 注释行为准）：
 *  - 典章 `book division subject title line head`：division 门类、subject 细目；
 *  - 类书 `book volume section title line head`：section 部类、volume 卷次。
 *
 * 坏行口径：列数 ≠ 6、书名空、小题空、行号非整数或非正 → 进 [skipped] 计数，不进索引；
 * 表头行（`#` 起头或首列 `book`）跳过不计；同 `域:书:行:题` 重复登记只保留首条。
 */
class RefIndex private constructor(
    private val all: Map<RefDomain, List<RefEntry>>,
    private val byCategory: Map<RefDomain, Map<String, List<RefEntry>>>,
    private val byBook: Map<RefDomain, Map<String, List<RefEntry>>>,
    /** 解析跳过的畸形行数；上层据此发现数据退化，本件不静默丢行。 */
    val skipped: Int,
    /** 缺失 / 不可读的表 relPath 清单；空表兜底已在构建期完成。 */
    val degraded: List<String>,
) {
    /** 某域全量条目，按首现序；未入账域返空表（不返 null）。 */
    fun entries(domain: RefDomain): List<RefEntry> = all[domain].orEmpty()

    /** 某域在册书名，按首现序。 */
    fun books(domain: RefDomain): List<String> = byBook[domain].orEmpty().keys.toList()

    /** 某域在册分类，按首现序；分类空条目不进分类桶。 */
    fun categories(domain: RefDomain): List<String> =
        byCategory[domain].orEmpty().keys.toList()

    /** 分类桶条目；未入账分类返空表。 */
    fun byCategory(domain: RefDomain, category: String): List<RefEntry> =
        byCategory[domain]?.get(category).orEmpty()

    /** 某书条目；未入账书返空表。 */
    fun byBook(domain: RefDomain, book: String): List<RefEntry> =
        byBook[domain]?.get(book).orEmpty()

    /** 锚定位：某书某行的全部条目；行号为 1-based 物理行号，未命中返空表。 */
    fun at(domain: RefDomain, book: String, line: Int): List<RefEntry> =
        byBook(domain, book).filter { it.line == line }

    /** 某域入账条目数，供对账与统计。 */
    fun entryCount(domain: RefDomain): Int = all[domain].orEmpty().size

    companion object {
        /** 典章条目表 relPath：缺表降级留痕按此回查。 */
        const val DIANZHANG_PATH = "lexicon/dianzhang/entries.tsv"

        /** 类书条目表 relPath。 */
        const val LEISHU_PATH = "lexicon/leishu/entries.tsv"

        /** 两表统一列数。 */
        private const val COLUMNS = 6

        /**
         * 装配：reader 按 relPath 给行序列；返 null 即缺件。[log] 可选，注入后缺表写入环形缓冲。
         * 行序列为空（emptySequence）视为在场空表，不记降级；只有 null 才走兜底留痕。
         */
        fun build(
            reader: (String) -> Sequence<String>?,
            log: DegradationLog? = null,
        ): RefIndex {
            val all = LinkedHashMap<RefDomain, MutableList<RefEntry>>()
            val byCategory = LinkedHashMap<RefDomain, MutableMap<String, MutableList<RefEntry>>>()
            val byBook = LinkedHashMap<RefDomain, MutableMap<String, MutableList<RefEntry>>>()
            val seen = HashSet<String>()
            var skipped = 0
            val degraded = ArrayList<String>()

            val dzRows = runCatching { reader(DIANZHANG_PATH) }.getOrNull()
            if (dzRows == null) {
                degraded.add(DIANZHANG_PATH)
                log?.record(DIANZHANG_PATH, "典章条目表缺失或不可读，典章域按空索引兜底")
            } else {
                runCatching {
                    skipped += parse(RefDomain.DIANZHANG, dzRows, all, byCategory, byBook, seen)
                }.onFailure {
                    degraded.add(DIANZHANG_PATH)
                    log?.record(DIANZHANG_PATH, "典章条目表解析异常，典章域按空索引兜底")
                }
            }

            val lsRows = runCatching { reader(LEISHU_PATH) }.getOrNull()
            if (lsRows == null) {
                degraded.add(LEISHU_PATH)
                log?.record(LEISHU_PATH, "类书条目表缺失或不可读，类书域按空索引兜底")
            } else {
                runCatching {
                    skipped += parse(RefDomain.LEISHU, lsRows, all, byCategory, byBook, seen)
                }.onFailure {
                    degraded.add(LEISHU_PATH)
                    log?.record(LEISHU_PATH, "类书条目表解析异常，类书域按空索引兜底")
                }
            }

            return RefIndex(
                all = all.mapValues { it.value.toList() },
                byCategory = byCategory.mapValues { bucket ->
                    bucket.value.mapValues { it.value.toList() }
                },
                byBook = byBook.mapValues { bucket ->
                    bucket.value.mapValues { it.value.toList() }
                },
                skipped = skipped,
                degraded = degraded,
            )
        }

        /**
         * 解析单域行序列并挂入三张表；返回本域跳过的畸形行数。
         * 分类列口径：典章取 division（空回落 subject），类书取 section（空回落 volume）。
         */
        private fun parse(
            domain: RefDomain,
            rows: Sequence<String>,
            all: MutableMap<RefDomain, MutableList<RefEntry>>,
            byCategory: MutableMap<RefDomain, MutableMap<String, MutableList<RefEntry>>>,
            byBook: MutableMap<RefDomain, MutableMap<String, MutableList<RefEntry>>>,
            seen: HashSet<String>,
        ): Int {
            var skipped = 0

            rows.forEach { raw ->
                val line = raw.trimEnd('\r')
                if (line.isBlank()) return@forEach
                val fields = line.split('\t')
                // 表头（首列 book）与 `#` 注释行都不入索引；台账 / 条目表口径一致。
                if (line.startsWith("#") || fields.firstOrNull() == "book") return@forEach
                if (fields.size != COLUMNS) {
                    skipped++
                    return@forEach
                }

                val book = fields[0].trim()
                val primaryCategory = fields[1].trim()
                val fallbackCategory = fields[2].trim()
                val title = fields[3].trim()
                val lineNo = fields[4].trim().toIntOrNull()
                val head = fields[5].trim()
                if (book.isEmpty() || title.isEmpty() || lineNo == null || lineNo <= 0) {
                    skipped++
                    return@forEach
                }

                val category = primaryCategory.ifEmpty { fallbackCategory }.ifEmpty { null }
                val quote = head.ifEmpty { null }
                val id = "${domainKey(domain)}:$book:$lineNo:$title"
                if (!seen.add(id)) return@forEach

                val entry = RefEntry(
                    domain = domain,
                    id = id,
                    title = title,
                    category = category,
                    quote = quote,
                    book = book,
                    line = lineNo,
                )
                all.getOrPut(domain) { mutableListOf() }.add(entry)
                byBook.getOrPut(domain) { mutableMapOf() }
                    .getOrPut(book) { mutableListOf() }.add(entry)
                if (category != null) {
                    byCategory.getOrPut(domain) { mutableMapOf() }
                        .getOrPut(category) { mutableListOf() }.add(entry)
                }
            }
            return skipped
        }

        /** 域主键前缀，与台账 / 契约里的域名写法对齐。 */
        private fun domainKey(domain: RefDomain): String = when (domain) {
            RefDomain.DIANZHANG -> "dianzhang"
            RefDomain.LEISHU -> "leishu"
        }
    }
}
