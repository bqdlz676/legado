package io.legado.app.core.astro.deity

import io.legado.app.core.data.source.DegradationLog

/**
 * 神祇谱系索引：吃两张 TSV 的行序列（装载由装配层注入，core 不碰文件系统、不联网），
 * 建 `id → Deity` 只读表与关系边清单；另存跳过计数与缺件降级清单。
 *
 * 为什么行序列入参：core 零平台依赖、可纯 JVM 单测；reader 返 null 表示缺件 / 不可读，
 * 本件该表落空索引兜底并记 [DegradationLog]，另一表照常入账，不抛、不静默丢行。
 *
 * 表列序（以表头行为准，按列名取字段，不写死下标）：
 *  - 神祇表 `id name alias pantheon rank domain office source_book source_line note`；
 *  - 关系表 `from_id relation to_id source_book source_line`。
 *
 * 坏行口径：列数不符、id / name 空、关系端点空、端点不在神祇表 → 计入 [skipped] 不入索引；
 * 同 id 重复登记只保留首条，后见不覆盖；表头行与 `#` 注释行跳过不计。
 */
class DeityIndex private constructor(
    private val byId: Map<String, Deity>,
    private val relationEdges: List<DeityRelation>,
    /** 解析跳过的畸形行数；上层据此发现数据退化，本件不静默丢行。 */
    val skipped: Int,
    /** 缺失 / 不可读的表 relPath 清单；空表兜底已在构建期完成。 */
    val degraded: List<String>,
) {
    /** 按 id 取条目；未收录返 null，不就近猜测。 */
    fun deity(id: String): Deity? = byId[id]

    /** 全量条目，按首现序；表空返空表。 */
    fun deities(): List<Deity> = byId.values.toList()

    /** 全量关系边，按首现序。 */
    fun edges(): List<DeityRelation> = relationEdges

    /** `other` 类（未列白名单）关系边数；不丢边，单列计数供体检对账。 */
    fun otherRelationCount(): Int = relationEdges.count { it.category == RelationCategory.OTHER }

    companion object {
        /** 神祇主表 relPath：缺表降级留痕按此回查。 */
        const val DEITY_PATH = "astro/deity.tsv"

        /** 神祇关系表 relPath。 */
        const val RELATION_PATH = "astro/deity_relation.tsv"

        /**
         * 装配：reader 按 relPath 给行序列；返 null 即缺件。[log] 可选，注入后缺表写入环形缓冲。
         * 空序列视为在场空表，不记降级；只有 null 才走兜底留痕。
         */
        fun build(
            reader: (String) -> Sequence<String>?,
            log: DegradationLog? = null,
        ): DeityIndex {
            val byId = LinkedHashMap<String, Deity>()
            val edges = ArrayList<DeityRelation>()
            var skipped = 0
            val degraded = ArrayList<String>()

            val deityRows = reader(DEITY_PATH)
            if (deityRows == null) {
                degraded.add(DEITY_PATH)
                log?.record(DEITY_PATH, "神祇主表缺失或不可读，神祇域按空索引兜底")
            } else {
                skipped += parseDeities(deityRows, byId)
            }

            val relationRows = reader(RELATION_PATH)
            if (relationRows == null) {
                degraded.add(RELATION_PATH)
                log?.record(RELATION_PATH, "神祇关系表缺失或不可读，关系域按空索引兜底")
            } else {
                skipped += parseRelations(relationRows, byId, edges)
            }

            return DeityIndex(byId, edges, skipped, degraded)
        }

        /** 解析神祇行序列；返回跳过的畸形行数。 */
        private fun parseDeities(
            rows: Sequence<String>,
            byId: MutableMap<String, Deity>,
        ): Int {
            var skipped = 0
            var header: List<String> = emptyList()
            var headerSeen = false

            rows.forEach { raw ->
                val line = raw.trimEnd('\r')
                if (line.isBlank()) return@forEach
                val trimmed = line.trim()

                if (!headerSeen) {
                    header = splitHeader(trimmed)
                    headerSeen = true
                    return@forEach
                }
                if (trimmed.startsWith(COMMENT_PREFIX)) return@forEach

                val fields = splitFields(trimmed)
                if (fields.size != header.size) {
                    skipped++
                    return@forEach
                }
                val col = header.mapIndexed { i, name -> name to fields[i] }.toMap()
                val id = col[COL_ID].orEmpty().trim()
                val name = col[COL_NAME].orEmpty().trim()
                if (id.isEmpty() || name.isEmpty()) {
                    skipped++
                    return@forEach
                }
                if (byId.containsKey(id)) return@forEach

                val sourceBook = col[COL_SOURCE_BOOK]?.trim().orEmpty()
                val sourceLine = col[COL_SOURCE_LINE]?.trim().orEmpty()
                val source = when {
                    sourceBook.isEmpty() && sourceLine.isEmpty() -> null
                    sourceLine.isEmpty() -> sourceBook.ifEmpty { null }
                    else -> "$sourceBook:$sourceLine"
                }

                byId[id] = Deity(
                    id = id,
                    name = name,
                    alias = col[COL_ALIAS]?.trim().orEmpty().ifEmpty { null },
                    rank = col[COL_RANK]?.trim().orEmpty().ifEmpty { null },
                    domain = col[COL_OFFICE]?.trim().orEmpty().ifEmpty { null },
                    asterismId = (col[COL_ASTERISM] ?: col[COL_ASTERISM_CAMEL])
                        ?.trim().orEmpty().ifEmpty { null },
                    source = source,
                )
            }
            return skipped
        }

        /** 解析关系行序列；端点悬空的行计入跳过，不进邻接表。 */
        private fun parseRelations(
            rows: Sequence<String>,
            byId: Map<String, Deity>,
            edges: MutableList<DeityRelation>,
        ): Int {
            var skipped = 0
            var header: List<String> = emptyList()
            var headerSeen = false

            rows.forEach { raw ->
                val line = raw.trimEnd('\r')
                if (line.isBlank()) return@forEach
                val trimmed = line.trim()

                if (!headerSeen) {
                    header = splitHeader(trimmed)
                    headerSeen = true
                    return@forEach
                }
                if (trimmed.startsWith(COMMENT_PREFIX)) return@forEach

                val fields = splitFields(trimmed)
                if (fields.size != header.size) {
                    skipped++
                    return@forEach
                }
                val col = header.mapIndexed { i, name -> name to fields[i] }.toMap()
                val fromId = col[COL_FROM].orEmpty().trim()
                val relation = col[COL_RELATION].orEmpty().trim()
                val toId = col[COL_TO].orEmpty().trim()
                if (fromId.isEmpty() || relation.isEmpty() || toId.isEmpty()) {
                    skipped++
                    return@forEach
                }
                if (!byId.containsKey(fromId) || !byId.containsKey(toId)) {
                    skipped++
                    return@forEach
                }

                edges.add(
                    DeityRelation(
                        fromId = fromId,
                        toId = toId,
                        relation = relation,
                        category = categorize(relation),
                    ),
                )
            }
            return skipped
        }

        /** 关系类型白名单归并：未列名一律 [RelationCategory.OTHER]，保留边并计数，不丢。 */
        private fun categorize(relation: String): RelationCategory = when (relation) {
            in PARENT_RELATIONS -> RelationCategory.PARENT
            in SPOUSE_RELATIONS -> RelationCategory.SPOUSE
            in KIN_RELATIONS -> RelationCategory.KIN
            else -> RelationCategory.OTHER
        }

        /** 表头拆字段：剥行首 `#` 后按制表符分。 */
        private fun splitHeader(line: String): List<String> =
            splitFields(line.removePrefix(COMMENT_PREFIX).trimStart()).map { it ?: "" }

        /** 拆字段：保留尾部空字段，非空去首尾空白，空单元格落 null。 */
        private fun splitFields(line: String): List<String?> =
            line.split(SEPARATOR).map { it.trim().ifEmpty { null } }

        // ── 列名常量：与源表表头逐字对齐 ──
        private const val COMMENT_PREFIX = "#"
        private const val SEPARATOR = "\t"

        private const val COL_ID = "id"
        private const val COL_NAME = "name"
        private const val COL_ALIAS = "alias"
        private const val COL_RANK = "rank"
        private const val COL_OFFICE = "office"
        private const val COL_SOURCE_BOOK = "source_book"
        private const val COL_SOURCE_LINE = "source_line"
        private const val COL_ASTERISM = "asterism_id"
        private const val COL_ASTERISM_CAMEL = "asterismId"
        private const val COL_FROM = "from_id"
        private const val COL_RELATION = "relation"
        private const val COL_TO = "to_id"

        /** 白名单：主从（从属者 → 其主）。 */
        private val PARENT_RELATIONS = setOf("主从")

        /** 白名单：配偶（对称）。 */
        private val SPOUSE_RELATIONS = setOf("配偶")

        /** 白名单：亲族（同族亲属，入谱系遍历，不单列父 / 子 / 配偶）。 */
        private val KIN_RELATIONS = setOf("亲族")
    }
}

/** 一条有向关系边：[fromId] 经 [relation] 指向 [toId]；[category] 为白名单归并结果。 */
data class DeityRelation(
    val fromId: String,
    val toId: String,
    val relation: String,
    val category: RelationCategory,
)

/** 关系类别：父 / 主、配偶、亲族、其他；其他类含敌对、同坛及任何未列类型。 */
enum class RelationCategory {
    PARENT,
    SPOUSE,
    KIN,
    OTHER,
}
