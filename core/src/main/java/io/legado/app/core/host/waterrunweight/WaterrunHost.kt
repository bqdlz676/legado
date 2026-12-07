package io.legado.app.core.host.waterrunweight

/**
 * 双权重排序入口（Host 层）。
 *
 * 流程：剔坏条 → 求总量 → 逐条算份额与两段贡献 → 合成得分 → 确定性排序 → 切片 TopK。
 * 全程不抛异常；空批、零总量都返回确定结果对象。
 */
class WaterrunHost {

    /**
     * 按指定方案排序。
     *
     * 排序确定性：得分降序，同分按 id 字典序升序兜底。
     * 为什么必须加第二键：否则同分会受输入顺序影响，重复排序名次漂移，
     * 幂等测试与界面稳定展示都会出问题。
     *
     * @param items 屋面条目
     * @param scheme 权重方案（均衡 / 面积优先）
     * @param topK 取前 K 条；K 小于等于 0 时切片为空，不报错
     */
    fun rank(
        items: List<WaterrunItem>,
        scheme: WeightScheme,
        topK: Int
    ): WaterrunRankResult {
        val valid = items.filter { WaterrunGuard.isValid(it) }
        val invalid = items.filter { !WaterrunGuard.isValid(it) }
        val invalidIds = invalid.map { it.id.ifBlank { "未命名" } }

        val totalArea = WaterrunGuard.sumArea(valid)
        val totalHours = WaterrunGuard.sumHours(valid)

        // 逐条分解：份额先算，再按方案权重拆成两段贡献，得分是两段之和。
        // 二阶影响：面积与工时分别归一化，避免工时单位（小时）量纲压制面积；
        // 权重只在归一化之后生效，换方案时两条线的相对位置才可比。
        val scored = valid.map { item ->
            val areaShare = WaterrunGuard.share(item.areaM2, totalArea)
            val hourShare = WaterrunGuard.share(item.workHours, totalHours)
            val areaContrib = scheme.areaWeight * areaShare
            val hourContrib = scheme.hourWeight * hourShare
            val score = areaContrib + hourContrib
            WaterrunScore(
                id = item.id,
                areaShare = areaShare,
                hourShare = hourShare,
                areaContrib = areaContrib,
                hourContrib = hourContrib,
                score = score,
                areaMixRatio = WaterrunGuard.mixRatio(areaContrib, score),
                hourMixRatio = WaterrunGuard.mixRatio(hourContrib, score),
                rank = 0,
                reportable = WaterrunGuard.isReportable(areaShare, hourShare)
            )
        }

        val ordered = scored.sortedWith(
            compareByDescending<WaterrunScore> { it.score }.thenBy { it.id }
        )

        // 名次在排好序的列表上顺次赋值，保证与切片结果一致。
        val ranked = ordered.mapIndexed { index, s -> s.copy(rank = index + 1) }
        val k = topK.coerceAtLeast(0)
        val top = ranked.take(k)

        return WaterrunRankResult(
            scheme = scheme,
            scores = ranked,
            topK = top,
            validCount = valid.size,
            invalidCount = invalid.size,
            invalidIds = invalidIds,
            reportableCount = ranked.count { it.reportable },
            reportableIds = ranked.filter { it.reportable }.map { it.id }
        )
    }

    /** 便捷重载：默认均衡方案、取全量。 */
    fun rank(items: List<WaterrunItem>): WaterrunRankResult =
        rank(items, WeightScheme.BALANCED, WaterrunConst.DEFAULT_TOP_K)

    /**
     * 两套方案并排对比：同一份条目分别排序，供排程看权重切换带来的名次变化。
     * 为什么返回两张结果而不是合并表：两套口径的份额基准一致，名次各自独立，
     * 合并会模糊“哪条是换方案才上榜”的判断。
     */
    fun compareSchemes(items: List<WaterrunItem>): Map<WeightScheme, WaterrunRankResult> =
        mapOf(
            WeightScheme.BALANCED to rank(items, WeightScheme.BALANCED, WaterrunConst.DEFAULT_TOP_K),
            WeightScheme.AREA_FIRST to rank(items, WeightScheme.AREA_FIRST, WaterrunConst.DEFAULT_TOP_K)
        )

    /** 从一批得分里挑出可上报条目，保持原有名次顺序。 */
    fun filterReportable(scores: List<WaterrunScore>): List<WaterrunScore> =
        scores.filter { it.reportable }

    /** 按指定方案排序的简写入口，默认取头部条数。 */
    fun rankScheme(items: List<WaterrunItem>, scheme: WeightScheme): WaterrunRankResult =
        rank(items, scheme, WaterrunConst.HEAD_SIZE)

    /** 取头部条目：名次在头部条数以内，保持名次顺序。 */
    fun headScores(result: WaterrunRankResult): List<WaterrunScore> =
        result.scores.filter { it.rank <= WaterrunConst.HEAD_SIZE }

    /** 取尾部条目：名次落在末段，供收尾跟进。 */
    fun tailScores(result: WaterrunRankResult): List<WaterrunScore> {
        val n = result.scores.size
        return result.scores.filter { it.rank > n - WaterrunConst.TAIL_SIZE }
    }

    /** 头部标识列表的简写入口，供面板直接取标题行。 */
    fun headIdsOf(result: WaterrunRankResult): List<String> =
        headScores(result).map { it.id }

    /** 可上报标识列表的简写入口，供表单回查长尾条目。 */
    fun reportableIdsOf(result: WaterrunRankResult): List<String> =
        result.reportableIds

    /** 单条得分档位标签，供列表行内标注。 */
    fun scoreTier(score: Double): String = WaterrunGuard.scoreTier(score)

    /** 各得分档位条数：优先 / 常规 / 长尾，供面板看批次结构。 */
    fun tierBreakdown(result: WaterrunRankResult): Map<String, Int> {
        val map = HashMap<String, Int>()
        for (s in result.scores) {
            val tier = WaterrunGuard.scoreTier(s.score)
            map[tier] = (map[tier] ?: 0) + 1
        }
        return map
    }

    /**
     * 两套方案榜首对照：返回 (均衡榜首 id, 面积优先榜首 id)。
     * 为什么只取榜首：换方案时最该关注的是头名是否易主，中段名次波动属正常；
     * 榜首相同说明两套口径对优先项判断一致，可放心排程。
     */
    fun switchTopIds(items: List<WaterrunItem>): Pair<String, String> {
        val balanced = rank(items, WeightScheme.BALANCED, 1)
        val areaFirst = rank(items, WeightScheme.AREA_FIRST, 1)
        val bTop = balanced.topK.firstOrNull()?.id ?: "无"
        val aTop = areaFirst.topK.firstOrNull()?.id ?: "无"
        return Pair(bTop, aTop)
    }
}
