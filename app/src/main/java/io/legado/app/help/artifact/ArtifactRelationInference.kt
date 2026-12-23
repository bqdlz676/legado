package io.legado.app.help.artifact

/**
 * 名物条目间「关联推理 + 同名消歧」纯函数（A 段写码期纯新增；W08 [ArtifactTaxonomy]、
 * W19 [ArtifactAssetIndex]、W25 [ArtifactCitationCheck] 只读参考，不反向写回既有契约）。
 *
 * 条目数据由调用方以注入只读快照 [ArtifactRelationEntry] 传入；本层不内置种子表、不扫库表、
 * 不联网。四类关联：[RelationKind.SAME_REF] 同指 / [RelationKind.HYPERNYM] 上下位 /
 * [RelationKind.CO_OCCURRENCE] 共现 / [RelationKind.CITATION] 引证。结果四态 sealed，
 * 禁 null 兜底、禁静默降级。纯 JVM：不 import Android / Compose / ui 包。
 */

/** 关联四类；wire 为对外展示名。[ORDERED] 固定分桶顺序，避免各分支顺序漂移。 */
enum class RelationKind(
    /** 中文展示名，展示与理由清单以此为准。 */
    val wire: String,
) {
    /** 同指：两条目指向同一实体（别名互含 / 共享出处）。 */
    SAME_REF("同指"),

    /** 上下位：类目层级链呈父 → 子前缀关系。 */
    HYPERNYM("上下位"),

    /** 共现：条目在同一批段落标识下并存。 */
    CO_OCCURRENCE("共现"),

    /** 引证：一条目引证名清单指向另一条目。 */
    CITATION("引证"),
    ;

    companion object {
        /** 四类固定顺序；分桶遍历与缺类清单按此序。 */
        val ORDERED: List<RelationKind> = entries.toList()
    }
}

/**
 * 关联方向：[A_TO_B] 参照条目 A 指向 / 上位 B；[B_TO_A] 反向；[MUTUAL] 两侧对称。
 */
enum class RelationDirection { A_TO_B, B_TO_A, MUTUAL }

/**
 * 出处引用（书名 + 篇名两层）。引文回源校验归 W25，本层只做书 / 篇重合比对，不重复实现。
 */
data class ArtifactSourceRef(
    /** 书名；允许带《》，比对前统一剥除并 trim。 */
    val bookTitle: String,
    /** 篇名 / 卷次；跨卷标记不展开，逐字比归一后串。 */
    val chapter: String,
)

/**
 * 关联推理输入条目（注入快照一行；多出处 / 多段落全量保留，不取首条）。
 *
 * @param entryName 正名；同指主名以此为准，别名不塞进本字段。
 * @param aliases 别名 / 异称；空列表表达「未登记别名」，不与空串别名混用。
 * @param taxonomy 基线类目；null 表达类目未知，上下位分支不得据此推断。
 * @param categoryChain 层级链（父 → 子）；空列表表达层级未登记，不补默认根节点。
 * @param sources 出处列表；来源冲突不取首条。
 * @param coParagraphs 共现段落标识（段号 / 篇目锚点）；两条目共有即共现证据。
 * @param referencedNames 引证指向的正名 / 别名清单；供引证方向判定，默认空列表。
 */
data class ArtifactRelationEntry(
    val entryName: String,
    val aliases: List<String>,
    val taxonomy: ArtifactTaxonomy?,
    val categoryChain: List<ArtifactTaxonomy>,
    val sources: List<ArtifactSourceRef>,
    val coParagraphs: List<String>,
    val referencedNames: List<String> = emptyList(),
)

/** 单条证据：类型 + 强度分 + 一句可回读依据；权重阈值集中在入口对象常量区。 */
data class RelationEvidence(
    val kind: RelationKind,
    val score: Int,
    val note: String,
)

/** 单条关联结论：类型 + 方向 + 支撑证据；关系与证据分层，便于逐条展示强弱。 */
data class InferredRelation(
    val kind: RelationKind,
    val direction: RelationDirection,
    val evidence: List<RelationEvidence>,
)

/** 消歧候选：条目原样回读 + 累加证据分 + 命中理由清单；并列与矛盾理由也进本清单。 */
data class DisambiguationCandidate(
    val entry: ArtifactRelationEntry,
    val score: Int,
    val reasons: List<String>,
)

/**
 * 关联推理 / 消歧结论；四类边界各占一个分支，不返回 null、不取首条、不用近似命中冒充 Inferred。
 */
sealed interface ArtifactRelationResult {

    /** 证据成立：[relations] 按四类固定顺序归桶，[evidence] 逐条证据（强度降序）。 */
    data class Inferred(
        val relations: List<InferredRelation>,
        val evidence: List<RelationEvidence>,
    ) : ArtifactRelationResult

    /**
     * 消歧失败：[candidates] 保留候选（受上限截断），[reasons] 记失败依据；
     * [totalCandidateCount] 为未截断前候选总数，截断只影响展示清单，不改变报数。
     */
    data class Ambiguous(
        val candidates: List<DisambiguationCandidate>,
        val reasons: List<String>,
        val totalCandidateCount: Int,
    ) : ArtifactRelationResult

    /** 无任何共同证据：出处 / 段落 / 别名 / 层级 / 引证逐项不重合。 */
    data object Unrelated : ArtifactRelationResult

    /** 数据不足：正名为空 / 候选池为空等快照残缺；区别于「有数据但判无关」。 */
    data class InsufficientData(val reason: String) : ArtifactRelationResult
}

/**
 * 关联推理纯函数入口；无状态、无 IO，全部判定基于注入快照。
 * 权重、阈值、候选上限集中在本对象常量区，改口径只改这里并回读 KDoc 依据。
 */
object ArtifactRelationInference {

    /** 别名互含同指分：同一性最强信号之一，与共享出处同权。 */
    const val SCORE_ALIAS_IDENTITY: Int = 3

    /** 共享出处同指分：书 + 篇两层重合基本锁定同一文献语境，与别名互含同权。 */
    const val SCORE_SHARED_SOURCE: Int = 3

    /** 共现段落分：同段并存语境相邻，但不足以单独证明同一实体，权重低于出处与别名。 */
    const val SCORE_SHARED_PARAGRAPH: Int = 2

    /** 层级上下位分：前缀是弱语义证据（同族不同物常见），只作辅助关联。 */
    const val SCORE_CHAIN_PREFIX: Int = 1

    /** 引证关系分：显式指向，但被引对象未必同族，权重居中。 */
    const val SCORE_CITATION: Int = 2

    /**
     * 消歧接受同指的最低总分。单条共现（2）或层级（1）不足以判同实体；
     * 达 3 分（别名互含或共享出处之一成立）才允许落 Inferred。
     */
    const val MIN_IDENTITY_SCORE: Int = 3

    /**
     * Ambiguous 清单保留候选上限。超出部分不丢弃报数：清单截断，[ArtifactRelationResult.Ambiguous.totalCandidateCount] 报总数。
     */
    const val MAX_AMBIGUOUS_CANDIDATES: Int = 3

    /**
     * 条目对条目关联推理。顺序：正名残缺 → InsufficientData；收集五类证据（空别名 / 类目未知
     * 显式跳过并记依据）；身份信号成立但出处互不重合、类目相左且无共现 → 出处矛盾 Ambiguous；
     * 有正分证据 → Inferred；逐项不重合 → Unrelated。
     */
    fun infer(a: ArtifactRelationEntry, b: ArtifactRelationEntry): ArtifactRelationResult {
        // 正名残缺：没有可比对主体，不猜名、不查索引，走数据不足。
        if (a.entryName.isBlank() || b.entryName.isBlank()) {
            return ArtifactRelationResult.InsufficientData("条目正名存在空串，无法比对关联")
        }

        val evidence = mutableListOf<RelationEvidence>()
        val skipped = mutableListOf<Pair<RelationKind, String>>()
        var hypernymDirection: RelationDirection? = null

        // 别名同指：两侧别名集皆为空才显式跳过本路证据；单侧空别名时正名 ↔ 别名互含仍可命中，
        // 不把正名当别名误跳过。
        if (a.aliases.isEmpty() && b.aliases.isEmpty()) {
            skipped += RelationKind.SAME_REF to "别名集为空，未参与同指判定"
        }

        // 正名 / 别名互含命中：与共享出处同权的身份信号，主推理路径挂 SAME_REF 证据
        // （消歧打分路径已有同一口径，此处补齐主路径漏挂的一路）。
        nameOrAliasHit(a, b)?.let { hit ->
            evidence += RelationEvidence(
                RelationKind.SAME_REF,
                SCORE_ALIAS_IDENTITY,
                "正名 / 别名互含：$hit",
            )
        }

        // 共享出处：归一后书 + 篇两层重合逐条保留。
        val sharedSources = sharedSources(a.sources, b.sources)
        if (sharedSources.isNotEmpty()) {
            evidence += RelationEvidence(
                RelationKind.SAME_REF,
                SCORE_SHARED_SOURCE * sharedSources.size,
                "共享出处 ${sharedSources.size} 处：" + sharedSources.joinToString("、") { it.bookTitle },
            )
        }

        // 共现段落：段落标识集合重合。
        val sharedParagraphs = sharedParagraphs(a.coParagraphs, b.coParagraphs)
        if (sharedParagraphs.isNotEmpty()) {
            evidence += RelationEvidence(
                RelationKind.CO_OCCURRENCE,
                SCORE_SHARED_PARAGRAPH * sharedParagraphs.size,
                "共现段落 ${sharedParagraphs.size} 处：" + sharedParagraphs.joinToString("、"),
            )
        }

        // 上下位：类目未知或层级链未登记，显式跳过本路证据。
        if (a.taxonomy == null || b.taxonomy == null) {
            skipped += RelationKind.HYPERNYM to "类目未知，上下位分支未参与判定"
        } else if (a.categoryChain.isEmpty() || b.categoryChain.isEmpty()) {
            skipped += RelationKind.HYPERNYM to "类目层级链未登记，上下位分支未参与判定"
        } else {
            chainRelation(a.categoryChain, b.categoryChain)?.let { (direction, note) ->
                hypernymDirection = direction
                evidence += RelationEvidence(RelationKind.HYPERNYM, SCORE_CHAIN_PREFIX, note)
            }
        }

        // 引证方向：两侧 referencedNames 分别比对对方正名 / 别名。
        val citationDirection = citationDirection(a, b)
        if (citationDirection != null) {
            evidence += RelationEvidence(RelationKind.CITATION, SCORE_CITATION, citationNote(citationDirection))
        }

        // 出处互相矛盾：身份信号成立，但出处互不重合、类目相左、且无共现段落。同名 / 别名互含
        // 可能是同名异实体；证据互相冲突时保留候选交上层消歧，不取首条近似命中。
        val identitySignal = nameOrAliasHit(a, b) != null
        if (identitySignal && sharedSources.isEmpty() && sharedParagraphs.isEmpty() &&
            a.taxonomy != null && b.taxonomy != null && a.taxonomy != b.taxonomy
        ) {
            val reason = "出处互相矛盾：名 / 别名互含但出处互不重合，类目「${a.taxonomy.wire}」" +
                "与「${b.taxonomy.wire}」相左，且无共现段落，不能判同指"
            val candidate = DisambiguationCandidate(b, 0, listOf(reason))
            return ArtifactRelationResult.Ambiguous(listOf(candidate), listOf(reason), totalCandidateCount = 1)
        }

        // 有正分证据归桶；跳过依据并入 0 分注记证据。可比对维度全部无重合时仍判无关：
        // 跳过理由只是边界留痕，不构成关联证据。
        val positive = evidence.filter { it.score > 0 }
        if (positive.isEmpty()) return ArtifactRelationResult.Unrelated

        val relations = groupRelations(positive, citationDirection, hypernymDirection)
        val orderedEvidence = (positive + skippedEvidence(skipped)).sortedWith(
            compareByDescending<RelationEvidence> { it.score }.thenBy { it.kind.name },
        )
        return ArtifactRelationResult.Inferred(relations = relations, evidence = orderedEvidence)
    }

    /**
     * 同名消歧：以 [anchor] 为锚点在 [candidates] 中判定唯一实体。顺序：锚点残缺 / 池空 →
     * InsufficientData；名 / 别名互含收池，池空 → Unrelated；同名池 ≥3 → Ambiguous（截断报数）；
     * 前二并列 → Ambiguous；唯一胜者达 [MIN_IDENTITY_SCORE] → Inferred，不足阈值 → Unrelated。
     */
    fun disambiguate(
        anchor: ArtifactRelationEntry,
        candidates: List<ArtifactRelationEntry>,
    ): ArtifactRelationResult {
        if (anchor.entryName.isBlank()) {
            return ArtifactRelationResult.InsufficientData("锚点条目正名为空，无法消歧")
        }
        if (candidates.isEmpty()) {
            return ArtifactRelationResult.InsufficientData("候选池为空，无条目可供同名消歧")
        }

        // 同名池：正名 / 别名互含才进候选；不做拼音 / 繁简 / 近义放宽。
        val pool = candidates.filter { nameOrAliasHit(anchor, it) != null }
        if (pool.isEmpty()) return ArtifactRelationResult.Unrelated

        val scored = pool.map { candidate ->
            val (score, reasons) = scoreAgainst(anchor, candidate)
            DisambiguationCandidate(candidate, score, reasons)
        }.sortedWith(
            compareByDescending<DisambiguationCandidate> { it.score }.thenBy { it.entry.entryName },
        )

        // 三元以上：同名候选达三个及以上，证据尚未拉开就不强行取首条；清单截断、总数照报。
        if (pool.size >= 3) {
            return ArtifactRelationResult.Ambiguous(
                candidates = scored.take(MAX_AMBIGUOUS_CANDIDATES),
                reasons = listOf("同名条目 ${pool.size} 个（达三元以上），证据不足以唯一消歧"),
                totalCandidateCount = pool.size,
            )
        }

        val top = scored.first()
        val tied = scored.filter { it.score == top.score }

        // 证据强度并列：同分不取排序首条近似命中。
        if (tied.size >= 2) {
            return ArtifactRelationResult.Ambiguous(
                candidates = tied.take(MAX_AMBIGUOUS_CANDIDATES),
                reasons = tied.map { "候选「${it.entry.entryName}」证据分并列 ${it.score}" },
                totalCandidateCount = scored.size,
            )
        }

        // 唯一胜者但分数不足同指阈值：有名称重合、证据偏弱，判无关而非降级取首条。
        if (top.score < MIN_IDENTITY_SCORE) return ArtifactRelationResult.Unrelated

        val evidence = scoreBreakdownEvidence(anchor, top.entry)
        val relation = InferredRelation(RelationKind.SAME_REF, RelationDirection.MUTUAL, evidence)
        return ArtifactRelationResult.Inferred(relations = listOf(relation), evidence = evidence)
    }

    /** 正名 / 别名互含判定：命中串原样回读；两侧均不互含返回 null。空别名不产生命中。 */
    internal fun nameOrAliasHit(a: ArtifactRelationEntry, b: ArtifactRelationEntry): String? {
        val aNames = (listOf(a.entryName) + a.aliases).map { it.trim() }.filter { it.isNotEmpty() }
        val bNames = (listOf(b.entryName) + b.aliases).map { it.trim() }.filter { it.isNotEmpty() }
        bNames.firstOrNull { it in aNames }?.let { return it }
        aNames.firstOrNull { it in bNames }?.let { return it }
        return null
    }

    /** 出处重合：归一后书 + 篇两层同时相等才计共享；只同书不同篇不算共享出处。 */
    internal fun sharedSources(
        left: List<ArtifactSourceRef>,
        right: List<ArtifactSourceRef>,
    ): List<ArtifactSourceRef> {
        val rightKeys = right.map { normalizeSource(it) }.toSet()
        return left.filter { normalizeSource(it) in rightKeys }.distinctBy { normalizeSource(it) }
    }

    /** 段落标识重合：trim 后逐字相等；空白段标识不进重合集合。 */
    internal fun sharedParagraphs(left: List<String>, right: List<String>): List<String> {
        val rightSet = right.map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        return left.map { it.trim() }.filter { it.isNotEmpty() && it in rightSet }.distinct()
    }

    /**
     * 层级前缀判定：一条链是另一条的前缀即上下位；返回方向与链位依据。
     * 链等长且全等不算上下位（同级同链）；非前缀返回 null。
     */
    internal fun chainRelation(
        left: List<ArtifactTaxonomy>,
        right: List<ArtifactTaxonomy>,
    ): Pair<RelationDirection, String>? {
        if (left == right) return null
        if (right.startsWith(left)) {
            return RelationDirection.A_TO_B to "类目链「${left.joinToString("›") { it.wire }}」" +
                "为「${right.joinToString("›") { it.wire }}」的前缀，A 上位 B"
        }
        if (left.startsWith(right)) {
            return RelationDirection.B_TO_A to "类目链「${right.joinToString("›") { it.wire }}」" +
                "为「${left.joinToString("›") { it.wire }}」的前缀，B 上位 A"
        }
        return null
    }

    /** 引证方向：A 引证 B → [RelationDirection.A_TO_B]，反向同理；互引 → [RelationDirection.MUTUAL]；无指向 null。 */
    internal fun citationDirection(a: ArtifactRelationEntry, b: ArtifactRelationEntry): RelationDirection? {
        val aReferencesB = references(a, b)
        val bReferencesA = references(b, a)
        return when {
            aReferencesB && bReferencesA -> RelationDirection.MUTUAL
            aReferencesB -> RelationDirection.A_TO_B
            bReferencesA -> RelationDirection.B_TO_A
            else -> null
        }
    }

    /** 条目 [src] 的引证名清单是否命中 [target] 的正名 / 别名。 */
    private fun references(src: ArtifactRelationEntry, target: ArtifactRelationEntry): Boolean {
        val targetNames = (listOf(target.entryName) + target.aliases)
            .map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        return src.referencedNames.map { it.trim() }.any { it in targetNames }
    }

    /** 相对锚点累加证据分并收集命中理由；打分口径与 [infer] 主路径一致，不另立一套权重。 */
    private fun scoreAgainst(anchor: ArtifactRelationEntry, other: ArtifactRelationEntry): Pair<Int, List<String>> {
        val reasons = mutableListOf<String>()
        var score = 0

        nameOrAliasHit(anchor, other)?.let {
            score += SCORE_ALIAS_IDENTITY
            reasons += "正名 / 别名互含：$it"
        }
        val sources = sharedSources(anchor.sources, other.sources)
        if (sources.isNotEmpty()) {
            score += SCORE_SHARED_SOURCE * sources.size
            reasons += "共享出处 ${sources.size} 处"
        }
        val paragraphs = sharedParagraphs(anchor.coParagraphs, other.coParagraphs)
        if (paragraphs.isNotEmpty()) {
            score += SCORE_SHARED_PARAGRAPH * paragraphs.size
            reasons += "共现段落 ${paragraphs.size} 处"
        }
        if (anchor.taxonomy != null && other.taxonomy != null &&
            anchor.categoryChain.isNotEmpty() && other.categoryChain.isNotEmpty()
        ) {
            chainRelation(anchor.categoryChain, other.categoryChain)?.let {
                score += SCORE_CHAIN_PREFIX
                reasons += "类目层级呈上下位"
            }
        }
        return score to reasons
    }

    /** 候选胜者的证据分解（与打分明细一一对应），供 Inferred 结果回读依据。 */
    private fun scoreBreakdownEvidence(
        anchor: ArtifactRelationEntry,
        other: ArtifactRelationEntry,
    ): List<RelationEvidence> {
        val evidence = mutableListOf<RelationEvidence>()
        nameOrAliasHit(anchor, other)?.let {
            evidence += RelationEvidence(RelationKind.SAME_REF, SCORE_ALIAS_IDENTITY, "正名 / 别名互含：$it")
        }
        val sources = sharedSources(anchor.sources, other.sources)
        if (sources.isNotEmpty()) {
            evidence += RelationEvidence(
                RelationKind.SAME_REF,
                SCORE_SHARED_SOURCE * sources.size,
                "共享出处 ${sources.size} 处：" + sources.joinToString("、") { it.bookTitle },
            )
        }
        val paragraphs = sharedParagraphs(anchor.coParagraphs, other.coParagraphs)
        if (paragraphs.isNotEmpty()) {
            evidence += RelationEvidence(
                RelationKind.CO_OCCURRENCE,
                SCORE_SHARED_PARAGRAPH * paragraphs.size,
                "共现段落 ${paragraphs.size} 处",
            )
        }
        return evidence.sortedWith(
            compareByDescending<RelationEvidence> { it.score }.thenBy { it.kind.name },
        )
    }

    /** 证据按四类固定顺序归桶；同类型多条证据合并为一条关系，方向取两侧汇总方向。 */
    private fun groupRelations(
        evidence: List<RelationEvidence>,
        citationDirection: RelationDirection?,
        hypernymDirection: RelationDirection?,
    ): List<InferredRelation> = RelationKind.ORDERED.mapNotNull { kind ->
        val bucket = evidence.filter { it.kind == kind }
        if (bucket.isEmpty()) return@mapNotNull null
        val direction = when (kind) {
            RelationKind.CITATION -> citationDirection ?: RelationDirection.MUTUAL
            RelationKind.SAME_REF -> RelationDirection.MUTUAL
            RelationKind.HYPERNYM -> hypernymDirection ?: RelationDirection.MUTUAL
            RelationKind.CO_OCCURRENCE -> RelationDirection.MUTUAL
        }
        InferredRelation(kind, direction, bucket)
    }

    /** 跳过分支转 0 分注记证据：空别名 / 类目未知在结果内可回读，但不参与排序与阈值判定。 */
    private fun skippedEvidence(skipped: List<Pair<RelationKind, String>>): List<RelationEvidence> =
        skipped.map { (kind, note) -> RelationEvidence(kind, 0, note) }

    /** 出处归一：剥书名号、去空白；繁简 / 全半角归一归后续消歧片，本层只到 trim 层级。 */
    private fun normalizeSource(source: ArtifactSourceRef): Pair<String, String> {
        val book = source.bookTitle.trim()
            .removeSurrounding("《", "》")
            .removeSurrounding("〈", "〉")
            .filterNot { it.isWhitespace() }
        val chapter = source.chapter.trim().filterNot { it.isWhitespace() }
        return book to chapter
    }

    /** 引证方向一句中文依据，供证据注记回读。 */
    private fun citationNote(direction: RelationDirection): String = when (direction) {
        RelationDirection.A_TO_B -> "A 的引证名清单指向 B"
        RelationDirection.B_TO_A -> "B 的引证名清单指向 A"
        RelationDirection.MUTUAL -> "双方引证名清单互指"
    }

    /** 链前缀判定；抽出私有扩展语义不外露。 */
    private fun <T> List<T>.startsWith(prefix: List<T>): Boolean =
        size >= prefix.size && subList(0, prefix.size) == prefix
}
