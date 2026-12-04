package io.legado.app.core.lexicon.allusion

import io.legado.app.core.data.source.DegradationLog

/**
 * 典故双向索引：吃两张关系表文本（装载由装配层注入，core 不碰文件系统），
 * 建「典面 → List<Allusion>」与「Allusion → List<典面>」两张只读倒排表。
 *
 * 为什么纯文本入参：core 零平台依赖、可纯 JVM 单测；缺文件由装配层把文本传 null，
 * 本件落空表兜底并记 [DegradationLog]，不抛、不静默丢行。
 *
 * 两张表列序（以 `#` 表头行为准）：
 *  - 正向 `allusion_lemma.tsv`：allusion_id / allusion / lemma / lemma_id /
 *    match_type / confidence / source（7 列）；
 *  - 反向 `lemma_allusion.tsv`：lemma_id / lemma / allusion_id / allusion /
 *    match_type / confidence（6 列）。
 *
 * 坏行口径：列数不符、id 空、典面空 → 进 [skipped] 计数，不进索引；表头行（`#` 起头或
 * 首列 `allusion_id` / `lemma_id`）跳过不计；同一 id / 同一典面重复出现只合并一次，不重复挂。
 */
class AllusionIndex private constructor(
    private val bySurface: Map<String, List<Allusion>>,
    private val byId: Map<String, Allusion>,
    private val surfacesByAllusion: Map<String, List<String>>,
    /** 解析跳过的畸形行数；上层据此发现数据退化，本件不静默丢行。 */
    val skipped: Int,
    /** 缺失 / 不可读的表 relPath 清单；空表兜底已在构建期完成。 */
    val degraded: List<String>,
) {
    /** 典面 → 典故条目；一个典面可挂多义 / 多典，未入账返空表（不返 null）。 */
    fun allusionsOf(surface: String): List<Allusion> = bySurface[surface].orEmpty()

    /** 条目 id → 典面清单；未入账返空表。 */
    fun surfacesOf(id: String): List<String> = surfacesByAllusion[id].orEmpty()

    /** 按 id 取条目；未入账返 null。 */
    fun byId(id: String): Allusion? = byId[id]

    /** 全部典面，按首现序。 */
    fun surfaces(): List<String> = bySurface.keys.toList()

    /** 全部条目，按首现序。 */
    fun entries(): List<Allusion> = byId.values.toList()

    /** 入账条目数，供对账。 */
    fun entryCount(): Int = byId.size

    /** 入账典面数，供对账。 */
    fun surfaceCount(): Int = bySurface.size

    companion object {
        /** 正向表 relPath：缺表降级留痕按此回查。 */
        const val FORWARD_PATH = "lexicon/allusion/allusion_lemma.tsv"

        /** 反向表 relPath。 */
        const val REVERSE_PATH = "lexicon/allusion/lemma_allusion.tsv"

        private const val FORWARD_COLUMNS = 7
        private const val REVERSE_COLUMNS = 6

        /**
         * 装配：两张表文本注入；null 表示缺文件（降级留痕）。[log] 可选，注入后缺表写入环形缓冲。
         */
        fun build(
            forwardText: String?,
            reverseText: String?,
            log: DegradationLog? = null,
        ): AllusionIndex {
            val bySurface = LinkedHashMap<String, MutableList<Allusion>>()
            val byId = LinkedHashMap<String, Allusion>()
            val surfacesByAllusion = LinkedHashMap<String, MutableList<String>>()
            var skipped = 0
            val degraded = ArrayList<String>()

            if (forwardText == null) {
                degraded.add(FORWARD_PATH)
                log?.record(FORWARD_PATH, "典故正向表缺失或不可读，典面索引按空表兜底")
            } else {
                skipped += parseForward(forwardText, bySurface, byId, surfacesByAllusion)
            }

            if (reverseText == null) {
                degraded.add(REVERSE_PATH)
                log?.record(REVERSE_PATH, "典故反向表缺失或不可读，典面索引按空表兜底")
            } else {
                skipped += parseReverse(reverseText, bySurface, byId, surfacesByAllusion)
            }

            return AllusionIndex(
                bySurface = bySurface,
                byId = byId,
                surfacesByAllusion = surfacesByAllusion,
                skipped = skipped,
                degraded = degraded,
            )
        }

        /** 解析正向表：id=0 / 正名=1 / 典面=2 / 匹配类型=4 / 档位=5 / 来源桶=6。 */
        private fun parseForward(
            text: String,
            bySurface: MutableMap<String, MutableList<Allusion>>,
            byId: MutableMap<String, Allusion>,
            surfacesByAllusion: MutableMap<String, MutableList<String>>,
        ): Int {
            var skipped = 0
            var headerSkipped = false
            text.split('\n').forEach { raw ->
                val line = raw.trimEnd('\r')
                if (line.isBlank()) return@forEach
                val fields = line.split('\t')
                if (!headerSkipped) {
                    headerSkipped = true
                    if (line.startsWith("#") || fields.firstOrNull() == "allusion_id") return@forEach
                }
                if (fields.size != FORWARD_COLUMNS) {
                    skipped++
                    return@forEach
                }
                val id = fields[0].trim()
                val name = fields[1].trim()
                val surface = fields[2].trim()
                val matchType = fields[4].trim()
                val confidence = fields[5].trim()
                val source = fields[6].trim()
                if (id.isEmpty() || surface.isEmpty()) {
                    skipped++
                    return@forEach
                }
                val tags = listOf(matchType, confidence, source).filter { it.isNotEmpty() }
                upsert(bySurface, byId, surfacesByAllusion, id, name, surface, tags)
            }
            return skipped
        }

        /** 解析反向表：lemma_id=0 / 典面=1 / id=2 / 正名=3 / 匹配类型=4 / 档位=5。 */
        private fun parseReverse(
            text: String,
            bySurface: MutableMap<String, MutableList<Allusion>>,
            byId: MutableMap<String, Allusion>,
            surfacesByAllusion: MutableMap<String, MutableList<String>>,
        ): Int {
            var skipped = 0
            var headerSkipped = false
            text.split('\n').forEach { raw ->
                val line = raw.trimEnd('\r')
                if (line.isBlank()) return@forEach
                val fields = line.split('\t')
                if (!headerSkipped) {
                    headerSkipped = true
                    if (line.startsWith("#") || fields.firstOrNull() == "lemma_id") return@forEach
                }
                if (fields.size != REVERSE_COLUMNS) {
                    skipped++
                    return@forEach
                }
                val surface = fields[1].trim()
                val id = fields[2].trim()
                val name = fields[3].trim()
                val matchType = fields[4].trim()
                val confidence = fields[5].trim()
                if (id.isEmpty() || surface.isEmpty()) {
                    skipped++
                    return@forEach
                }
                val tags = listOf(matchType, confidence).filter { it.isNotEmpty() }
                upsert(bySurface, byId, surfacesByAllusion, id, name, surface, tags)
            }
            return skipped
        }

        /**
         * 合并一行：条目已存在则补典面、标签首现序去重；正名仍取首条非空。
         * bySurface 桶里挂的是条目实例，条目合并后必须同步替换桶内旧实例，避免典面查到旧快照。
         */
        private fun upsert(
            bySurface: MutableMap<String, MutableList<Allusion>>,
            byId: MutableMap<String, Allusion>,
            surfacesByAllusion: MutableMap<String, MutableList<String>>,
            id: String,
            name: String,
            surface: String,
            tags: List<String>,
        ) {
            val existing = byId[id]
            val merged = if (existing == null) {
                Allusion(id = id, name = name.ifEmpty { id }, tags = tags)
            } else {
                existing.copy(
                    name = existing.name.ifEmpty { name.ifEmpty { id } },
                    tags = (existing.tags + tags).distinct(),
                )
            }
            byId[id] = merged

            val surfaces = surfacesByAllusion.getOrPut(id) { mutableListOf() }
            if (!surfaces.contains(surface)) surfaces.add(surface)

            val bucket = bySurface.getOrPut(surface) { mutableListOf() }
            val slot = bucket.indexOfFirst { it.id == id }
            if (slot >= 0) bucket[slot] = merged else bucket.add(merged)
        }
    }
}
