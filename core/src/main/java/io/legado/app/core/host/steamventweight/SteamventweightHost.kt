package io.legado.app.core.host.steamventweight

// 宿主件：校验候选、归一化双指标、加权排序与贡献分解；所有分支返回确定对象。

class SteamventweightHost {

    // 当前状态，初始为 Idle；同一份候选重复排序结果幂等。
    private var state: RankState = RankState.Idle

    /** 读取当前状态的只读视图；不向外暴露可变引用。 */
    fun state(): RankState = state

    /** 候选与 K 校验：先查空表与 K，再逐项查非数值与负值；返回 null 表示通过。 */
    private fun validate(items: List<VentItem>, topK: Int): WeightErrorCode? {
        // 空候选最先拦：无对象可排，后续归一化也无分母可取。
        if (items.size < WeightBounds.MIN_CANDIDATES) {
            return WeightErrorCode.EMPTY_CANDIDATES
        }
        // K 非法：小于一层无榜单可出；大于上限交由出口截断，不判错。
        if (topK < 1) {
            return WeightErrorCode.K_INVALID
        }
        for (item in items) {
            // 非数值先拦：NaN/无穷会污染归一化与加权，必须逐项短路。
            if (item.steamFlux.isNaN() || item.steamFlux.isInfinite() ||
                item.bambooCost.isNaN() || item.bambooCost.isInfinite()
            ) {
                return WeightErrorCode.ITEM_NAN
            }
            // 负通量单独记：通量是产出指标，负值无工艺含义。
            if (item.steamFlux < 0.0) {
                return WeightErrorCode.FLUX_NEGATIVE
            }
            // 负耗篾单独记：耗篾是投入指标，负值无工艺含义。
            if (item.bambooCost < 0.0) {
                return WeightErrorCode.BAMBOO_NEGATIVE
            }
        }
        return null
    }

    /** 蒸汽段归一化：通量除以候选最大通量；最大为零时整段记 0，避免除零。 */
    private fun fluxScore(flux: Double, maxFlux: Double): Double {
        return if (maxFlux == 0.0) 0.0 else flux / maxFlux
    }

    /** 耗篾段归一化：耗篾越少得分越高，故取 1 - 成本/最大成本；最大为零记满分。 */
    private fun bambooScore(cost: Double, maxBamboo: Double): Double {
        return if (maxBamboo == 0.0) 1.0 else 1.0 - cost / maxBamboo
    }

    /** 主入口：校验通过后归一化、加权、排序、截 TopK 并出分解表；非法包成 Invalid。 */
    fun rank(items: List<VentItem>, scheme: WeightScheme, topK: Int): RankResult {
        val code = validate(items, topK)
        if (code != null) {
            val reason = when (code) {
                WeightErrorCode.EMPTY_CANDIDATES -> "候选笼品为空，无法排序"
                WeightErrorCode.ITEM_NAN -> "候选指标含 NaN 或无穷"
                WeightErrorCode.FLUX_NEGATIVE -> "蒸汽通量为负"
                WeightErrorCode.BAMBOO_NEGATIVE -> "耗篾量为负"
                WeightErrorCode.K_INVALID -> "TopK 小于 1"
            }
            return RankResult.Invalid(code, reason)
        }
        // 取两段最大值作为归一化分母；分母已在打分函数内判零保护。
        val maxFlux = items.maxOf { it.steamFlux }
        val maxBamboo = items.maxOf { it.bambooCost }
        // 逐项加权：分段得分先落表，再合成总分，便于事后拆段复核。
        val scored = items.map { item ->
            val fScore = fluxScore(item.steamFlux, maxFlux)
            val bScore = bambooScore(item.bambooCost, maxBamboo)
            val steamSegment = scheme.steamWeight * fScore
            val bambooSegment = scheme.bambooWeight * bScore
            val score = steamSegment + bambooSegment
            ItemBreakdown(
                itemId = item.id,
                rank = 0,
                score = score,
                steamSegment = steamSegment,
                bambooSegment = bambooSegment,
                steamShare = 0.0,
                bambooShare = 0.0,
            )
        }
        // 排序：总分降序；同分按编号升序，保证同分时榜单仍确定可复现。
        val ordered = scored.sortedWith(
            compareByDescending<ItemBreakdown> { it.score }.thenBy { it.itemId }
        )
        // TopK 截断：K 大于候选数时全量返回，不额外补空位。
        val limit = minOf(topK, ordered.size)
        val top = ordered.take(limit)
        // 占比分解：分段得分除以总分；总分零时两段占比都记 0，避免除零。
        val withShare = top.map { b ->
            val shareSteam = if (b.score == 0.0) 0.0 else b.steamSegment / b.score
            val shareBamboo = if (b.score == 0.0) 0.0 else b.bambooSegment / b.score
            b.copy(
                rank = top.indexOf(b) + 1,
                steamShare = shareSteam,
                bambooShare = shareBamboo,
            )
        }
        return RankResult.Ranked(
            ordered = withShare,
            scheme = scheme,
            requestedTopK = topK,
            returnedCount = withShare.size,
        )
    }

    /**
     * 双方案对照：同一候选分别按均衡与省篾优先各排一遍，
     * 便于上层比较两套口径下的位次差异；两套结果互不影响。
     */
    fun compareSchemes(items: List<VentItem>, topK: Int): Map<WeightScheme, RankResult> {
        return mapOf(
            WeightScheme.BALANCED to rank(items, WeightScheme.BALANCED, topK),
            WeightScheme.BAMBOO_SAVING to rank(items, WeightScheme.BAMBOO_SAVING, topK),
        )
    }

    /** 取方案两段权重：蒸汽段在前、耗篾段在后，便于外部核对权重和为 1。 */
    fun weightsOf(scheme: WeightScheme): Pair<Double, Double> =
        scheme.steamWeight to scheme.bambooWeight

    /** 榜单摘要：从已出榜结果提取首名、方案名、条目数与均分；空榜返回 Empty。 */
    fun summarize(ranked: RankResult.Ranked): RankSummary {
        if (ranked.ordered.isEmpty()) {
            return RankSummary.Empty.copy(schemeLabel = ranked.scheme.display())
        }
        val avg = ranked.ordered.sumOf { it.score } / ranked.ordered.size
        return RankSummary(
            topItemId = ranked.ordered.first().itemId,
            schemeLabel = ranked.scheme.display(),
            itemCount = ranked.ordered.size,
            avgScore = avg,
        )
    }

    /** 事件驱动入口：按事件类型迁移状态；Reset 回到 Idle。 */
    fun handle(event: RankHostEvent): RankState {
        state = when (event) {
            is RankHostEvent.RankRequested -> when (val r = rank(event.items, event.scheme, event.topK)) {
                is RankResult.Ranked -> RankState.Ranked(r)
                is RankResult.Invalid -> RankState.Failed(r.errorCode, r.reason)
            }
            RankHostEvent.Reset -> RankState.Idle
        }
        return state
    }
}
