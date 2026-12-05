package io.legado.app.help.artifact

/**
 * 名物相近推荐：为某名物从候选池中挑出语义 / 文本 / 叙事上相近的若干条（纯 JVM，A 段纯新增）。
 *
 * ## 职责边界（与 W135 / W145 分工）
 *
 * - W135 [ArtifactTaxonomyTree] 负责三级分类树的建树、归属与反查；本件**只消费**注入快照里的
 *   分类路径段做路径重合度打分，不建树、不校验父子环、不反查节点、不推断新归属。
 * - W145 [ArtifactTimeline] 负责全书时序桶分布、活跃段与共现峰聚合；本件**只消费**上游已归并好的
 *   「与目标同现章序集合」做共现信号，不算章序归一、不铺进度轴、不回归点检测。
 * - 本件唯一职责：四路信号（同属类 / 同章共现 / 命名相似 / 别名重叠）分别校准到 0..1，按权重加权
 *   打分、降序排序、附分路分数与可解释理由，按阈值收口到四态 sealed 结论。推荐卡 UI（绢帛军图上色、
 *   暖金辉光、磨砂毛玻璃）属表现层另单，本件不出绘制与交互。
 *
 * ## 四路信号口径（原始分均归一到 [0,1]，加权后再排序）
 *
 * 1. **同属类**：目标与候选各持多条分类路径（跨类多挂全保留），逐对算路径段集合 Jaccard，取最大一对；
 *    段为空或双方无路径时记 0，不猜默认类目。
 * 2. **同章共现**：双方同时出现的章序集合大小，按 [CO_OCCURRENCE_SCALE] 章线性归一，封顶 1.0；
 *    章序由上游 W139 / W145 归并注入，本件不扫正文、不做重叠裁定。
 * 3. **命名相似**：正名字符集合 Jaccard（共享字 / 词根的字符级近似）；不含别名，别名走第四路。
 * 4. **别名重叠**：双方别名清单集合 Jaccard；别名均 trim 后比对，空别名清单记 0。
 *
 * 纯函数：不读时钟、不联网、不抛运行时异常、不就地改入参；同输入两次调用结果逐字一致（排序键含
 * 名称字典序兜底，不依赖哈希迭代序）。边界全部进 sealed 结果，禁 `null` 兜底、禁静默降级、禁空白态。
 */
object ArtifactSimilarity {

    /** 同属类权重口径：分类路径重合是类目语义信号，权重居首；路径段集合 Jaccard × 本权重计入总分。 */
    const val WEIGHT_TAXONOMY: Double = 0.35

    /** 同章共现权重口径：叙事同现是强邻近证据，权重次之；共现章数归一值 × 本权重计入总分。 */
    const val WEIGHT_CO_OCCURRENCE: Double = 0.30

    /** 命名相似权重口径：共享字 / 词根属弱近似信号，只作补充；字符集合 Jaccard × 本权重计入总分。 */
    const val WEIGHT_NAMING: Double = 0.20

    /** 别名重叠权重口径：异称互证信号弱于正名，权重最低；别名集合 Jaccard × 本权重计入总分。 */
    const val WEIGHT_ALIAS: Double = 0.15

    /** 默认推荐条数：装配层单屏可承载的推荐卡数量；越界由闸门拒绝，不在此兜底截断。 */
    const val DEFAULT_LIMIT: Int = 10

    /** 推荐条数下限：至少返回 1 条，0 条无排序意义。 */
    const val MIN_LIMIT: Int = 1

    /** 推荐条数上限：清单过长压垮装配层卡片，与 W145 共现峰上限同属「留痕不静默截断」口径。 */
    const val MAX_LIMIT: Int = 32

    /** 共现归一化分母：同现满此章数记共现满分 1.0；少于此章数按比例折减，超过则封顶不溢出。 */
    const val CO_OCCURRENCE_SCALE: Int = 5

    /** 强推荐阈值：加权总分 ≥ 此值进 [SimilarityResult.Recommended]；低于此值但有弱信号进 Weak 分支。 */
    const val STRONG_THRESHOLD: Double = 0.45

    /** 浮点贴零容差：总分低于此值视为四路皆零，进 NoCandidate，避免浮点噪声凑出弱推荐。 */
    const val SCORE_EPSILON: Double = 1e-9

    /**
     * 候选条目注入快照（一行名物；库表、索引、时序均由上游折形成本结构，本层不反推）。
     *
     * @param id 条目标识；trim 后空白属坏数据，入口前拒绝，回链推荐卡以此为准。
     * @param name 正名；trim 后空白拒绝；命名相似与同分字典序兜底均以此为准。
     * @param aliases 别名 / 异称清单；空列表表达「未登记别名」，清单内空白项在归一阶段剔除。
     * @param taxonomyPaths 分类路径清单（W135 树快照回读）；每条为「部—类—属」标签序列，可空清单。
     * @param sharedChapters 与目标名物同章共现的章序集合；章序由上游归并去重后注入，本件只取大小。
     */
    data class SimilarityEntry(
        val id: String,
        val name: String,
        val aliases: List<String>,
        val taxonomyPaths: List<List<String>>,
        val sharedChapters: Set<Int>,
    )

    /**
     * 四路权重快照（不可变）。任一路权重 < 0 属参数坏数据，入口显式拒绝；权重全 0 时总分恒零，
     * 落 NoCandidate，不静默改权重。
     *
     * @param taxonomy 同属类权重，口径见 [WEIGHT_TAXONOMY]。
     * @param coOccurrence 同章共现权重，口径见 [WEIGHT_CO_OCCURRENCE]。
     * @param naming 命名相似权重，口径见 [WEIGHT_NAMING]。
     * @param alias 别名重叠权重，口径见 [WEIGHT_ALIAS]。
     */
    data class SimilarityWeights(
        val taxonomy: Double,
        val coOccurrence: Double,
        val naming: Double,
        val alias: Double,
    ) {
        companion object {
            /** 默认四路权重：与对象常量口径逐字一致；调用方不传权重时用此快照。 */
            val DEFAULT: SimilarityWeights = SimilarityWeights(
                taxonomy = WEIGHT_TAXONOMY,
                coOccurrence = WEIGHT_CO_OCCURRENCE,
                naming = WEIGHT_NAMING,
                alias = WEIGHT_ALIAS,
            )
        }
    }

    /**
     * 单条推荐的分路分数（不可变）。四路原始分与加权总分均保留，供装配层标注信号强弱、供 B 段对照；
     * 分数只用于相对排序与理由注记，不上屏展示绝对值。
     *
     * @param taxonomy 同属类原始分 0..1。
     * @param coOccurrence 同章共现原始分 0..1。
     * @param naming 命名相似原始分 0..1。
     * @param alias 别名重叠原始分 0..1。
     * @param total 加权总分 = 各路原始分 × 对应权重之和；排序主键。
     */
    data class RouteScore(
        val taxonomy: Double,
        val coOccurrence: Double,
        val naming: Double,
        val alias: Double,
        val total: Double,
    )

    /**
     * 单条推荐项：条目原样回读 + 分路分数 + 主要理由。
     *
     * @param entryId 命中条目标识，回链条目表。
     * @param name 正名原文，界面展示与同分字典序以此为准。
     * @param scores 四路原始分与加权总分，见 [RouteScore]。
     * @param reasons 可解释理由清单；按同属类 → 共现 → 命名 → 别名固定顺序，仅收录原始分 > 0 的路；
     *                空清单不允许出现（总分 > 0 必有一路 > 0）。
     */
    data class RecommendedItem(
        val entryId: String,
        val name: String,
        val scores: RouteScore,
        val reasons: List<String>,
    )

    /**
     * 相近推荐封闭结论四态；互斥，不返回 null、不裸抛、不静默降级。
     *
     * 判定优先级：硬伤先落 [InsufficientData]；四路加权后有达强阈值的落 [Recommended]；
     * 无强命中但有弱信号落 [WeakRecommended]（按剩余路放宽，不返空）；四路皆零落 [NoCandidate]。
     */
    sealed interface SimilarityResult {

        /**
         * 强推荐：[items] 按总分降序（同分按名称字典序、再按 id 字典序兜底），已截到 [limit]；
         * [scores] 为本件实际采用的四路权重（打分校准快照），供回读口径与复算分路总分。
         */
        data class Recommended(
            val items: List<RecommendedItem>,
            val scores: SimilarityWeights,
        ) : SimilarityResult

        /**
         * 弱推荐：无一路组合达到 [STRONG_THRESHOLD]，但仍有 > 容差的弱信号；按剩余路放宽返回，
         * [reason] 记放宽口径，[items] 同样按确定性排序截到 [limit]。
         */
        data class WeakRecommended(
            val items: List<RecommendedItem>,
            val reason: String,
        ) : SimilarityResult

        /** 无候选：排除自身与黑名单后四路信号皆零；[name] 为查询名物，[reason] 记零信号口径。 */
        data class NoCandidate(val name: String, val reason: String) : SimilarityResult

        /** 数据 / 参数不足：名物空、候选池空、上限越界、权重为负、黑名单越界、条目残缺等；[reason] 带定位。 */
        data class InsufficientData(val reason: String) : SimilarityResult
    }

    /**
     * 相近推荐主入口：参数校验 → 归一 → 排除自身 / 黑名单 → 四路打分 → 阈值收口。
     * 纯函数：同输入两次调用结果一致；不修改入参列表与集合。
     *
     * @param target 查询名物；trim 后为空整条拒绝。
     * @param candidates 候选池快照；空清单拒绝；条目 id / 正名空白拒绝。
     * @param blacklist 拉黑条目 id 清单；空白标识属越界拒绝；池外 id 不报错（无对应候选可滤）。
     * @param limit 推荐条数上限；须落 [MIN_LIMIT, MAX_LIMIT]，≤0 显式拒绝。
     * @param weights 四路权重快照；任一路 < 0 显式拒绝，缺省用 [SimilarityWeights.DEFAULT]。
     */
    fun recommend(
        target: SimilarityEntry,
        candidates: List<SimilarityEntry>,
        blacklist: Set<String> = emptySet(),
        limit: Int = DEFAULT_LIMIT,
        weights: SimilarityWeights = SimilarityWeights.DEFAULT,
    ): SimilarityResult {
        val query = target.name.trim()
        // ① 名物为空：正名是四路比对的锚点，无名可比对，整条拒绝。
        if (query.isEmpty()) {
            return SimilarityResult.InsufficientData("名物为空：trim 后无有效查询名物，无法做相近推荐")
        }
        // ② 候选池为空：没有可比对对象，区别于「有候选但四路皆零」的 NoCandidate。
        if (candidates.isEmpty()) {
            return SimilarityResult.InsufficientData("候选池为空：未注入任何候选名物，无相近推荐可算")
        }
        // ③ 推荐上限越界：≤0 无排序意义；超上限压垮装配层卡片，均不静默截断。
        if (limit < MIN_LIMIT || limit > MAX_LIMIT) {
            return SimilarityResult.InsufficientData(
                "推荐上限越界：$limit 不在 [$MIN_LIMIT, $MAX_LIMIT] 内（≤0 无排序意义，过长压垮推荐卡）",
            )
        }
        // ④ 权重为负：负权重会把相似候选压成负分、把相悖候选抬上来，属参数坏数据，显式拒绝。
        val negativeWeight = listOf(
            "同属类" to weights.taxonomy,
            "同章共现" to weights.coOccurrence,
            "命名相似" to weights.naming,
            "别名重叠" to weights.alias,
        ).firstOrNull { it.second < 0 }
        if (negativeWeight != null) {
            return SimilarityResult.InsufficientData(
                "权重为负：${negativeWeight.first} 权重 ${negativeWeight.second}，权重不得为负",
            )
        }
        // ⑤ 黑名单越界：拉黑标识 trim 后空白属坏数据；不拿空串误滤全部候选。
        blacklist.forEach { raw ->
            if (raw.trim().isEmpty()) {
                return SimilarityResult.InsufficientData("黑名单越界：存在 trim 后空白的拉黑标识，无法定位条目")
            }
        }
        // ⑥ 条目残缺：候选 id / 正名空白属坏数据，显式拒绝，不以占位名混进排序。
        candidates.forEachIndexed { index, entry ->
            if (entry.id.trim().isEmpty() || entry.name.trim().isEmpty()) {
                return SimilarityResult.InsufficientData(
                    "条目残缺：第 ${index + 1} 条候选 id 或正名 trim 后为空，无法参与相近推荐",
                )
            }
        }

        val normalizedTarget = normalize(target)
        val blackIds = blacklist.map { it.trim() }.toSet()
        val ranked = candidates
            .map(::normalize)
            .filter { entry -> !isSelf(normalizedTarget, entry) && entry.id !in blackIds }
            .map { entry -> scorePair(normalizedTarget, entry, weights) }
            .sortedWith(
                compareByDescending<RecommendedItem> { it.scores.total }
                    .thenBy { it.name }
                    .thenBy { it.entryId },
            )

        if (ranked.none { it.scores.total > SCORE_EPSILON }) {
            return SimilarityResult.NoCandidate(
                query,
                "排除自身与黑名单后，同属类 / 共现 / 命名 / 别名四路信号皆为零，无相近候选",
            )
        }

        // 强阈值只决定结论态（Recommended / WeakRecommended），不按路分强弱裁剪清单；
        // 排序后的候选全量回读，零信号候选以零分保留在清单尾部，交装配层按阈值二次展示。
        val strongPresent = ranked.any { it.scores.total >= STRONG_THRESHOLD }
        return if (strongPresent) {
            SimilarityResult.Recommended(ranked.take(limit), scores = weights)
        } else {
            SimilarityResult.WeakRecommended(
                items = ranked.take(limit),
                reason = "无候选达到强推荐阈值 $STRONG_THRESHOLD，按剩余弱信号放宽返回，不返空",
            )
        }
    }

    // ---- 内部实现 ----

    /** 归一化：正名 / 别名 / 路径段统一 trim，剔空白别名与空路径；返回结构供打分复用，不改入参。 */
    private fun normalize(entry: SimilarityEntry): SimilarityEntry {
        val aliases = entry.aliases.map { it.trim() }.filter { it.isNotEmpty() }
        val paths = entry.taxonomyPaths.map { p -> p.map { it.trim() }.filter { it.isNotEmpty() } }
            .filter { it.isNotEmpty() }
        return entry.copy(
            id = entry.id.trim(),
            name = entry.name.trim(),
            aliases = aliases,
            taxonomyPaths = paths,
        )
    }

    /** 自身排除：id trim 后逐字相等，或正名 trim 后逐字相等；两条任一命中即从候选剔除。 */
    private fun isSelf(target: SimilarityEntry, entry: SimilarityEntry): Boolean =
        entry.id == target.id || entry.name == target.name

    /** 四路打分装配：逐路算原始分 → 加权总分 → 生成固定顺序的理由清单。 */
    private fun scorePair(
        target: SimilarityEntry,
        entry: SimilarityEntry,
        weights: SimilarityWeights,
    ): RecommendedItem {
        val (taxRaw, taxPath) = taxonomyRaw(target.taxonomyPaths, entry.taxonomyPaths)
        val coRaw = coOccurrenceRaw(entry.sharedChapters.size)
        val (nameRaw, sharedChars) = namingRaw(target.name, entry.name)
        val (aliasRaw, sharedAliases) = aliasRaw(target.aliases, entry.aliases)

        val total = weights.taxonomy * taxRaw +
            weights.coOccurrence * coRaw +
            weights.naming * nameRaw +
            weights.alias * aliasRaw

        val reasons = mutableListOf<String>()
        if (taxRaw > SCORE_EPSILON) {
            reasons += if (taxPath != null) {
                "同属类：路径重合 ${"%.2f".format(taxRaw)}（如「${taxPath.joinToString(" / ")}」）"
            } else {
                "同属类：路径重合 ${"%.2f".format(taxRaw)}"
            }
        }
        if (coRaw > SCORE_EPSILON) {
            reasons += "同章共现 ${entry.sharedChapters.size} 章（归一 ${"%.2f".format(coRaw)}）"
        }
        if (nameRaw > SCORE_EPSILON) {
            reasons += "命名相似：共享字「${sharedChars.joinToString("、")}」（${"%.2f".format(nameRaw)}）"
        }
        if (aliasRaw > SCORE_EPSILON) {
            reasons += "别名重叠：「${sharedAliases.joinToString("、")}」（${"%.2f".format(aliasRaw)}）"
        }

        return RecommendedItem(
            entryId = entry.id,
            name = entry.name,
            scores = RouteScore(
                taxonomy = taxRaw,
                coOccurrence = coRaw,
                naming = nameRaw,
                alias = aliasRaw,
                total = total,
            ),
            reasons = reasons,
        )
    }

    /**
     * 同属类原始分：双方路径逐对算段集合 Jaccard，取最大一对；附最佳路径供理由注记。
     * 任一方无路径记 0.0；段集合交集 / 并集，并集为 0 时记 0，不做前缀放宽。
     */
    private fun taxonomyRaw(
        targetPaths: List<List<String>>,
        candidatePaths: List<List<String>>,
    ): Pair<Double, List<String>?> {
        var best = 0.0
        var bestPath: List<String>? = null
        for (tPath in targetPaths) {
            val tSet = tPath.toSet()
            for (cPath in candidatePaths) {
                val cSet = cPath.toSet()
                val union = tSet.union(cSet).size
                if (union == 0) continue
                val jaccard = tSet.intersect(cSet).size.toDouble() / union
                if (jaccard > best) {
                    best = jaccard
                    bestPath = cPath
                }
            }
        }
        return best to bestPath
    }

    /** 共现原始分：同现章数按 [CO_OCCURRENCE_SCALE] 线性归一，封顶 1.0；章数为负属上游坏数据不在本件裁。 */
    private fun coOccurrenceRaw(sharedChapterCount: Int): Double =
        minOf(1.0, sharedChapterCount.toDouble() / CO_OCCURRENCE_SCALE)

    /**
     * 命名原始分：正名字符集合 Jaccard；返回原始分与交集字符清单（保持目标名字符出现序）。
     * 名字已在入口保证非空；双方字符集合并集为 0 时记 0。
     */
    private fun namingRaw(targetName: String, candidateName: String): Pair<Double, List<String>> {
        val tChars = targetName.toSet()
        val cChars = candidateName.toSet()
        val union = tChars.union(cChars).size
        if (union == 0) return 0.0 to emptyList()
        val shared = targetName.toList().filter { it in cChars }.distinct().map { it.toString() }
        val jaccard = tChars.intersect(cChars).size.toDouble() / union
        return jaccard to shared
    }

    /**
     * 别名原始分：双方别名集合 Jaccard；返回原始分与交集别名（保持目标别名登记序）。
     * 双方别名清单均空记 0.0；交集别名供理由注记。
     */
    private fun aliasRaw(
        targetAliases: List<String>,
        candidateAliases: List<String>,
    ): Pair<Double, List<String>> {
        val tSet = targetAliases.toSet()
        val cSet = candidateAliases.toSet()
        val union = tSet.union(cSet).size
        if (union == 0) return 0.0 to emptyList()
        val shared = targetAliases.filter { it in cSet }.distinct()
        val jaccard = tSet.intersect(cSet).size.toDouble() / union
        return jaccard to shared
    }
}
