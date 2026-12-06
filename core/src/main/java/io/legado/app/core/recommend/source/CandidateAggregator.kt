package io.legado.app.core.recommend.source

/**
 * 候选源聚合器：把书架 / 标签 / 阅读历史 / 进度等多个来源的原始条目归一成统一候选模型，并带来源权重。
 *
 * 为什么需要它：上游各候选源（书架、标签浏览、历史、在读书架）吐出来的字段口径不一、同一本书会被
 * 多个源重复推荐；打分 / 多样性 / 抑制各环节只应对一份归一后的清单，重复归并与来源加权必须在入口
 * 一次做完，避免下游重复清洗。本件纯 JVM：不读存储、不起线程、不读系统时钟、不 import `android.*`
 * 与 `io.legado.app.ui.*`；时间戳只随候选带入，函数本身不产生时刻。
 *
 * 〔口径〕
 * - 确定性：同入参两次调用，归一后清单顺序、权重、合并计数逐字段一致；输出按首次出现顺序保稳定序。
 * - 跨源同 id 合并：字段以首次出现为准；各来源权重按来源类别累加，总分封顶 [SOURCE_WEIGHT_CAP]；
 *   来源计数递增，首源保留首次命中的类别。
 * - 非法输入（id 空白 / 纯空白）进 [AggregationResult.invalidIds]，不抛异常；重复 id 的后续副本
 *   记入 [AggregationResult.duplicatedIds]，不覆盖首条。
 */
object CandidateAggregator {

    /** 单个来源命中的默认权重：兜底一档中性来源分，低于同作者 / 续读等主信号。 */
    const val DEFAULT_SOURCE_WEIGHT: Double = 1.0

    /** 合并后来源权重上限：防止同一本书被五六个来源反复命中把来源分堆成绝对主导。 */
    const val SOURCE_WEIGHT_CAP: Double = 2.0

    /**
     * 候选来源类别：标明一条原始条目由哪一路召回，供下游按来源调权与回源核对。
     */
    enum class SourceKind {
        /** 书架存量：用户已加入书架的书。 */
        SHELF,

        /** 标签浏览：按偏好标签召回。 */
        TAG,

        /** 阅读历史：近期读过的书。 */
        HISTORY,

        /** 进度续读：按阅读进度召回的在读条目。 */
        PROGRESS,

        /** 发现 / 新书：书库其他规则召回的候选。 */
        DISCOVERY,
    }

    /**
     * 单源原始条目（不可变纯数据；聚合函数只读它，不就地改字段）。
     *
     * @param kind 来源类别。
     * @param id 稳定书标识；空白判非法，重复 id 后续副本记重复清单。
     * @param title 书名（留痕用，不参与归并打分）。
     * @param author 作者；归一比时由下游归一化。
     * @param tags 标签集合。
     * @param seriesName 系列名；`null` / 空白视为无系列。
     * @param progress 阅读进度 0..1；越界由下游夹紧，本件不拒候选。
     * @param lastOpenedAt 最近打开时刻（毫秒 epoch）；≤0 视为从未打开。
     * @param finished 是否已读完。
     * @param abandoned 是否已弃。
     * @param sourceWeight 本来源给出的权重；负值夹紧为 0，非有限数按 0 处理。
     */
    data class RawCandidate(
        val kind: SourceKind,
        val id: String,
        val title: String,
        val author: String,
        val tags: Set<String>,
        val seriesName: String?,
        val progress: Double,
        val lastOpenedAt: Long,
        val finished: Boolean,
        val abandoned: Boolean,
        val sourceWeight: Double = DEFAULT_SOURCE_WEIGHT,
    )

    /**
     * 归一后统一候选（不可变）：聚合出口模型，下游打分 / 多样性 / 抑制 / 补位全部只认这件模型。
     *
     * @param sourceWeights 按来源类别登记的权重（同类别多次命中累加）。
     * @param mergedWeight 合并总权重，封顶 [SOURCE_WEIGHT_CAP]。
     * @param firstSource 首次命中的来源类别。
     * @param sourceCount 命中本书的来源路数（去重后的类别数）。
     */
    data class UnifiedCandidate(
        val id: String,
        val title: String,
        val author: String,
        val tags: Set<String>,
        val seriesName: String?,
        val progress: Double,
        val lastOpenedAt: Long,
        val finished: Boolean,
        val abandoned: Boolean,
        val sourceWeights: Map<SourceKind, Double>,
        val mergedWeight: Double,
        val firstSource: SourceKind,
        val sourceCount: Int,
    )

    /** 聚合结果：归一清单 + 重复 id 清单 + 非法 id 清单，三态留痕便于回源核对。 */
    data class AggregationResult(
        val candidates: List<UnifiedCandidate>,
        val duplicatedIds: List<String>,
        val invalidIds: List<String>,
    )

    /**
     * 聚合多路原始条目：逐条目校验 → 同 id 合并 → 产出稳定序归一清单。
     *
     * @param raw 原始条目列表；顺序即召回顺序，0 起始。
     */
    fun aggregate(raw: List<RawCandidate>): AggregationResult {
        val merged = LinkedHashMap<String, UnifiedCandidate>()
        val duplicatedIds = mutableListOf<String>()
        val invalidIds = mutableListOf<String>()

        for (item in raw) {
            val id = item.id.trim()
            if (id.isEmpty()) {
                invalidIds.add(item.id)
                continue
            }
            val existing = merged[id]
            if (existing != null) {
                duplicatedIds.add(id)
                merged[id] = mergeDuplicate(existing, item)
                continue
            }
            merged[id] = toUnified(item)
        }

        return AggregationResult(
            candidates = merged.values.toList(),
            duplicatedIds = duplicatedIds,
            invalidIds = invalidIds,
        )
    }

    /** 首条入库：来源权重登记表只放本条来源。 */
    private fun toUnified(item: RawCandidate): UnifiedCandidate {
        val weight = clampWeight(item.sourceWeight)
        return UnifiedCandidate(
            id = item.id.trim(),
            title = item.title,
            author = item.author,
            tags = item.tags,
            seriesName = item.seriesName,
            progress = item.progress,
            lastOpenedAt = item.lastOpenedAt,
            finished = item.finished,
            abandoned = item.abandoned,
            sourceWeights = mapOf(item.kind to weight),
            mergedWeight = weight.coerceAtMost(SOURCE_WEIGHT_CAP),
            firstSource = item.kind,
            sourceCount = 1,
        )
    }

    /** 跨源重复合并：首条字段保留，来源权重按类别累加并封顶，来源计数 +1。 */
    private fun mergeDuplicate(base: UnifiedCandidate, extra: RawCandidate): UnifiedCandidate {
        val extraWeight = clampWeight(extra.sourceWeight)
        val weights = LinkedHashMap(base.sourceWeights)
        weights[extra.kind] = (weights[extra.kind] ?: 0.0) + extraWeight
        val merged = weights.values.sum().coerceAtMost(SOURCE_WEIGHT_CAP)
        return base.copy(
            sourceWeights = weights,
            mergedWeight = merged,
            sourceCount = weights.size,
        )
    }

    /** 权重夹紧：负分 / NaN / 无穷一律落 0，避免脏权重把总分带偏。 */
    private fun clampWeight(weight: Double): Double =
        if (weight.isFinite() && weight > 0.0) weight else 0.0
}
