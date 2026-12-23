package io.legado.app.core.compute

/**
 * 多源检索结果排序融合（纯 JVM 内核，零状态、零平台依赖）。
 *
 * 为什么归 core：「同一条命中在正文 / 批注 / 名物 / 人物 / 书签几路都出现，各路名次
 * 如何合并成一个总序」是给定各路已召回、已排序的 id 列表与权重后的纯规则判定；本件
 * 不读搜索索引、不起线程、不联网、不内置种子表。索引召回、结果列表接线、上屏样式均归
 * 后置接线层，本件只出融合总序、各路贡献明细与截断 / 跳过计数。
 *
 * 〔融合口径〕倒数排名融合（RRF）：一路内第 rank 名（1 起）的贡献项为
 * `归一权重 / (k + rank)`；同一命中 id 在多路出现时各项累加。空路不计入归一分母，
 * 剩余路权重按其相对比例归一，避免有效路分数被空路塌缩成 0。
 *
 * 〔定序口径〕总分降序；完全同分先按最短路径长度（跨各路取该 id 的最小 pathLength）
 * 升序，再按 id 字典序升序，保证同一输入两次调用结果一致（确定性）。
 *
 * 〔与 W85 片段、W77 图谱的分工〕W85 [SearchSnippetBuilder] 只做命中片段文本与高亮
 * 区间切分，本件不动片段、不动高亮；W77 `ArtifactGraphQuery` 只在已推断关系边上做最短
 * 路径查询与邻居聚合，本件不算路径、不读图、不做消歧。本件消费的 pathLength 是各路
 * 上层注入的路径深度提示（如章节层级 / 图谱跳数），仅作同分定序用，路径本身由 W77 及
 * 章节索引层计算。
 *
 * 〔边界口径〕路列表为空、k ≤ 0、截断上限 < 1、权重为负、路内 id 重复、命中 id 空白、
 * 路径长度为负、有效路权重和为 0、各路召回全空，全部走 [FusionResult.InsufficientData]
 * 显式分支；禁 `null` 兜底、禁静默降级、禁空白态。阈值与系数集中在本对象常量区。
 */
object SearchRankFusion {

    // ---- 融合参数常量（集中一处，禁散落魔法数） ----

    /**
     * RRF 平滑常数 k：名次项为 `归一权重 / (k + rank)`。
     *
     * 依据：k 越大，首名与次名之间的差距被拉平，融合总序越偏向「多路共现」而非单路名次；
     * k 越小，单路头名的优势越突出。取检索域常用量级 60，调用方可另传覆盖。
     */
    const val DEFAULT_K: Int = 60

    /** 单路保留条数上限：某路命中超出后只保留前 [DEFAULT_MAX_PER_SOURCE] 条，丢弃条数记进跳过明细。 */
    const val DEFAULT_MAX_PER_SOURCE: Int = 50

    /** 融合总序保留条数上限：超出后只保留前 [DEFAULT_MAX_RESULTS] 条，丢弃条数进 PartiallyFused 原因。 */
    const val DEFAULT_MAX_RESULTS: Int = 50

    /** 章节正文默认权重：主体文字命中是最强相关信号，高于其余各路。 */
    const val DEFAULT_WEIGHT_BODY: Float = 1.2f

    /** 批注默认权重：夹批 / 眉批属从属文本，权重次之。 */
    const val DEFAULT_WEIGHT_ANNOTATION: Float = 1.0f

    /** 名物默认权重：器物 / 典故名物命中，与人物路同档，低于正文与批注。 */
    const val DEFAULT_WEIGHT_ARTIFACT: Float = 0.9f

    /** 人物默认权重：人物条目命中，与名物路同档。 */
    const val DEFAULT_WEIGHT_PERSON: Float = 0.9f

    /** 书签默认权重：读者书签命中属个人标记，默认权重最低。 */
    const val DEFAULT_WEIGHT_BOOKMARK: Float = 0.8f

    /**
     * 把多路检索排名列表融合为一个总序。
     *
     * @param sources 各路召回排名：每路按 best → worst 顺序给命中 id 列表；路与路之间
     *   允许同一 id 重复出现（跨路共现累加），同一路内 id 不得重复。
     * @param k RRF 平滑常数；≤ 0 属配置非法，返回 [FusionResult.InsufficientData]。
     * @param maxPerSource 单路保留条数上限；< 1 属配置非法，返回数据不足分支。
     * @param maxResults 融合总序保留条数上限；< 1 属配置非法，返回数据不足分支。
     * @return sealed 四态：[FusionResult.Fused] / [FusionResult.PartiallyFused] /
     *   [FusionResult.SingleSource] / [FusionResult.InsufficientData]。
     */
    fun fuse(
        sources: List<SourceRanking>,
        k: Int = DEFAULT_K,
        maxPerSource: Int = DEFAULT_MAX_PER_SOURCE,
        maxResults: Int = DEFAULT_MAX_RESULTS,
    ): FusionResult {
        // 边界分支一：路列表为空，没有任何召回路可融合，整体信号缺失。
        if (sources.isEmpty()) {
            return FusionResult.InsufficientData(
                "检索路列表为空，须上层回传至少一条召回路（正文 / 批注 / 名物 / 人物 / 书签）",
            )
        }

        // 边界分支二：k ≤ 0，分母非正，RRF 名次项不成立，按配置非法拒绝。
        if (k <= 0) {
            return FusionResult.InsufficientData(
                "RRF 常数非法：k=$k（≤ 0），须 ≥ 1",
            )
        }

        // 边界分支三：截断上限 < 1，一条结果都留不下，按配置非法拒绝。
        if (maxPerSource < 1 || maxResults < 1) {
            return FusionResult.InsufficientData(
                "截断上限非法：maxPerSource=$maxPerSource，maxResults=$maxResults（须均 ≥ 1）",
            )
        }

        // 逐路配置与数据校验：负权重、空白 id、路内重复 id、负路径长，首条非法即拒绝并带定位原因。
        for (source in sources) {
            source.validationFailure()?.let { return it }
        }

        // 有效路 = 召回非空的路；空路单独记账，不参与权重归一分母。
        val active = sources.filter { it.hits.isNotEmpty() }
        val emptySkipped = sources.filter { it.hits.isEmpty() }

        // 边界分支四：各路召回全空，无命中可融合；与「路列表为空」区分开，上层可分别展示空态。
        if (active.isEmpty()) {
            return FusionResult.InsufficientData("各路召回均为空，无命中可融合")
        }

        val weightSum = active.sumOf { it.weight.toDouble() }

        // 边界分支五：有效路权重和为 0，所有命中同分，融合排序无区分度，按配置非法拒绝。
        if (weightSum <= 0.0) {
            return FusionResult.InsufficientData(
                "有效路权重和为 0，融合排序无区分度，须上层回传非负且不全为 0 的权重",
            )
        }

        // 跳过明细：空路先入账；单路截断随后追加，均带保留条数与丢弃条数，不静默丢。
        val skipped = mutableListOf<SkippedSource>()
        emptySkipped.forEach { src ->
            skipped += SkippedSource(
                channel = src.channel,
                reason = "该路召回为空，按剩余有效路归一权重后跳过",
                kept = 0,
                dropped = 0,
            )
        }

        // 归一权重：空路剔除后，剩余路按各自权重占有效权重和的比例取值；相对差保持不变，
        // 绝对量不因空路存在而塌缩。
        val perSource: List<ProcessedSource> = active.map { src ->
            val truncated = src.hits.size > maxPerSource
            val kept = if (truncated) src.hits.take(maxPerSource) else src.hits
            if (truncated) {
                skipped += SkippedSource(
                    channel = src.channel,
                    reason = "该路命中 ${src.hits.size} 条超单路上限 $maxPerSource，" +
                        "保留前 $maxPerSource 条，丢弃 ${src.hits.size - kept.size} 条",
                    kept = kept.size,
                    dropped = src.hits.size - kept.size,
                )
            }
            ProcessedSource(
                channel = src.channel,
                normalizedWeight = src.weight.toDouble() / weightSum,
                hits = kept,
            )
        }

        // 跨路累加：id 为聚合键；贡献明细按路登记名次与单项分数，路径长度跨路取最小值。
        val contributionsById = LinkedHashMap<String, MutableList<SourceContribution>>()
        val shortestPathById = LinkedHashMap<String, Int>()
        for (src in perSource) {
            src.hits.forEachIndexed { index, hit ->
                val rank = index + 1
                val term = src.normalizedWeight / (k + rank)
                val list = contributionsById.getOrPut(hit.id) { mutableListOf() }
                list += SourceContribution(
                    channel = src.channel,
                    rank = rank,
                    score = term,
                    pathLength = hit.pathLength,
                )
                val prev = shortestPathById[hit.id] ?: hit.pathLength
                shortestPathById[hit.id] = minOf(prev, hit.pathLength)
            }
        }

        val entries = contributionsById.map { (id, contribs) ->
            // 贡献明细按路名排序，保证同一 id 两次调用的明细次序一致（确定性）。
            val sortedContribs = contribs.sortedBy { it.channel.name }
            FusedEntry(
                id = id,
                score = sortedContribs.sumOf { it.score },
                bestPathLength = shortestPathById[id] ?: 0,
                contributions = sortedContribs,
            )
        }.sortedWith(
            compareByDescending<FusedEntry> { it.score }
                .thenBy { it.bestPathLength }
                .thenBy { it.id },
        )

        // 融合总序截断：超上限只保留前 maxResults 条，丢弃条数显式记进原因。
        val dropped = if (entries.size > maxResults) entries.size - maxResults else 0
        val ranking = if (entries.size > maxResults) entries.take(maxResults) else entries

        // 路贡献汇总：只统计保留在总序内的条目，便于列表层展示「本条由哪几路推上来」。
        val summaries = FusionChannel.entries.mapNotNull { ch ->
            val inRank = ranking.filter { entry -> entry.contributions.any { it.channel == ch } }
            if (inRank.isEmpty()) return@mapNotNull null
            val channelScore = inRank.sumOf { entry ->
                entry.contributions.filter { it.channel == ch }.sumOf { it.score }
            }
            ChannelContributionSummary(channel = ch, hitCount = inRank.size, totalScore = channelScore)
        }

        // 状态归类：单路退化优先；有空路跳过 / 截断 / 总序丢弃任一发生走部分融合；其余正常融合。
        if (active.size == 1) {
            val only = active.single().channel.name
            val reason = if (skipped.isEmpty()) {
                "仅 $only 一路有召回，退化为单路排序；权重归一后退化路序即该路原序"
            } else {
                "仅 $only 一路有召回；其余 ${skipped.size} 路跳过：" +
                    skipped.joinToString("；") { it.channel.name }
            }
            return FusionResult.SingleSource(ranking, reason)
        }

        if (skipped.isNotEmpty() || dropped > 0) {
            val parts = mutableListOf<String>()
            if (emptySkipped.isNotEmpty()) parts += "${emptySkipped.size} 路召回为空已跳过"
            val truncatedCount = skipped.count { it.dropped > 0 }
            if (truncatedCount > 0) parts += "$truncatedCount 路超单路上限已截断"
            if (dropped > 0) parts += "融合总序超上限 $maxResults，丢弃 $dropped 条"
            return FusionResult.PartiallyFused(
                ranking = ranking,
                skipped = skipped.toList(),
                dropped = dropped,
                reason = parts.joinToString("；"),
            )
        }

        return FusionResult.Fused(ranking = ranking, contributions = summaries)
    }

    // ---- 内部实现 ----

    /** 校验一路输入的合法性；通过返回 null，不通过返回带定位原因的数据不足分支。 */
    private fun SourceRanking.validationFailure(): FusionResult.InsufficientData? {
        // 负权重会反向打压该路命中，属上层配置错误，显式拒绝而不是按 0 权重静默兜底。
        if (weight < 0f) {
            return FusionResult.InsufficientData(
                "路 ${channel.name} 权重为负：weight=$weight，权重不得为负",
            )
        }
        val blank = hits.firstOrNull { it.id.isBlank() }
        if (blank != null) {
            return FusionResult.InsufficientData("路 ${channel.name} 存在空白命中 id，须上层回传有效标识")
        }
        val negativePath = hits.firstOrNull { it.pathLength < 0 }
        if (negativePath != null) {
            return FusionResult.InsufficientData(
                "路 ${channel.name} 命中 ${negativePath.id} 路径长度为负：pathLength=${negativePath.pathLength}",
            )
        }
        // 路内 id 重复意味着名次并列不清，融合时分不清取哪一名，按坏数据拒绝。
        val repeated = hits.map { it.id }
            .groupingBy { it }
            .eachCount()
            .entries.firstOrNull { entry -> entry.value > 1 }
            ?.key
        if (repeated != null) {
            return FusionResult.InsufficientData(
                "路 ${channel.name} 内命中 id「$repeated」重复，路内排名不得并列重复",
            )
        }
        return null
    }

    /** 处理后一路（内部中间态，不外露）：归一权重 + 截断后保留的命中列表。 */
    private data class ProcessedSource(
        val channel: FusionChannel,
        val normalizedWeight: Double,
        val hits: List<SourceHit>,
    )
}

/** 检索路类别：正文 / 批注 / 名物 / 人物 / 书签；融合与贡献明细按路分别记账。 */
enum class FusionChannel {
    /** 章节正文：篇章主体文字命中。 */
    Body,

    /** 批注：夹批、眉批等从属评论文本命中。 */
    Annotation,

    /** 名物：器物、典故、名物条目命中。 */
    Artifact,

    /** 人物：人物条目命中。 */
    Person,

    /** 书签：读者个人书签命中。 */
    Bookmark,
}

/**
 * 单条路内命中（不可变纯数据）。
 *
 * @param id 命中标识；空白属坏数据，融合前拒绝。
 * @param pathLength 路径深度提示（章节层级 / 图谱跳数），仅作同分定序用；路径本身不由本件计算。
 */
data class SourceHit(
    val id: String,
    val pathLength: Int = 0,
)

/**
 * 一路召回排名（不可变纯数据）。
 *
 * @param channel 路类别。
 * @param weight 该路权重；负值拒绝，0 值允许但不产生区分度，有效路权重和为 0 整体拒绝。
 * @param hits 路内排名列表，best → worst；同一路内 id 不得重复。
 */
data class SourceRanking(
    val channel: FusionChannel,
    val weight: Float,
    val hits: List<SourceHit>,
)

/**
 * 一条命中在某一路的贡献明细（可解释）：路类别、路内名次、该项 RRF 分数、该路路径深度。
 *
 * @param channel 贡献来自哪一路。
 * @param rank 路内名次（1 起）。
 * @param score 该项分数：归一权重 / (k + rank)，跨路同 id 各项累加为总分。
 * @param pathLength 该路记录的路径深度；总序同分定序取跨路最小值。
 */
data class SourceContribution(
    val channel: FusionChannel,
    val rank: Int,
    val score: Double,
    val pathLength: Int,
)

/**
 * 融合总序一行结果（不可变纯数据）。
 *
 * @param id 命中标识。
 * @param score 跨路累加总分，只用于相对排序，不映射到界面展示分。
 * @param bestPathLength 跨各路最短路径深度；同分定序时越小越靠前。
 * @param contributions 各路贡献明细，按路名排序；空列表只可能出现在坏数据被拒绝之后。
 */
data class FusedEntry(
    val id: String,
    val score: Double,
    val bestPathLength: Int,
    val contributions: List<SourceContribution>,
)

/**
 * 被跳过 / 被截断的一路明细（可解释）。
 *
 * @param channel 被跳过的路类别。
 * @param reason 跳过口径：空路剔除归一，或超单路上限截断。
 * @param kept 保留条数；空路为 0。
 * @param dropped 丢弃条数；空路为 0，截断路为超出上限部分。
 */
data class SkippedSource(
    val channel: FusionChannel,
    val reason: String,
    val kept: Int,
    val dropped: Int,
)

/**
 * 单路贡献汇总（总序保留范围内）：命中条数与该路计入总序的分数合计。
 *
 * @param channel 路类别。
 * @param hitCount 保留在总序内、由该路贡献的命中条数。
 * @param totalScore 该路计入总序的各项分数合计。
 */
data class ChannelContributionSummary(
    val channel: FusionChannel,
    val hitCount: Int,
    val totalScore: Double,
)

/**
 * 排序融合结果（sealed 四态；每个分支携带定位信息与非空理由，供列表层逐态消费）。
 *
 * 视觉样式不在本件：命中徽标、路别标签墨色、贡献展开形态均由后置皮肤层取值。
 */
sealed class FusionResult {

    /** 正常融合：≥2 条有效路，无空路跳过、无截断、总序未超上限；[contributions] 为各路汇总。 */
    data class Fused(
        val ranking: List<FusedEntry>,
        val contributions: List<ChannelContributionSummary>,
    ) : FusionResult()

    /** 部分融合：存在空路跳过 / 单路截断 / 总序丢弃；[skipped] 为被跳过各路明细，[dropped] 为总序丢弃条数。 */
    data class PartiallyFused(
        val ranking: List<FusedEntry>,
        val skipped: List<SkippedSource>,
        val dropped: Int,
        val reason: String,
    ) : FusionResult()

    /** 单路退化：剔除空路后仅剩一条有效路；[reason] 说明退化口径与被跳过的路。 */
    data class SingleSource(
        val ranking: List<FusedEntry>,
        val reason: String,
    ) : FusionResult()

    /** 数据不足：路列表空、k / 上限非法、负权重、重复 id、空白 id、负路径长、权重和 0、全空召回；[reason] 非空带定位。 */
    data class InsufficientData(val reason: String) : FusionResult()
}
