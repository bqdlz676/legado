package io.legado.app.core.host.orecartweight

/**
 * 双权重排序宿主：按可采体积与品位加权算总分，输出降序全量清单与 TopK。
 * 分层理由：Model 定数据结构，Host 定归一、加权、排序与兜底，Stats 只做总账聚合。
 */
class OrecartweightHost {

    /**
     * 排序主入口：清单为空或 TopK 为负时返回确定错误对象，不抛异常。
     */
    fun rank(segments: List<SegmentInput>, scheme: WeightScheme, topK: Int): WeightRank {
        // 空清单：无可排条目，直接返回空结果与 3001，避免后续除零
        if (segments.isEmpty()) {
            return WeightRank(scheme, emptyList(), emptyList(), 3001, "矿段清单为空")
        }
        // TopK 为负属于调用口径错误：记 3002，全量清单也不回传，防止误用截断结果
        if (topK < 0) {
            return WeightRank(scheme, emptyList(), emptyList(), 3002, "TopK 数为负")
        }

        // 先清洗每条的体积与品位：非有限值归零，品位截断到 [0,1]，段号缺失给占位号
        val cleaned = segments.mapIndexed { index, raw ->
            val volume = cleanVolume(raw.volume)
            val grade = cleanGrade(raw.grade)
            val id = if (raw.segmentId.isBlank()) "seg-${index + 1}" else raw.segmentId
            CleanSegment(id, volume, grade)
        }

        // 体积归一以清单内最大体积为分母；最大体积非正时全部归 0，杜绝除零
        val maxVolume = cleaned.maxOf { it.volume }
        val items = cleaned.map { seg ->
            val normalizedVolume = if (maxVolume > 0.0) seg.volume / maxVolume else 0.0
            val normalizedGrade = seg.grade
            val volumeContribution = scheme.volumeWeight * normalizedVolume
            val gradeContribution = scheme.gradeWeight * normalizedGrade
            val score = volumeContribution + gradeContribution
            // 贡献占比：两段贡献各除总分；总分非零时占比相加为一，总分零时对半兜底
            val volumeShare = if (score > 0.0) volumeContribution / score else 0.5
            val gradeShare = if (score > 0.0) gradeContribution / score else 0.5
            WeightedSegment(
                segmentId = seg.id,
                score = score,
                normalizedVolume = normalizedVolume,
                normalizedGrade = normalizedGrade,
                volumeShare = volumeShare,
                gradeShare = gradeShare,
                volumeWeight = scheme.volumeWeight,
                gradeWeight = scheme.gradeWeight,
                rawVolume = seg.volume,
                rawGrade = seg.grade
            )
        }

        // 降序排序：总分高者在前；同分按段号升序兜底，保证重复调用排序结果稳定
        val sorted = items.sortedWith(
            compareByDescending<WeightedSegment> { it.score }.thenBy { it.segmentId }
        )
        val picked = if (topK == 0) emptyList() else sorted.take(topK)

        return WeightRank(scheme, sorted, picked, 0, "排序完成")
    }

    /**
     * 便捷重载：不指定 TopK 时回传全量排序结果。
     */
    fun rank(segments: List<SegmentInput>, scheme: WeightScheme): WeightRank {
        return rank(segments, scheme, segments.size)
    }

    /**
     * 两套方案同排：返回均衡与品位优先两份总账，便于对照榜首是否换位。
     * 清单为空时两份总账均带 3001，不抛异常。
     */
    fun rankBoth(segments: List<SegmentInput>): Map<WeightScheme, WeightRank> {
        return mapOf(
            WeightScheme.BALANCED to rank(segments, WeightScheme.BALANCED),
            WeightScheme.GRADE_FIRST to rank(segments, WeightScheme.GRADE_FIRST)
        )
    }

    /**
     * 方案对照：取两套方案榜首段号，判断是否换位并给出结论文字。
     */
    fun compareSchemes(segments: List<SegmentInput>): SchemeComparison {
        val both = rankBoth(segments)
        val balancedTop = both[WeightScheme.BALANCED]?.items?.firstOrNull()?.segmentId ?: ""
        val gradeTop = both[WeightScheme.GRADE_FIRST]?.items?.firstOrNull()?.segmentId ?: ""
        val topChanged = balancedTop.isNotBlank() && gradeTop.isNotBlank() && balancedTop != gradeTop
        val note = if (topChanged) "切换到品位优先方案后榜首换位" else "两套方案榜首一致"
        return SchemeComparison(balancedTop, gradeTop, topChanged, note)
    }

    /**
     * 单条贡献分解：把加权贡献值与占比拆成独立结构，供注记页逐条列出来源。
     */
    fun breakdown(item: WeightedSegment): ContributionBreakdown {
        val volumeContribution = item.volumeWeight * item.normalizedVolume
        val gradeContribution = item.gradeWeight * item.normalizedGrade
        return ContributionBreakdown(
            segmentId = item.segmentId,
            volumeContribution = volumeContribution,
            gradeContribution = gradeContribution,
            volumeShare = item.volumeShare,
            gradeShare = item.gradeShare
        )
    }

    /**
     * 前列段号：取排序清单前 K 条段号；K 大于清单长度时按实际条数返回。
     */
    fun topIds(rank: WeightRank, k: Int): List<String> {
        if (!rank.isOk || k <= 0) return emptyList()
        return rank.items.take(k).map { it.segmentId }
    }

    /**
     * 最高品位段号：按清洗后品位取首条；并列按段号升序，空清单返回空串。
     */
    fun highestGradeId(items: List<WeightedSegment>): String {
        return items.maxWithOrNull(
            compareByDescending<WeightedSegment> { it.rawGrade }.thenBy { it.segmentId }
        )?.segmentId ?: ""
    }

    /**
     * 最大体积段号：按清洗后体积取首条；并列按段号升序，空清单返回空串。
     */
    fun largestVolumeId(items: List<WeightedSegment>): String {
        return items.maxWithOrNull(
            compareByDescending<WeightedSegment> { it.rawVolume }.thenBy { it.segmentId }
        )?.segmentId ?: ""
    }

    /**
     * 加权总分 standalone 口径：传入两段归一值与方案，返回加权和。
     * 适用条件：归一已由调用方完成；本方法只做线性加权，不再清洗入参。
     */
    fun scoreOf(normalizedVolume: Double, normalizedGrade: Double, scheme: WeightScheme): Double {
        return scheme.volumeWeight * normalizedVolume + scheme.gradeWeight * normalizedGrade
    }

    /**
     * 贡献一行文字：拼出体积段与品位段占比，供注记列表直接展示。
     */
    fun contributionText(item: WeightedSegment): String {
        return "体积占比 ${(item.volumeShare * 100).toInt()}%，品位占比 ${(item.gradeShare * 100).toInt()}%"
    }

    /**
     * 体积清洗：非有限值或负值一律按 0 处理。
     * 为什么不归一到最小正值：残误体积应视为无体量，而不是小体量。
     */
    private fun cleanVolume(volume: Double): Double {
        if (!volume.isFinite() || volume < 0.0) return 0.0
        return volume
    }

    /**
     * 品位清洗：非有限值按 0；有限值截断到 [0, 1]。
     * 为什么截断而非报错：品位越界常为记述笔误，截断后仍可参与相对排序。
     */
    private fun cleanGrade(grade: Double): Double {
        if (!grade.isFinite()) return 0.0
        return grade.coerceIn(0.0, 1.0)
    }

    /**
     * 按体积降序的段号清单：体量排序的旁证口径，与加权总分排序分开列示。
     */
    fun volumeRankedIds(items: List<WeightedSegment>): List<String> {
        return items.sortedByDescending { it.rawVolume }.map { it.segmentId }
    }

    /**
     * 按品位降序的段号清单：品位排序的旁证口径，并列按段号升序保持稳定。
     */
    fun gradeRankedIds(items: List<WeightedSegment>): List<String> {
        return items.sortedWith(
            compareByDescending<WeightedSegment> { it.rawGrade }.thenBy { it.segmentId }
        ).map { it.segmentId }
    }

    /**
     * 高于品位阈值的段号清单：阈值越界时截断到 [0, 1]，返回原排序中的先后次序。
     */
    fun segmentsAboveGrade(items: List<WeightedSegment>, threshold: Double): List<String> {
        val floor = threshold.coerceIn(0.0, 1.0)
        return items.filter { it.rawGrade >= floor }.map { it.segmentId }
    }

    /**
     * 方案标签：直接回传方案人读名，供注记页统一展示，避免各处手抄方案名。
     */
    fun schemeLabel(scheme: WeightScheme): String = scheme.label

    /**
     * 清单平均品位段占比：反映整批条目高分更依赖品位还是体积；空清单返回零。
     */
    fun averageGradeShare(items: List<WeightedSegment>): Double {
        if (items.isEmpty()) return 0.0
        return items.sumOf { it.gradeShare } / items.size
    }

    /**
     * 空清单总账工厂：统一生成 3001 错误结果，避免各处手搭空 Rank 口径不一致。
     */
    fun emptyRank(scheme: WeightScheme): WeightRank {
        return WeightRank(scheme, emptyList(), emptyList(), 3001, "矿段清单为空")
    }

    /**
     * 排序一行描述：方案名、条目数与榜首段号；无效总账返回中性提示。
     */
    fun rankDescription(rank: WeightRank): String {
        if (!rank.isOk) return "排序无效：${rank.message}"
        val top = rank.items.firstOrNull()?.segmentId ?: ""
        return "${rank.scheme.label}方案，共 ${rank.items.size} 段，榜首 $top"
    }

    /**
     * 品位分档段号：低品位低于 0.3，中品位 0.3 到 0.7，高品位高于 0.7。
     * 阈值口径与注记常用的富矿分界一致；并列段按原排序次序列入对应档。
     */
    fun gradeBands(items: List<WeightedSegment>): Map<String, List<String>> {
        val low = mutableListOf<String>()
        val mid = mutableListOf<String>()
        val high = mutableListOf<String>()
        for (item in items) {
            when {
                item.rawGrade < 0.3 -> low.add(item.segmentId)
                item.rawGrade <= 0.7 -> mid.add(item.segmentId)
                else -> high.add(item.segmentId)
            }
        }
        return mapOf("low" to low, "mid" to mid, "high" to high)
    }

    /** 清洗后的内部条目：仅 Host 内部传递使用，不外露 */
    private data class CleanSegment(val id: String, val volume: Double, val grade: Double)
}
