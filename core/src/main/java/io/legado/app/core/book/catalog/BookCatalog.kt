package io.legado.app.core.book.catalog

import io.legado.app.core.data.source.DegradationLog

/**
 * 书目元数据索引：吃 `_catalog.tsv` 与 `_language.tsv`（装载函数注入，core 不碰文件系统），
 * 建 `id → BookMeta` 的只读目录表；骨架书名集合顺带入账，只做 [BookMeta.hasSkeleton] 标记。
 *
 * 为什么注入 `(relPath) -> Sequence<String>?`：core 零平台依赖，assets / 磁盘读取归装配层；
 * 本件只做确定性解析与合并，纯 JVM 可测。缺表（装载返 null 或抛异常）不抛穿透：记入
 * [degraded] 并落 [DegradationLog]，其余表照常入账；全缺则返空目录，查询侧全部返空表。
 *
 * 坏行口径（不抛运行时异常）：列数不符、id(file) 空 → 进 [skipped] 计数，不进索引；
 * 首行表头（首列 `file` / `book`）跳过不计。同 id 多行：版本 / 语种进列表首现去重，
 * 单数字段首条非空值落定，后行只补缺、不覆盖。
 */
class BookCatalog private constructor(
    private val byId: Map<String, BookMeta>,
    /** 解析跳过的畸形行数；上层据此发现数据退化，本件不静默丢行。 */
    val skipped: Int,
    /** 缺失 / 不可读的表 relPath 清单；空表兜底已在构建期完成。 */
    val degraded: List<String>,
) {
    /** 按 id 取条目；未入账返 null。 */
    fun byId(id: String): BookMeta? = byId[id]

    /** 全部条目，按首现序。 */
    fun all(): List<BookMeta> = byId.values.toList()

    /** 入账书目条数，供对账。 */
    fun size(): Int = byId.size

    companion object {
        /** 书目主表 relPath：缺表降级留痕按此回查。 */
        const val CATALOG_PATH = "books/_catalog.tsv"

        /** 语种关联表 relPath。 */
        const val LANGUAGE_PATH = "books/_language.tsv"

        /** 卷篇骨架表 relPath：仅取书名列做 hasSkeleton 标记，骨架归属另件，本件不解析区间。 */
        const val SKELETON_PATH = "lexicon/book_skeleton.tsv"

        /** 主表列序：file bytes chars lines sha256 title author 底本(版本) 许可 来源 status。 */
        private const val CATALOG_COLUMNS = 11

        /** 语种表列序：file language cjk_ratio 依据。 */
        private const val LANGUAGE_COLUMNS = 4

        /** 作者列可识别的朝代前缀（长词优先，避免「五代」被「五」之类截断）。 */
        private val DYNASTY_TOKENS = listOf(
            "南北朝", "五代", "汉", "魏", "晋", "隋", "唐", "宋", "元",
            "明", "清", "近代", "近人", "民国",
        )

        /** 来源列内 http(s) 链接抽取；空白与 `·` 定界。 */
        private val URL_REGEX = Regex("https?://[^\\s·]+")

        /**
         * 装配：[load] 按 relPath 给文本行序列，返 null 表示缺文件（降级留痕）。
         * [log] 可选，注入后缺表写入环形缓冲。
         */
        fun build(
            load: (String) -> Sequence<String>?,
            log: DegradationLog? = null,
        ): BookCatalog {
            val accumulators = LinkedHashMap<String, Acc>()
            val languages = LinkedHashMap<String, MutableList<String>>()
            val skeletonTitles = LinkedHashSet<String>()
            var skipped = 0
            var languageSkipped = 0
            var skeletonSkipped = 0
            val degraded = ArrayList<String>()

            val catalogLines = runCatching { load(CATALOG_PATH) }.getOrNull()
            if (catalogLines == null) {
                degraded.add(CATALOG_PATH)
                log?.record(CATALOG_PATH, "书目主表缺失或不可读，目录按空表兜底")
            } else {
                skipped = parseCatalog(catalogLines, accumulators)
            }

            val languageLines = runCatching { load(LANGUAGE_PATH) }.getOrNull()
            if (languageLines == null) {
                degraded.add(LANGUAGE_PATH)
                log?.record(LANGUAGE_PATH, "语种表缺失或不可读，语种字段按缺省兜底")
            } else {
                languageSkipped = parseLanguage(languageLines, languages)
            }

            val skeletonLines = runCatching { load(SKELETON_PATH) }.getOrNull()
            if (skeletonLines == null) {
                degraded.add(SKELETON_PATH)
                log?.record(SKELETON_PATH, "骨架表缺失或不可读，hasSkeleton 全部按 false 兜底")
            } else {
                skeletonSkipped = parseSkeletonTitles(skeletonLines, skeletonTitles)
            }

            languages.forEach { (id, langs) ->
                val acc = accumulators[id] ?: return@forEach
                langs.forEach { lang -> acc.addLanguage(lang) }
            }

            val byId = LinkedHashMap<String, BookMeta>()
            accumulators.forEach { (id, acc) ->
                byId[id] = acc.toMeta(id, hasSkeleton = acc.title in skeletonTitles)
            }

            return BookCatalog(
                byId = byId,
                skipped = skipped + languageSkipped + skeletonSkipped,
                degraded = degraded.toList(),
            )
        }

        /** 解析主表：列序见 [CATALOG_COLUMNS]；坏行进计数，不抛。 */
        private fun parseCatalog(
            lines: Sequence<String>,
            accumulators: MutableMap<String, Acc>,
        ): Int {
            var skipped = 0
            var headerSkipped = false
            lines.forEach { raw ->
                val line = raw.trimEnd('\r')
                if (line.isBlank()) return@forEach
                val fields = line.split('\t')
                if (!headerSkipped) {
                    headerSkipped = true
                    if (fields.firstOrNull() == "file") return@forEach
                }
                if (fields.size != CATALOG_COLUMNS) {
                    skipped++
                    return@forEach
                }
                val id = fields[0].trim()
                val title = fields[5].trim()
                if (id.isEmpty()) {
                    skipped++
                    return@forEach
                }
                val (dynasty, author) = splitAuthor(fields[6].trim())
                val edition = fields[7].trim().ifEmpty { null }
                val (subCategory, category, sourceUrl) = parseSource(fields[9].trim())
                val acc = accumulators.getOrPut(id) { Acc(title = title) }
                acc.absorbTitle(title)
                acc.author = acc.author ?: author
                acc.dynasty = acc.dynasty ?: dynasty
                acc.category = acc.category ?: category
                acc.subCategory = acc.subCategory ?: subCategory
                acc.sourceUrl = acc.sourceUrl ?: sourceUrl
                acc.addEdition(edition)
            }
            return skipped
        }

        /** 解析语种表：file=0 / language=1；同 file 多行去重进列表。 */
        private fun parseLanguage(
            lines: Sequence<String>,
            languages: MutableMap<String, MutableList<String>>,
        ): Int {
            var skipped = 0
            var headerSkipped = false
            lines.forEach { raw ->
                val line = raw.trimEnd('\r')
                if (line.isBlank()) return@forEach
                val fields = line.split('\t')
                if (!headerSkipped) {
                    headerSkipped = true
                    if (fields.firstOrNull() == "file") return@forEach
                }
                if (fields.size != LANGUAGE_COLUMNS) {
                    skipped++
                    return@forEach
                }
                val id = fields[0].trim()
                val language = fields[1].trim()
                if (id.isEmpty() || language.isEmpty()) {
                    skipped++
                    return@forEach
                }
                languages.getOrPut(id) { mutableListOf() }.add(language)
            }
            return skipped
        }

        /** 解析骨架表书名列（col 0）：只取标题集合，区间逻辑归骨架另件。 */
        private fun parseSkeletonTitles(
            lines: Sequence<String>,
            titles: MutableSet<String>,
        ): Int {
            var skipped = 0
            var headerSkipped = false
            lines.forEach { raw ->
                val line = raw.trimEnd('\r')
                if (line.isBlank()) return@forEach
                val fields = line.split('\t')
                if (!headerSkipped) {
                    headerSkipped = true
                    if (fields.firstOrNull() == "book") return@forEach
                }
                val book = fields.firstOrNull().orEmpty().trim()
                if (book.isEmpty()) {
                    skipped++
                    return@forEach
                }
                titles.add(book)
            }
            return skipped
        }

        /** 作者列拆朝代前缀：`清佚名` → (清, 佚名)；`旧题明罗贯中` → (明, 罗贯中)；`待核` → (null, null)。 */
        private fun splitAuthor(raw: String): Pair<String?, String?> {
            val trimmed = raw.trim()
            if (trimmed.isEmpty() || trimmed == "待核") return null to null
            var rest = trimmed
            if (rest.startsWith("旧题")) rest = rest.removePrefix("旧题")
            else if (rest.startsWith("题")) rest = rest.removePrefix("题")
            var dynasty: String? = null
            for (token in DYNASTY_TOKENS) {
                if (rest.startsWith(token)) {
                    dynasty = token
                    rest = rest.removePrefix(token)
                    break
                }
            }
            return dynasty to rest.ifEmpty { null }
        }

        /** 来源列拆路径与链接：`集藏/小说/一层楼.txt` → (集藏, 小说)；链接抽出独立字段。 */
        private fun parseSource(source: String): Triple<String?, String?, String?> {
            var subCategory: String? = null
            var category: String? = null
            val sourceUrl = URL_REGEX.find(source)?.value
            source.split('·').forEach { part ->
                val segments = part.trim().split('/')
                if (segments.size >= 3 && segments.last().endsWith(".txt")) {
                    subCategory = segments[0].ifEmpty { null }
                    category = segments[1].ifEmpty { null }
                }
            }
            return Triple(subCategory, category, sourceUrl)
        }

        /** 同 id 多行的可变累积槽；凝固为 [BookMeta] 后外部改不动。 */
        private class Acc(var title: String) {
            var author: String? = null
            var dynasty: String? = null
            var category: String? = null
            var subCategory: String? = null
            var sourceUrl: String? = null
            val editions: MutableList<String> = mutableListOf()
            val languages: MutableList<String> = mutableListOf()

            fun absorbTitle(title: String) {
                if (this.title.isEmpty() && title.isNotEmpty()) this.title = title
            }

            fun addEdition(edition: String?) {
                if (edition != null && !editions.contains(edition)) editions.add(edition)
            }

            fun addLanguage(language: String) {
                if (!languages.contains(language)) languages.add(language)
            }

            fun toMeta(id: String, hasSkeleton: Boolean): BookMeta = BookMeta(
                id = id,
                title = title.ifEmpty { id },
                author = author,
                dynasty = dynasty,
                category = category,
                subCategory = subCategory,
                edition = editions.firstOrNull(),
                language = languages.firstOrNull(),
                sourceUrl = sourceUrl,
                hasSkeleton = hasSkeleton,
                editions = editions.toList(),
                languages = languages.toList(),
            )
        }
    }
}
