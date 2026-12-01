package io.legado.app.core.compute

/**
 * 卷内索引（书中人名 / 地名 / 名物索引页）生成纯规则内核（纯 JVM，零平台依赖，可纯 JVM 单测）。
 *
 * 为什么归 core：给定调用方传入的词典与已摘平的正文 / 批注片段后，词条出现位置聚合、别名
 * 并入正条、同名不同人分列、笔画 / 拼音两套口径排序，都是纯规则判定；本件不做分词、不读
 * 时钟、不读全局状态、不持有视图状态，不 import `android.*` 与 `io.legado.app.ui.*`
 * （纯度闸 `data_scripts/check-core-purity.py` 机械判红）。词条切分、词典抓取、索引页
 * 排版渲染归接线层与展示层，本件只消费词典与正文片段、出封闭结果快照。
 *
 * 〔与 W66 章节锚点（目录检索）、W46 目录树（层级展示）的分工〕
 * - W66 [ChapterAnchorIndex]：服务「目录检索与锚对齐」——按章节标题找章、按稳定锚反查
 *   卷次序号位置、跨版本对齐同一章；它的记录单位是「章」。
 * - W46 [CatalogTreeContract]：服务「层级展示」——扁平行归树、折叠可见行、分页窗口。
 * - 本件：服务「正文词条索引页」——记录单位是「词条（人 / 地 / 名物）」，聚合它在各章正文
 *   与批注里的字下标出现位置，供索引页按拼音 / 笔画翻查回正文；不组织目录父子层级、不做
 *   章节标题检索。本件的章锚字段复用 W66 的锚字符串口径（`anchor: String`），但不持有、
 *   不调用 W66 的类型；两套结构由接线层各自挂载，互不持有对方状态。
 *
 * 〔口径冻结〕
 * - 匹配口径：词典词条（正条 + 别名）在片段文本内做子串全等匹配，出现位置记章锚 + 字下标；
 *   本件不做分词、不做同音近形归并、不引外部词典文件，词典全部由调用方传入。
 * - 排序两套口径：拼音首字母序 / 笔画数序；键缺失按显式分支收口，不猜默认键。
 * - 残缺 / 非法输入一律落封闭 sealed 分支：[VolumeIndexResult.Built] /
 *   [VolumeIndexResult.PartiallyBuilt] / [VolumeIndexResult.Ambiguous] /
 *   [VolumeIndexResult.InsufficientData]，四态互斥，禁 `null` 兜底、禁静默丢词条、
 *   禁猜默认归属。
 */
object VolumeIndexBuilder {

    /**
     * 词条类别：人名 / 地名 / 名物。索引页分组与图标按类别渲染，类别只做标签，不参与匹配。
     */
    enum class TermKind {

        /** 人物（含真名、字号、绰号）。 */
        PERSON,

        /** 地名（山川、城郭、宫苑、乡里等）。 */
        PLACE,

        /** 名物（器物、书篇、乐曲、官职等可索引物件）。 */
        ARTIFACT,
    }

    /** 出现位置来源：正文片段 / 批注片段。批注下标在片段偏移上再叠加批注起点偏移。 */
    enum class SourceKind {

        /** 来自章节正文片段。 */
        TEXT,

        /** 来自批注（眉批 / 夹注）片段。 */
        ANNOTATION,
    }

    /** 索引条目排序口径：拼音首字母序 / 笔画数序。两套口径互不覆盖，结果在 [VolumeIndexResult.Built.sortedBy] 留痕。 */
    enum class Ordering {

        /** 按拼音首字母（A–Z）排序；首字母缺失时退回词条首字字典序兜底。 */
        PINYIN,

        /** 按笔画数从小到大排序；笔画数缺失的条目不进本序，列入 dropped。 */
        STROKE,
    }

    /**
     * 词典条目（不可变纯数据；构建函数只读它，不就地改任何字段）。
     *
     * @param head 正条原文；trim 后为空串视为空白词条，入 dropped。
     * @param kind 词条类别（人 / 地 / 名物）。
     * @param personId 身份键：同名不同人靠它区分；同正条不同 personId 分列两条目。
     * @param aliasOf 非空表示本记录是别名记录，应并入 [aliasOf] 指向的正条；正条未在词典
     *   内登记时落「正条缺失」分支。`null` 表示本记录自身即正条。
     * @param aliases 本正条下辖别名表；别名出现位置并入正条，条目下留痕别名。
     * @param pinyinFirst 拼音首字母（大写 A–Z）；`null` = 拼音键缺失，拼音序退回首字字典序。
     * @param strokeCount 笔画数（非负整数）；`null` = 笔画数据缺失，笔画序下不进索引。
     * @param disambiguation 消歧依据（同名不同人时填，如「荣国府嫡孙」）；`null` = 未给依据。
     */
    data class DictEntry(
        val head: String,
        val kind: TermKind,
        val personId: String,
        val aliasOf: String? = null,
        val aliases: List<String> = emptyList(),
        val pinyinFirst: String? = null,
        val strokeCount: Int? = null,
        val disambiguation: String? = null,
    )

    /**
     * 章节正文片段（不可变纯数据）。
     *
     * @param anchor 章锚字符串，口径复用 W66 章节锚点锚键；索引条目出现位置据此回正文。
     * @param text 本章摘平后的正文文本；空文本片段自然无命中。
     */
    data class ChapterChunk(
        val anchor: String,
        val text: String,
    )

    /**
     * 批注片段（不可变纯数据）。
     *
     * @param anchor 所属章锚字符串，与 [ChapterChunk.anchor] 同一锚键空间。
     * @param offset 批注在章内的起点字下标；片段内命中下标叠加该偏移后入库。
     * @param text 批注文本。
     */
    data class AnnotationHit(
        val anchor: String,
        val offset: Int,
        val text: String,
    )

    /**
     * 单次出现位置（不可变快照）。
     *
     * @param anchor 所在章锚。
     * @param charOffset 章内字下标（0 起始）；批注命中为批注起点偏移 + 片段内下标。
     * @param source 来源：正文 / 批注。
     */
    data class Occurrence(
        val anchor: String,
        val charOffset: Int,
        val source: SourceKind,
    )

    /**
     * 未能入索引的词条留痕项。
     *
     * @param label 词条原文（正条或别名），供回源核对。
     * @param reason 未入索引原因（中文短句，可回源展示）。
     */
    data class DroppedTerm(
        val label: String,
        val reason: String,
    )

    /**
     * 索引条目（不可变快照；冻结后不再变动）。
     *
     * @param head 正条展示名。
     * @param kind 词条类别。
     * @param personId 身份键；同名不同人靠它区分两条目。
     * @param aliases 并入本正条的别名表（保序去重）。
     * @param disambiguation 消歧依据；同名不同人分列时逐条标注，未给依据走歧义分支。
     * @param occurrences 出现位置表：章节顺序内、字下标升序；正文与批注混排按来源片段顺序。
     * @param occurrenceCount 出现总次数，等于 [occurrences] 长度。
     * @param pinyinFirst 拼音首字母留痕；`null` = 拼音键缺失。
     * @param strokeCount 笔画数留痕；`null` = 笔画数据缺失。
     */
    data class IndexEntry(
        val head: String,
        val kind: TermKind,
        val personId: String,
        val aliases: List<String>,
        val disambiguation: String?,
        val occurrences: List<Occurrence>,
        val occurrenceCount: Int,
        val pinyinFirst: String?,
        val strokeCount: Int?,
    )

    /**
     * 索引封闭四态：建成 / 部分建成 / 歧义 / 数据不足，互斥禁 `null`。
     */
    sealed interface VolumeIndexResult {

        /**
         * 全部可索引词条建成，无 dropped、无未决歧义；[entries] 顺序即 [sortedBy] 口径下
         * 的索引页顺序，[sortedBy] 留痕本次排序口径，供接线层渲染分组标题。
         */
        data class Built(
            val entries: List<IndexEntry>,
            val sortedBy: Ordering,
        ) : VolumeIndexResult

        /**
         * 部分建成：可索引条目已入 [entries]，未命中 / 键缺失 / 正条缺失的词条列入 [dropped]；
         * [reason] 说明缺口性质，调用方不得把本态解释为全量建成。
         */
        data class PartiallyBuilt(
            val entries: List<IndexEntry>,
            val dropped: List<DroppedTerm>,
            val reason: String,
        ) : VolumeIndexResult

        /**
         * 歧义：别名跨正条冲突、同身份键排序键冲突、同名不同人缺消歧依据；[entries] 并列
         * 已可解析条目，须上层补消歧依据 / 词典修正后再建索引，禁止任选一条直接定位。
         */
        data class Ambiguous(val entries: List<IndexEntry>) : VolumeIndexResult

        /**
         * 数据不足 / 输入非法：词典空、正文与批注全空等输入残缺；本态不猜默认索引、不静默兜底。
         */
        data class InsufficientData(val reason: String) : VolumeIndexResult
    }

    /** 身份键与正条组合的内部键分隔符；避免正条文本自带分隔符撞键。 */
    private const val ID_SEPARATOR: String = "§"

    /**
     * 一次性建成卷内索引：词典校验 → 别名归并 → 位置聚合 → 同名 / 冲突判定 → 排序收口。
     *
     * 纯函数：不读时钟、不抛运行时异常、不就地改动入参列表；同输入两次调用结果一致。
     *
     * @param dictionary 调用方传入的词典；空表落 [VolumeIndexResult.InsufficientData]。
     * @param chapters 章节正文片段表；与 [annotations] 同时为空落数据不足。
     * @param annotations 批注片段表；默认空表，纯正文索引。
     * @param ordering 排序口径；默认拼音首字母序。
     */
    fun build(
        dictionary: List<DictEntry>,
        chapters: List<ChapterChunk>,
        annotations: List<AnnotationHit> = emptyList(),
        ordering: Ordering = Ordering.PINYIN,
    ): VolumeIndexResult {
        // 前置闸一：词典空，无词条可建索引。
        if (dictionary.isEmpty()) {
            return VolumeIndexResult.InsufficientData("词典为空，无词条可建卷内索引")
        }
        // 前置闸二：正文与批注全空，无出现位置可聚合。
        if (chapters.isEmpty() && annotations.isEmpty()) {
            return VolumeIndexResult.InsufficientData("正文与批注均为空，无出现位置可聚合")
        }

        val dropped = mutableListOf<DroppedTerm>()
        val heads = dictionary.filter { it.aliasOf == null }
        val aliasRecords = dictionary.filter { it.aliasOf != null }

        // 正条登记表：正条 trim 文本 -> 正条记录列表（同名不同人允许多条）。
        val headRegistry = heads.groupBy { it.head.trim() }

        // 别名归并表：目标正条 -> 别名串列表；仅收正条存在的别名记录。
        val aliasMerges = mutableMapOf<String, MutableList<String>>()

        // 正条缺失闸：别名记录指向的正条未在词典登记，整条别名留痕丢弃，不猜归属。
        aliasRecords.forEach { alias ->
            val target = alias.aliasOf?.trim().orEmpty()
            if (target.isEmpty() || target !in headRegistry) {
                dropped.add(
                    DroppedTerm(
                        label = alias.head.trim(),
                        reason = "别名「${alias.head.trim()}」指向的正条「$target」未在词典登记，正条缺失",
                    ),
                )
            } else {
                aliasMerges.getOrPut(target) { mutableListOf() }.add(alias.head.trim())
            }
        }

        // 冲突闸一：同一身份键（正条 + personId）重复登记且类别 / 排序键不一致，判两套口径冲突。
        val identityGroups = heads.groupBy { identityKey(it.head.trim(), it.personId) }
        val conflictIdentities = mutableListOf<String>()
        identityGroups.forEach { (key, records) ->
            if (records.size > 1 && records.hasConflict()) conflictIdentities.add(key)
        }

        // 冲突闸二：同一别名串被两个不同正条下辖（含正条自挂别名与独立别名记录两路），归属不可唯一，判歧义。
        val aliasToHeads = mutableMapOf<String, MutableSet<String>>()
        heads.forEach { entry ->
            val headText = entry.head.trim()
            entry.aliases.forEach { alias ->
                val normalized = alias.trim()
                if (normalized.isNotEmpty()) {
                    aliasToHeads.getOrPut(normalized) { mutableSetOf() }.add(headText)
                }
            }
        }
        aliasMerges.forEach { (target, aliases) ->
            aliases.forEach { alias ->
                aliasToHeads.getOrPut(alias) { mutableSetOf() }.add(target)
            }
        }
        val crossHeadAliases = aliasToHeads.filterValues { it.size > 1 }

        if (conflictIdentities.isNotEmpty() || crossHeadAliases.isNotEmpty()) {
            val resolved = resolveEntries(headRegistry, aliasMerges, chapters, annotations)
            return VolumeIndexResult.Ambiguous(entries = resolved)
        }

        // 同名不同人闸：同正条文本多条身份记录，缺消歧依据者判歧义，不替上层任选一人。
        val ambiguousNames = headRegistry.filter { (_, records) ->
            records.size > 1 && records.any { it.disambiguation.isNullOrBlank() }
        }
        if (ambiguousNames.isNotEmpty()) {
            val resolved = resolveEntries(headRegistry, aliasMerges, chapters, annotations)
            return VolumeIndexResult.Ambiguous(entries = resolved)
        }

        val entries = resolveEntries(headRegistry, aliasMerges, chapters, annotations)

        // 词条 0 次丢弃：聚合后无任何出现位置的正条留痕入 dropped，不进索引页。
        val hitEntries = entries.filter { it.occurrenceCount > 0 }
        val zeroEntries = entries.filter { it.occurrenceCount == 0 }
        zeroEntries.forEach { entry ->
            dropped.add(DroppedTerm(label = entry.head, reason = "词条「${entry.head}」在正文与批注中出现 0 次，未入索引"))
        }

        // 笔画缺失闸：笔画序下笔画数据缺失的条目不进本序，列入 dropped；其余条目照常排序。
        val strokeMissing = if (ordering == Ordering.STROKE) {
            hitEntries.filter { it.strokeCount == null }
        } else {
            emptyList()
        }
        strokeMissing.forEach { entry ->
            dropped.add(
                DroppedTerm(
                    label = entry.head,
                    reason = "词条「${entry.head}」笔画数据缺失，不进笔画序索引",
                ),
            )
        }
        val kept = hitEntries.filter { it.strokeCount != null || ordering != Ordering.STROKE }

        val sorted = sortEntries(kept, ordering)
        return if (dropped.isEmpty()) {
            VolumeIndexResult.Built(entries = sorted, sortedBy = ordering)
        } else {
            VolumeIndexResult.PartiallyBuilt(
                entries = sorted,
                dropped = dropped,
                reason = "有 ${dropped.size} 条词条未入索引（0 次命中 / 键缺失 / 正条缺失），其余条目已入索引",
            )
        }
    }

    /**
     * 聚合各正条出现位置并冻结为 [IndexEntry]；别名位置并入正条，别名表留痕（含正条自挂
     * 别名与独立别名记录并入两路）。同名不同人逐条建条目，消歧依据随条目带出。
     */
    private fun resolveEntries(
        headRegistry: Map<String, List<DictEntry>>,
        aliasMerges: Map<String, List<String>>,
        chapters: List<ChapterChunk>,
        annotations: List<AnnotationHit>,
    ): List<IndexEntry> {
        val out = mutableListOf<IndexEntry>()
        headRegistry.forEach { (headText, records) ->
            records.forEach { record ->
                val ownAliases = record.aliases.map { it.trim() }.filter { it.isNotEmpty() }
                val mergedAliases = aliasMerges[headText].orEmpty()
                val aliases = (ownAliases + mergedAliases).distinct()
                val terms = listOf(headText) + aliases
                val occurrences = mutableListOf<Occurrence>()
                terms.forEach { term ->
                    occurrences += collectOccurrences(term, chapters, annotations)
                }
                occurrences.sortWith(compareBy({ it.anchor }, { it.charOffset }))
                out.add(
                    IndexEntry(
                        head = headText,
                        kind = record.kind,
                        personId = record.personId,
                        aliases = aliases,
                        disambiguation = record.disambiguation,
                        occurrences = occurrences,
                        occurrenceCount = occurrences.size,
                        pinyinFirst = record.pinyinFirst,
                        strokeCount = record.strokeCount,
                    ),
                )
            }
        }
        return out
    }

    /** 在正文与批注片段内收集某词条全部子串命中；空词条直接返回空表。 */
    private fun collectOccurrences(
        term: String,
        chapters: List<ChapterChunk>,
        annotations: List<AnnotationHit>,
    ): List<Occurrence> {
        if (term.isBlank()) return emptyList()
        val out = mutableListOf<Occurrence>()
        chapters.forEach { chunk ->
            var idx = chunk.text.indexOf(term)
            while (idx >= 0) {
                out.add(Occurrence(anchor = chunk.anchor, charOffset = idx, source = SourceKind.TEXT))
                idx = chunk.text.indexOf(term, idx + term.length)
            }
        }
        annotations.forEach { ann ->
            var idx = ann.text.indexOf(term)
            while (idx >= 0) {
                out.add(
                    Occurrence(
                        anchor = ann.anchor,
                        charOffset = ann.offset + idx,
                        source = SourceKind.ANNOTATION,
                    ),
                )
                idx = ann.text.indexOf(term, idx + term.length)
            }
        }
        return out
    }

    /** 按口径排序：拼音序先首字母后正条再身份键；笔画序先笔画数后正条再身份键；键缺失按各口径兜底规则收口。 */
    private fun sortEntries(entries: List<IndexEntry>, ordering: Ordering): List<IndexEntry> {
        val comparator: Comparator<IndexEntry> = when (ordering) {
            Ordering.PINYIN -> compareBy(
                { it.pinyinFirst ?: it.head.firstOrNull()?.toString().orEmpty() },
                { it.head },
                { it.personId },
            )
            Ordering.STROKE -> compareBy(
                { it.strokeCount ?: 0 },
                { it.head },
                { it.personId },
            )
        }
        return entries.sortedWith(comparator)
    }

    /** 身份键：正条 + personId 组合，用于重复登记冲突判定；分隔符保证两段不串键。 */
    private fun identityKey(head: String, personId: String): String = "$head$ID_SEPARATOR$personId"

    /** 重复登记记录间是否存在类别 / 拼音键 / 笔画键不一致（两套排序口径冲突判据）。 */
    private fun List<DictEntry>.hasConflict(): Boolean {
        val kinds = map { it.kind }.distinct()
        val pinyins = map { it.pinyinFirst }.distinct()
        val strokes = map { it.strokeCount }.distinct()
        return kinds.size > 1 || pinyins.size > 1 || strokes.size > 1
    }
}
