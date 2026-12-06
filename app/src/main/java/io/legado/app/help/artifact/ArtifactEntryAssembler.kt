package io.legado.app.help.artifact

/**
 * 名物条目详情装配（纯 JVM，A 段纯新增；只装配结构，不联网、不扫库表、不做检索与推断）。
 *
 * ## 职责边界（与相邻契约的分工，防重复造轮子）
 *
 * - W58 [ArtifactSuggestContract]：负责搜索 / 录入框的**输入建议与纠错**（前缀 / 归一 / 编辑距离近似命中）；本层不纠错、不召回候选，只消费已定下来的条目快照。
 * - W77 [ArtifactGraphQuery]：负责已登记关系边上的**路径查询与邻居聚合**（BFS 最短路、按类型分桶）；本层不走图、不算跳数、不重推关系，只把回传的相关条目引用排成详情块。
 * - 本层唯一职责：把散落信息（正名 / 别名 / 类目 / 出处首见章 / 出现次数 / 相关条目 / 批注）装成**详情区块序列**——每块给标题、条目数、是否为空、空时兜底文案；某项来源缺失只标该块并记原因，不让整条详情失败。
 *
 * ## 块序列口径
 *
 * 固定五块：概览 → 出处 → 关系 → 出现 → 批注。非空块在前、空块在后，同位次按固定五块序；同快照两次装配逐块一致（确定性，不依赖哈希序）。总块数超上限时合并次要块进「其他」块，不丢报数。
 *
 * 纯 JVM：不 import Android / Compose / ui 包；边界全部进 sealed 结果，禁 null 兜底、
 * 禁静默降级、禁空白态。
 */
object ArtifactEntryAssembler {

    /**
     * 详情块默认上限：固定五块（概览 / 出处 / 关系 / 出现 / 批注）整版承载，非空块数超过此值时，
     * 概览之外的次要块按固定次序合并进「其他」合并块；调用方可显式传入更小上限触发折叠。
     * 合并是展示层折叠，不是数据丢弃。
     */
    const val DEFAULT_MAX_BLOCKS: Int = 5

    /**
     * 相关条目硬上限：快照内相关引用超出此数视为上层坏数据（关系清单未截断就灌入），
     * 显式拒绝而不是在装配层静默截断；装配层只做结构整理，不替上层裁剪关系集。
     */
    const val MAX_RELATED_ENTRIES: Int = 20

    /** 出处块空态兜底文案：未登记首见章时详情页展示，不猜篇目。 */
    const val FALLBACK_PROVENANCE: String = "暂无出处记载"

    /** 关系块空态兜底文案：无已登记相关条目时展示。 */
    const val FALLBACK_RELATIONS: String = "暂无相关条目"

    /** 出现块空态兜底文案：未检出 / 未统计出现次数时展示。 */
    const val FALLBACK_OCCURRENCE: String = "未检出正文出现记录"

    /** 批注块空态兜底文案：无批注时展示。 */
    const val FALLBACK_ANNOTATIONS: String = "暂无批注"

    /**
     * 装配入口。
     *
     * @param snapshot 条目散落信息快照（只读注入；本层不回查库表、不联网）。
     * @param maxBlocks 非空块展示上限；≤0 属上层参数错误，走 [ArtifactEntryAssembly.InsufficientData]。
     * @return 四态封闭结论，见 [ArtifactEntryAssembly]。
     */
    fun assemble(
        snapshot: ArtifactEntrySnapshot,
        maxBlocks: Int = DEFAULT_MAX_BLOCKS,
    ): ArtifactEntryAssembly {
        // ① 块上限越界：≤0 没有可承载任何块的语义，属参数错误，先于数据校验拦截。
        if (maxBlocks <= 0) {
            return ArtifactEntryAssembly.InsufficientData(
                "块上限必须 ≥1，实际为 $maxBlocks",
            )
        }

        val primaryName = snapshot.primaryName.trim()

        // ② 正名空 / 纯空白：正名是详情页锚点，无名可立，整条拒绝并带定位，不拿别名冒充正名。
        if (primaryName.isEmpty()) {
            return ArtifactEntryAssembly.InsufficientData(
                "正名为空：条目快照缺正名，无法装配详情",
            )
        }

        // ③ 出现次数为负：负次数会反向压制条目，属上层坏数据，显式拒绝。
        if (snapshot.occurrenceCount < 0) {
            return ArtifactEntryAssembly.InsufficientData(
                "正文出现次数为负：${snapshot.occurrenceCount}，出现次数不得为负",
            )
        }

        val related = dedupeBy(snapshot.relatedEntries) { it.entryId }

        // ④ 相关条目超上限：硬上限是上层清单的截断闸；超界属快照未裁剪，拒绝而非装配层硬砍。
        if (related.size > MAX_RELATED_ENTRIES) {
            return ArtifactEntryAssembly.InsufficientData(
                "相关条目超出上限：${related.size} 条，超出 $MAX_RELATED_ENTRIES 条上界，" +
                    "须上层先截断关系清单",
            )
        }

        val aliases = dedupeBy(snapshot.aliases.map { it.trim() }) { it }
            .filter { it.isNotEmpty() }
        val annotations = dedupeBy(snapshot.annotations.map { it.trim() }) { it }
            .filter { it.isNotEmpty() }
        val chapter = snapshot.firstSeenChapter?.trim().orEmpty()
        val taxonomy = snapshot.taxonomy

        // ⑤ 来源全缺：除正名外别名 / 类目 / 出处 / 关系 / 出现 / 批注全部为空，
        // 条目只剩一个裸名，详情无任何可立块的信息，整条拒绝而不是出一排空态块。
        val secondaryMissing = chapter.isEmpty() &&
            related.isEmpty() &&
            snapshot.occurrenceCount <= 0 &&
            annotations.isEmpty() &&
            aliases.isEmpty() &&
            taxonomy == null
        if (secondaryMissing) {
            return ArtifactEntryAssembly.InsufficientData(
                "来源全缺：除正名「$primaryName」外无别名 / 类目 / 出处 / 关系 / 出现 / 批注任一信息",
            )
        }

        // 逐块装配：每块独立判定在位 / 缺失，单块缺不拖垮其余块。
        val blocks = listOf(
            buildOverviewBlock(primaryName, aliases, taxonomy),
            buildProvenanceBlock(chapter),
            buildRelationsBlock(related),
            buildOccurrenceBlock(snapshot.occurrenceCount),
            buildAnnotationsBlock(annotations),
        )

        val filled = blocks.filter { !it.isEmpty }
        val missing = blocks.filter { it.isEmpty }.map { it.kind }

        // ⑥ 块数超上限：非空块超过上限时，按保留优先级取前 maxBlocks 块，其余并入「其他」合并块。
        if (filled.size > maxBlocks) {
            val byRetention = filled.sortedBy { RETENTION_ORDER.indexOf(it.kind) }
            val kept = byRetention.take(maxBlocks)
            val merged = byRetention.drop(maxBlocks)
            val mergedBlock = DetailBlock(
                kind = ArtifactBlockKind.MERGED,
                title = "其他",
                itemCount = merged.sumOf { it.itemCount },
                isEmpty = false,
                fallbackText = null,
                missingReason = null,
                lines = merged.flatMap { block -> block.lines },
            )
            val collapsedBlocks = (kept + mergedBlock)
                .sortedWith(BLOCK_ORDER_COMPARATOR)
            return ArtifactEntryAssembly.Collapsed(
                blocks = collapsedBlocks,
                reason = "非空块 ${filled.size} 个超出上限 $maxBlocks，" +
                    "次要块 ${merged.joinToString("、") { it.title }} 已合并入「其他」",
            )
        }

        // ⑦ 部分缺失：有块在位、有块缺失，缺失块带兜底文案与原因，整体进 PartialAssembled。
        if (missing.isNotEmpty()) {
            return ArtifactEntryAssembly.PartialAssembled(
                blocks = orderBlocks(blocks),
                missing = missing,
                reason = "缺失块：${missing.joinToString("、") { it.title }}",
            )
        }

        // ⑧ 五块齐全：Assembled，filled 为非空块计数。
        return ArtifactEntryAssembly.Assembled(
            blocks = orderBlocks(blocks),
            filled = filled.size,
        )
    }

    // ---- 内部实现 ----

    /** 折叠保留优先级：核心事实（概览 / 出处 / 出现）先于关系回链与批注；与展示块序不是同一套口径。 */
    private val COLLAPSE_KEEP_RANK = listOf(
        ArtifactBlockKind.OVERVIEW,
        ArtifactBlockKind.PROVENANCE,
        ArtifactBlockKind.OCCURRENCE,
        ArtifactBlockKind.RELATIONS,
        ArtifactBlockKind.ANNOTATIONS,
    )

    /** 块排序比较器：非空块在前；同位次内按固定五块序（概览 → 出处 → 关系 → 出现 → 批注）。 */
    private val BLOCK_ORDER_COMPARATOR = compareByDescending<DetailBlock> { !it.isEmpty }
        .thenBy { it.kind.ordinal }

    /** 超上限折叠时的保留优先级：概览 → 出处 → 出现记录 → 相关条目 → 批注；靠后的块先并入合并块。 */
    private val RETENTION_ORDER = listOf(
        ArtifactBlockKind.OVERVIEW,
        ArtifactBlockKind.PROVENANCE,
        ArtifactBlockKind.OCCURRENCE,
        ArtifactBlockKind.RELATIONS,
        ArtifactBlockKind.ANNOTATIONS,
    )

    /** 固定五块序排序；空块排后，非空块之间次序不变。 */
    private fun orderBlocks(blocks: List<DetailBlock>): List<DetailBlock> =
        blocks.sortedWith(BLOCK_ORDER_COMPARATOR)

    /** 概览块：正名必在位（入口已校验非空）；别名、类目为可选副信息，缺一项不判整块空。 */
    private fun buildOverviewBlock(
        primaryName: String,
        aliases: List<String>,
        taxonomy: ArtifactTaxonomy?,
    ): DetailBlock {
        val lines = buildList {
            add("正名：$primaryName")
            if (aliases.isNotEmpty()) add("别名：${aliases.joinToString("、")}")
            if (taxonomy != null) add("类目：${taxonomy.wire}")
        }
        return DetailBlock(
            kind = ArtifactBlockKind.OVERVIEW,
            title = ArtifactBlockKind.OVERVIEW.title,
            itemCount = lines.size,
            isEmpty = false,
            fallbackText = null,
            missingReason = null,
            lines = lines,
        )
    }

    /** 出处块：首见章缺失时整块为空，兜底文案 + 缺失原因并列给出，供展示层与审计层分别回读。 */
    private fun buildProvenanceBlock(chapter: String): DetailBlock {
        if (chapter.isEmpty()) {
            return DetailBlock(
                kind = ArtifactBlockKind.PROVENANCE,
                title = ArtifactBlockKind.PROVENANCE.title,
                itemCount = 0,
                isEmpty = true,
                fallbackText = FALLBACK_PROVENANCE,
                missingReason = "未登记首见章节",
                lines = emptyList(),
            )
        }
        return DetailBlock(
            kind = ArtifactBlockKind.PROVENANCE,
            title = ArtifactBlockKind.PROVENANCE.title,
            itemCount = 1,
            isEmpty = false,
            fallbackText = null,
            missingReason = null,
            lines = listOf("首见：$chapter"),
        )
    }

    /** 关系块：相关条目按 entryId 确定性排序；空清单走兜底文案分支。 */
    private fun buildRelationsBlock(related: List<RelatedEntryRef>): DetailBlock {
        if (related.isEmpty()) {
            return DetailBlock(
                kind = ArtifactBlockKind.RELATIONS,
                title = ArtifactBlockKind.RELATIONS.title,
                itemCount = 0,
                isEmpty = true,
                fallbackText = FALLBACK_RELATIONS,
                missingReason = "无已登记相关条目",
                lines = emptyList(),
            )
        }
        val ordered = related.sortedWith(compareBy({ it.entryId }, { it.displayName }))
        return DetailBlock(
            kind = ArtifactBlockKind.RELATIONS,
            title = ArtifactBlockKind.RELATIONS.title,
            itemCount = ordered.size,
            isEmpty = false,
            fallbackText = null,
            missingReason = null,
            lines = ordered.map { ref ->
                val relation = ref.relation?.trim().orEmpty()
                if (relation.isEmpty()) "· ${ref.displayName}（${ref.entryId}）"
                else "· ${ref.displayName}（${ref.entryId}，$relation）"
            },
        )
    }

    /** 出现块：次数 >0 记在位；=0 视为未检出（次数负值守卫已在入口拦截）。 */
    private fun buildOccurrenceBlock(count: Int): DetailBlock {
        if (count <= 0) {
            return DetailBlock(
                kind = ArtifactBlockKind.OCCURRENCE,
                title = ArtifactBlockKind.OCCURRENCE.title,
                itemCount = 0,
                isEmpty = true,
                fallbackText = FALLBACK_OCCURRENCE,
                missingReason = "未统计正文出现次数或检出为 0",
                lines = emptyList(),
            )
        }
        return DetailBlock(
            kind = ArtifactBlockKind.OCCURRENCE,
            title = ArtifactBlockKind.OCCURRENCE.title,
            itemCount = count,
            isEmpty = false,
            fallbackText = null,
            missingReason = null,
            lines = listOf("正文出现 $count 次"),
        )
    }

    /** 批注块：批注按快照顺序去重保留；空清单走兜底文案分支。 */
    private fun buildAnnotationsBlock(annotations: List<String>): DetailBlock {
        if (annotations.isEmpty()) {
            return DetailBlock(
                kind = ArtifactBlockKind.ANNOTATIONS,
                title = ArtifactBlockKind.ANNOTATIONS.title,
                itemCount = 0,
                isEmpty = true,
                fallbackText = FALLBACK_ANNOTATIONS,
                missingReason = "无批注",
                lines = emptyList(),
            )
        }
        return DetailBlock(
            kind = ArtifactBlockKind.ANNOTATIONS,
            title = ArtifactBlockKind.ANNOTATIONS.title,
            itemCount = annotations.size,
            isEmpty = false,
            fallbackText = null,
            missingReason = null,
            lines = annotations.map { "批注：$it" },
        )
    }

    /** 按键去重并保留首见顺序；键重复的条目不重复进块，避免同名注记撑爆清单。 */
    private fun <T> dedupeBy(items: List<T>, key: (T) -> String): List<T> {
        val seen = LinkedHashSet<String>()
        val out = mutableListOf<T>()
        for (item in items) {
            val k = key(item)
            if (seen.add(k)) out += item
        }
        return out
    }
}

/**
 * 条目散落信息注入快照（一行名物详情的全部待装配原料；本层不回查库表、不联网补字段）。
 *
 * @param id 条目主键；装配层只回读用于关系条目回链，不做登记校验。
 * @param primaryName 正名；空白由入口拒绝。
 * @param aliases 别名 / 异称清单；空列表表达「未登记别名」。
 * @param taxonomy 基线类目；null 表达类目未知，概览块不猜默认类目。
 * @param firstSeenChapter 出处首见章（篇目 / 回目原文）；null 表达未登记，出处块标缺失。
 * @param occurrenceCount 正文出现次数；负由入口拒绝，0 视为未检出。
 * @param relatedEntries 相关条目引用清单；超出 [ArtifactEntryAssembler.MAX_RELATED_ENTRIES] 拒绝。
 * @param annotations 批注清单；空列表表达无批注。
 */
data class ArtifactEntrySnapshot(
    val id: String,
    val primaryName: String,
    val aliases: List<String>,
    val taxonomy: ArtifactTaxonomy?,
    val firstSeenChapter: String?,
    val occurrenceCount: Int,
    val relatedEntries: List<RelatedEntryRef>,
    val annotations: List<String>,
)

/**
 * 相关条目引用：只挂回链标识 + 展示名 + 关系注记；不走 W77 图谱重查路径。
 *
 * @param entryId 关联条目主键，供详情页一级跳转回链。
 * @param displayName 关联条目正名，界面展示以此为准。
 * @param relation 关系注记（如「持有物」「同地」）；null 表达关系未注记，成句不猜关系词。
 */
data class RelatedEntryRef(
    val entryId: String,
    val displayName: String,
    val relation: String?,
)

/**
 * 详情块类型；固定五块序由 [ordinal] 承载排序，合并块 [MERGED] 只在超上限折叠时出现。
 *
 * @param title 中文块标题，详情页分区标题以此为准。
 */
enum class ArtifactBlockKind(
    /** 中文块标题，对外展示主名。 */
    val title: String,
) {
    /** 概览块：正名 / 别名 / 类目。 */
    OVERVIEW("概览"),

    /** 出处块：首见章节。 */
    PROVENANCE("出处"),

    /** 关系块：相关条目引用。 */
    RELATIONS("相关条目"),

    /** 出现块：正文出现次数。 */
    OCCURRENCE("出现"),

    /** 批注块：批注清单。 */
    ANNOTATIONS("批注"),

    /** 合并块：超上限折叠时收纳次要块，不承载独立来源。 */
    MERGED("其他"),
}

/**
 * 一个已装配详情块：标题 / 计数 / 空态标志 / 兜底文案 / 缺失原因 / 已渲染行。
 *
 * @param kind 块类型，决定分区标题与后续视图绑定口径。
 * @param title 块标题（与 [ArtifactBlockKind.title] 对齐，留字段供上层覆写展示名）。
 * @param itemCount 条目数；空块为 0，出现块为次数原值。
 * @param isEmpty 块是否为空：true 时 [fallbackText] 与 [missingReason] 必有值。
 * @param fallbackText 空态兜底展示文案；非空块为 null。
 * @param missingReason 来源缺失原因；来源在位为 null。
 * @param lines 已渲染成行的块内容；空块为空列表。
 */
data class DetailBlock(
    val kind: ArtifactBlockKind,
    val title: String,
    val itemCount: Int,
    val isEmpty: Boolean,
    val fallbackText: String?,
    val missingReason: String?,
    val lines: List<String>,
)

/**
 * 装配结论（sealed 四态）：五种出口一一对应一条边界分支，禁 null、禁裸抛、禁静默降级。
 */
sealed interface ArtifactEntryAssembly {

    /**
     * 五块齐全：[blocks] 为定序块序列，[filled] 为非空块计数。
     */
    data class Assembled(
        val blocks: List<DetailBlock>,
        val filled: Int,
    ) : ArtifactEntryAssembly

    /**
     * 部分缺失：在位块照常装配，[missing] 为缺失块类型清单，[reason] 记缺失口径；
     * 缺失块在 [blocks] 内带兜底文案与原因，不单列丢弃。
     */
    data class PartialAssembled(
        val blocks: List<DetailBlock>,
        val missing: List<ArtifactBlockKind>,
        val reason: String,
    ) : ArtifactEntryAssembly

    /**
     * 超上限折叠：非空块数超 [ArtifactEntryAssembler.DEFAULT_MAX_BLOCKS] 量级上限，
     * 次要块并入「其他」合并块；[reason] 记被合并块与合并口径。
     */
    data class Collapsed(
        val blocks: List<DetailBlock>,
        val reason: String,
    ) : ArtifactEntryAssembly

    /**
     * 数据 / 参数不足：正名空、来源全缺、块上限 ≤0、出现次数负、相关条目超上限；
     * [reason] 非空，带定位口径。
     */
    data class InsufficientData(
        val reason: String,
    ) : ArtifactEntryAssembly
}
