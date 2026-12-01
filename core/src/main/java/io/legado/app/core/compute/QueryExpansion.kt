package io.legado.app.core.compute

/**
 * 检索词扩展纯函数契约（纯 JVM 内核，零状态、零平台依赖）。
 *
 * 为什么归 core：「用户输入一个查询词，应当把它扩成一组等价 / 近义 / 上下位的检索词再去
 * 召回」是给定词表快照后的纯规则判定；本件不读搜索索引、不起线程、不联网、不内置大型
 * 同义词库。索引召回、扩展词上屏开关、纠错建议均归后置接线层，本件只出带权重与来源关系的
 * 扩展词清单、截断 / 跳过明细与封闭结论。
 *
 * 〔与 W119 排序融合、W58 名物建议的分工〕
 * - W119 [SearchRankFusion] 消费的是「各路已召回、已排序的命中 id 列表」，做 RRF 名次融合；
 *   本件在召回之前扩词，**不算排序融合、不碰命中名次、不读各路召回**。
 * - W58 `ArtifactSuggestContract` 做输入框候选建议与编辑距离纠错近似；本件**不做纠错、不做
 *   编辑距离、不猜形近字**，只在已登记的同义 / 称谓 / 上下位 / 归一变体关系上展开。
 * - 繁简与异体归一：本件不重复实现字形映射表，归一口径由上层注入 [normalize] 回调，两侧
 *   （查询词与词表词头）走同一函数；未收录的字形差异原样保留，不猜测读音与通假。
 *
 * 〔关系与权重口径〕权重只用于扩展词之间的相对先后，不映射到界面展示分。档位由高到低：
 * 原词 > 同义 > 称谓变体 > 下位词 > 繁简异体 > 上位词；其中三条锚点硬约束为
 * 原词最高、同义次之、下位再次（见 [WEIGHT_SYNONYM] / [WEIGHT_HYPONYM] KDoc）。
 *
 * 〔边界口径〕查询为空、词表为空、上限 ≤ 0、权重越界、关系类型未知、词头 / 扩展项空白，
 * 全部走 sealed 显式分支；禁 `null` 兜底、禁静默降级、禁空白态。阈值与系数集中在本对象
 * 常量区，改口径只改这里并回读 KDoc 依据。
 */
object QueryExpansion {

    // ---- 扩展参数与权重常量（集中一处，禁散落魔法数） ----

    /** 默认扩展词保留条数上限：超出后按权重截断，丢弃项记进 [ExpansionResult.PartiallyExpanded]。 */
    const val DEFAULT_MAX_TERMS: Int = 12

    /** 权重合法区间下限：0f = 不参与排序；负值会反向打压扩展词，属上层坏数据，显式拒绝。 */
    const val WEIGHT_MIN: Float = 0f

    /** 权重合法区间上限：1f = 与原词同档；超出说明档位配置越界，显式拒绝而不是夹取兜底。 */
    const val WEIGHT_MAX: Float = 1f

    /** 原词权重：用户输入本身是最强相关信号，恒为最高档。 */
    const val WEIGHT_ORIGINAL: Float = 1.00f

    /** 同义组权重：同义互训（如「剑 / 宝剑 / 长剑」）与原词语义最近，仅次于原词。 */
    const val WEIGHT_SYNONYM: Float = 0.90f

    /** 称谓变体权重：异称 / 官职称呼（如「丞相 / 相国」），指称同一对象，略低于逐字同义。 */
    const val WEIGHT_TITLE_VARIANT: Float = 0.85f

    /** 下位词权重：具体子类（如「兵器」之下的「戈 / 戟」），召回更窄更准；按锚点约束排在同义之后。 */
    const val WEIGHT_HYPONYM: Float = 0.80f

    /** 繁简异体权重：依赖外部归一抹平字形差异才对上，放宽程度高于词义关系，档位再降一档。 */
    const val WEIGHT_NORMALIZED_VARIANT: Float = 0.75f

    /** 上位词权重：泛化类名（如「剑」之上的「兵器」），召回面宽但相关性最弱，置最低档。 */
    const val WEIGHT_HYPERNYM: Float = 0.65f

    /**
     * 少量样本词表（仅作口径演示与单测夹具，**非全量同义词库**）。
     *
     * 依据：示例取自古典名物常见称谓——兵器类「剑 / 宝剑 / 长剑」同义互训；「丞相 / 相国」为
     * 秦汉宰相异称；「兵器」为上位类名，「戈 / 戟 / 剑」为其下位子类。完整同义词 / 上下位词表
     * 归后续数据片维护，本件不扩表、不联网拉取。
     */
    val SAMPLE_LEXICON: List<ExpansionSeed> = listOf(
        ExpansionSeed(
            headword = "剑",
            expansions = listOf(
                TaggedExpansion("宝剑", ExpansionRelation.SYNONYM.wire),
                TaggedExpansion("长剑", ExpansionRelation.SYNONYM.wire),
                TaggedExpansion("劍", ExpansionRelation.NORMALIZED_VARIANT.wire),
                TaggedExpansion("兵器", ExpansionRelation.HYPERNYM.wire),
            ),
        ),
        ExpansionSeed(
            headword = "兵器",
            expansions = listOf(
                TaggedExpansion("戈", ExpansionRelation.HYPONYM.wire),
                TaggedExpansion("戟", ExpansionRelation.HYPONYM.wire),
                TaggedExpansion("剑", ExpansionRelation.HYPONYM.wire),
            ),
        ),
        ExpansionSeed(
            headword = "丞相",
            expansions = listOf(
                TaggedExpansion("相国", ExpansionRelation.TITLE_VARIANT.wire),
            ),
        ),
    )

    /**
     * 检索词扩展入口。
     *
     * @param query 原始查询串；空 / 纯空白走 [ExpansionResult.NoExpansion]，不扫词表。
     * @param lexicon 词表快照：被扩展词头及其已标注关系的扩展项；空列表走
     *   [ExpansionResult.InsufficientData]。词表由上层库表 / 数据片折形传入，本件不反推。
     * @param maxTerms 扩展词保留条数上限；< 1 属配置非法，走数据不足分支。
     * @param normalize 归一回调：查询词与词头两侧走同一函数做繁简 / 异体 / 全半角 / 空白抹平；
     *   默认仅 trim，完整归一口径由上层注入（复用既有规范化层，本件不重复实现字形映射）。
     * @return sealed 四态：[ExpansionResult.Expanded] / [ExpansionResult.PartiallyExpanded] /
     *   [ExpansionResult.NoExpansion] / [ExpansionResult.InsufficientData]。
     */
    fun expand(
        query: String,
        lexicon: List<ExpansionSeed>,
        maxTerms: Int = DEFAULT_MAX_TERMS,
        normalize: (String) -> String = { it.trim() },
    ): ExpansionResult {
        // 边界分支一：词表为空，未灌库与「库有但查不到」区分开，上层可分别展示空态与无结果。
        if (lexicon.isEmpty()) {
            return ExpansionResult.InsufficientData("词表快照为空，无被扩展词头可供展开")
        }

        // 边界分支二：截断上限 < 1，一条扩展词都留不下，按配置非法拒绝。
        if (maxTerms < 1) {
            return ExpansionResult.InsufficientData(
                "扩展词上限非法：maxTerms=$maxTerms（须 ≥ 1）",
            )
        }

        val rawQuery = query.trim()

        // 边界分支三：查询为空，无词可扩展；与「词表空」区分，归无扩展分支。
        if (rawQuery.isEmpty()) {
            return ExpansionResult.NoExpansion(query, "查询词为空 / 纯空白，无可扩展对象")
        }

        // 词表逐项校验：空白词头、空白扩展项、关系类型未知、权重越界，首条非法即拒绝并带定位原因。
        lexicon.forEachIndexed { index, seed ->
            if (seed.headword.isBlank()) {
                return ExpansionResult.InsufficientData(
                    "词表第 ${index + 1} 条词头为空白，须上层回传有效被扩展词",
                )
            }
            seed.expansions.forEach { tagged ->
                val relation = ExpansionRelation.byTag(tagged.relationTag)
                    ?: return ExpansionResult.InsufficientData(
                        "词表第 ${index + 1} 条扩展项「${tagged.term}」关系类型未知：" +
                            "relationTag=${tagged.relationTag}，须为已登记关系" +
                            "（${ExpansionRelation.entries.joinToString { it.wire }}）",
                    )
                if (tagged.term.isBlank()) {
                    return ExpansionResult.InsufficientData(
                        "词头「${seed.headword}」下存在空白扩展项，须上层回传有效扩展词",
                    )
                }
                val weight = tagged.weightOverride ?: relation.defaultWeight()
                if (weight < QueryExpansion.WEIGHT_MIN || weight > QueryExpansion.WEIGHT_MAX) {
                    return ExpansionResult.InsufficientData(
                        "扩展项「${tagged.term}」权重越界：weight=$weight（合法区间 " +
                            "${QueryExpansion.WEIGHT_MIN}..${QueryExpansion.WEIGHT_MAX}）",
                    )
                }
            }
        }

        val normalizedQuery = normalize(rawQuery)

        // 词头匹配：归一后相等即命中；多条命中同一归一键时取输入顺序首条，保证确定性。
        val matched = lexicon.firstOrNull { normalize(it.headword) == normalizedQuery }
            ?: return ExpansionResult.NoExpansion(
                query = rawQuery,
                reason = "词表中未登记与「$rawQuery」同义 / 称谓 / 上下位 / 归一变体关系的词头",
            )

        // 命中词头但无任何扩展项：登记了条目却为空，按无扩展返回，不造占位扩展词。
        if (matched.expansions.isEmpty()) {
            return ExpansionResult.NoExpansion(
                query = rawQuery,
                reason = "词表登记了「${matched.headword}」，但其扩展项清单为空",
            )
        }

        val terms = mutableListOf<ExpandedTerm>()

        // 原词恒在清单首位档：关系标 ORIGINAL，权重取最高档；不参与词表关系校验。
        terms += ExpandedTerm(
            term = rawQuery,
            relation = ExpansionRelation.ORIGINAL,
            weight = WEIGHT_ORIGINAL,
            source = "原词：用户输入本身，相关性最高",
        )

        matched.expansions.forEach { tagged ->
            val relation = ExpansionRelation.byTag(tagged.relationTag)!!
            val weight = tagged.weightOverride ?: relation.defaultWeight()
            // 与原词逐字 / 归一后相等的项不重复入清单：原词已在，避免同词双档。
            if (tagged.term.trim() == rawQuery || normalize(tagged.term) == normalizedQuery) {
                return@forEach
            }
            terms += ExpandedTerm(
                term = tagged.term.trim(),
                relation = relation,
                weight = weight,
                source = "${relation.wire}：与「${matched.headword}」${relation.gloss}",
            )
        }

        // 同词多关系去重：归一键相同的项只保留权重更高者；同分保留关系档位更靠前的一条。
        val deduped = dedupeByNormalizedKey(terms, normalize)

        // 定序：权重降序 → 关系档位升序 → 词形字典序升序；同一输入两次调用结果一致（确定性）。
        val ordered = deduped.sortedWith(
            compareByDescending<ExpandedTerm> { it.weight }
                .thenBy { it.relation.ordinal }
                .thenBy { it.term },
        )

        // 超上限截断：丢弃项整体记进 PartiallyExpanded，不静默丢；保留条数恒为 maxTerms。
        if (ordered.size > maxTerms) {
            val kept = ordered.take(maxTerms)
            val skipped = ordered.drop(maxTerms)
            return ExpansionResult.PartiallyExpanded(
                terms = kept,
                skipped = skipped,
                reason = "扩展词 ${ordered.size} 条超上限 $maxTerms，按权重截断丢弃 ${skipped.size} 条",
            )
        }

        return ExpansionResult.Expanded(terms = ordered)
    }

    // ---- 内部实现 ----

    /** 按归一键去重：同键保留权重更高者；同分保留关系档位更靠前（ordinal 更小）者。 */
    private fun dedupeByNormalizedKey(
        terms: List<ExpandedTerm>,
        normalize: (String) -> String,
    ): List<ExpandedTerm> {
        val byKey = LinkedHashMap<String, ExpandedTerm>()
        for (term in terms) {
            val key = normalize(term.term)
            val prev = byKey[key]
            if (prev == null) {
                byKey[key] = term
                continue
            }
            val replace = when {
                term.weight > prev.weight -> true
                term.weight == prev.weight && term.relation.ordinal < prev.relation.ordinal -> true
                else -> false
            }
            if (replace) byKey[key] = term
        }
        return byKey.values.toList()
    }
}

/**
 * 扩展关系类别；[wire] 为中文展示名，供上层标注「同义 / 称谓 / 上位」来源与按关系关闭某一路扩展。
 */
enum class ExpansionRelation(
    /** 中文展示名：清单注记与上层开关标签以此为准。 */
    val wire: String,
    /** 一句关系释义：写进扩展项来源注记，便于回读「这条词凭什么被扩出来」。 */
    val gloss: String,
) {
    /** 原词：用户输入本身，不来自词表关系。 */
    ORIGINAL("原词", "用户输入本身"),

    /** 同义组：同义互训，指称同一对象的近义 / 等义说法。 */
    SYNONYM("同义", "同义互训，指称同一对象"),

    /** 称谓变体：官称 / 异称 / 别称，与正名指称同一对象。 */
    TITLE_VARIANT("称谓变体", "官称异称，与正名同指"),

    /** 下位词：被扩展词的具体子类 / 细分名物。 */
    HYPONYM("下位词", "被扩展词的具体子类"),

    /** 繁简异体：经外部归一抹平字形（繁体 / 异体 / 全半角）后对上的变体。 */
    NORMALIZED_VARIANT("繁简异体", "归一抹平字形差异后对上的变体"),

    /** 上位词：被扩展词所属的泛化类名。 */
    HYPERNYM("上位词", "被扩展词所属的泛化类名"),
    ;

    /** 取本关系默认档位权重；显式覆盖权重由 [TaggedExpansion.weightOverride] 传入。 */
    fun defaultWeight(): Float = when (this) {
        ORIGINAL -> QueryExpansion.WEIGHT_ORIGINAL
        SYNONYM -> QueryExpansion.WEIGHT_SYNONYM
        TITLE_VARIANT -> QueryExpansion.WEIGHT_TITLE_VARIANT
        HYPONYM -> QueryExpansion.WEIGHT_HYPONYM
        NORMALIZED_VARIANT -> QueryExpansion.WEIGHT_NORMALIZED_VARIANT
        HYPERNYM -> QueryExpansion.WEIGHT_HYPERNYM
    }

    companion object {
        /**
         * 按中文展示名或枚举名反查关系；未收录返回 null。
         *
         * 为什么显式返回 null 而不是兜底 ORIGINAL：关系类型未知属上层词表坏数据，
         * 主流程收到 null 后走 [ExpansionResult.InsufficientData] 显式拒绝，不猜默认关系。
         */
        fun byTag(tag: String): ExpansionRelation? =
            entries.firstOrNull { it.wire == tag || it.name == tag }
    }
}

/**
 * 注入的词表快照（一条被扩展词及其已标注关系的扩展项；不可变纯数据）。
 *
 * @param headword 被扩展词原文；归一后与查询比对，本件不做繁简异体字形替换。
 * @param expansions 扩展项清单；空列表表达「登记了条目但无扩展项」，走无扩展分支。
 */
data class ExpansionSeed(
    val headword: String,
    val expansions: List<TaggedExpansion>,
)

/**
 * 单条扩展项（不可变纯数据）。
 *
 * @param term 扩展词原文；空白属坏数据，扩展前拒绝。
 * @param relationTag 关系标签：取 [ExpansionRelation.wire] 或枚举名；未知标签走数据不足分支。
 * @param weightOverride 显式权重覆盖；null 表示取关系默认档位权重。非空时须落在
 *   [QueryExpansion.WEIGHT_MIN]..[QueryExpansion.WEIGHT_MAX] 闭区间，越界显式拒绝。
 */
data class TaggedExpansion(
    val term: String,
    val relationTag: String,
    val weightOverride: Float? = null,
)

/**
 * 一条扩展词结果（不可变纯数据，可解释）。
 *
 * @param term 扩展词原文，上层检索以此为准。
 * @param relation 来源关系类别；上层可按关系整路关闭（如只留同义、关掉上位泛化）。
 * @param weight 档位权重，只用于扩展词相对先后，不上屏展示分。
 * @param source 一句可回读依据（关系 + 释义 + 词头），供清单层标注与 B 段对照。
 */
data class ExpandedTerm(
    val term: String,
    val relation: ExpansionRelation,
    val weight: Float,
    val source: String,
)

/**
 * 扩展结论（sealed 四态；每个分支携带定位信息与非空理由，供检索页接线层逐态消费）。
 *
 * 视觉样式不在本件：扩展词徽标、关系标签墨色、开关形态均由后置皮肤层取值。
 */
sealed class ExpansionResult {

    /** 正常扩展：词表命中、无截断；[terms] 按权重降序（同分按关系档位、词形字典序）。 */
    data class Expanded(val terms: List<ExpandedTerm>) : ExpansionResult()

    /** 部分扩展：扩展词总数超上限，按权重截断；[skipped] 为被丢弃项，[reason] 记保留 / 丢弃条数。 */
    data class PartiallyExpanded(
        val terms: List<ExpandedTerm>,
        val skipped: List<ExpandedTerm>,
        val reason: String,
    ) : ExpansionResult()

    /** 无扩展：查询为空，或词表未登记该词头，或命中条目扩展项为空；[query] 回传原始查询串。 */
    data class NoExpansion(val query: String, val reason: String) : ExpansionResult()

    /** 数据 / 参数不足：词表空、上限非法、空白词头 / 扩展项、关系类型未知、权重越界；[reason] 非空带定位。 */
    data class InsufficientData(val reason: String) : ExpansionResult()
}
