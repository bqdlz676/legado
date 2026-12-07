package io.legado.app.core.host.inkstickweight

// 双权重排序主机：纯函数集合，不持有状态；同一样例表两次排序名次逐字一致（幂等）。
object InkstickweightHost {

    // 校验 TopK：必须为非负整数；负数无排名语义。
    private fun validateK(k: Int): WeightErrorCode {
        if (k < 0) return WeightErrorCode.K_INVALID
        return WeightErrorCode.OK
    }

    // 校验单条样例：先有限性，再浓度区间，再墨量区间；按此优先级返回首个错误码。
    private fun validateSample(sample: WeightSample): WeightErrorCode {
        val finite = listOf(sample.concentration, sample.amount).all { it.isFinite() }
        if (!finite) return WeightErrorCode.NON_FINITE
        if (sample.concentration < WeightConstants.MIN_CONCENTRATION ||
            sample.concentration > WeightConstants.MAX_CONCENTRATION
        ) {
            return WeightErrorCode.CONCENTRATION_INVALID
        }
        if (sample.amount < WeightConstants.MIN_AMOUNT || sample.amount > WeightConstants.MAX_AMOUNT) {
            return WeightErrorCode.AMOUNT_INVALID
        }
        return WeightErrorCode.OK
    }

    // 墨量归一：除以批次最大墨量；最大墨量为 0 时归一值记 0，避免除零。
    // 为什么先归一：浓度本身在 0 到 1，墨量是毫升量纲，不归一无法同权重相加。
    private fun normalizeAmount(amount: Double, maxAmount: Double): Double {
        if (maxAmount <= 0.0) return 0.0
        return (amount / maxAmount).coerceIn(0.0, 1.0)
    }

    // 单条贡献分解：浓度项加墨量项；两项权重来自所选方案。
    fun contributionOf(sample: WeightSample, scheme: WeightScheme, maxAmount: Double): WeightContribution {
        val concNorm = sample.concentration.coerceIn(0.0, 1.0)
        val amountNorm = normalizeAmount(sample.amount, maxAmount)
        val concPart = scheme.weightConcentration * concNorm
        val amountPart = scheme.weightAmount * amountNorm
        return WeightContribution(concPart, amountPart, concPart + amountPart)
    }

    // 校验入口：样例表整体是否合法，供前置拦截与测试断言。
    fun isValid(samples: List<WeightSample>, k: Int): Boolean {
        if (validateK(k) != WeightErrorCode.OK) return false
        return samples.all { validateSample(it) == WeightErrorCode.OK }
    }

    // 主入口：校验 TopK 与全部样例，归一墨量后按总分降序排，同分按 id 升序兜底保证幂等。
    fun rank(samples: List<WeightSample>, k: Int, scheme: WeightScheme): RankOutcome {
        val kError = validateK(k)
        if (kError != WeightErrorCode.OK) {
            return RankOutcome(false, kError.code, kError.reason, scheme, emptyList())
        }
        for (sample in samples) {
            val error = validateSample(sample)
            if (error != WeightErrorCode.OK) {
                return RankOutcome(false, error.code, error.reason, scheme, emptyList())
            }
        }
        val maxAmount = samples.maxOfOrNull { it.amount } ?: 0.0
        val scored = samples.map { sample ->
            val contribution = contributionOf(sample, scheme, maxAmount)
            sample to contribution
        }
        val sorted = scored.sortedWith(
            compareByDescending<Pair<WeightSample, WeightContribution>> { it.second.total }
                .thenBy { it.first.id }
        )
        val topCount = if (k > sorted.size) sorted.size else k
        val rows = sorted.take(topCount).mapIndexed { index, pair ->
            RankedRow(pair.first, pair.second, index + 1)
        }
        return RankOutcome(true, WeightErrorCode.OK.code, WeightErrorCode.OK.reason, scheme, rows)
    }

    // 便捷重载：默认均权方案。
    fun rank(samples: List<WeightSample>, k: Int): RankOutcome {
        return rank(samples, k, WeightScheme.BALANCED)
    }

    // 榜首编号：空表返 EMPTY_TOP_ID 占位，不返 null。
    fun topId(outcome: RankOutcome): String {
        return outcome.rows.firstOrNull()?.sample?.id ?: WeightConstants.EMPTY_TOP_ID
    }

    // 分解说明：把两项得分拼成短句，供清单行内展示。
    fun explain(row: RankedRow): String {
        val c = row.contribution
        return "${row.sample.id}：浓度项 ${c.concPart}，墨量项 ${c.amountPart}，合计 ${c.total}"
    }

    // 方案切换对照：同一样例表分别跑两套方案，返榜首与一致性；供权重取向对比。
    fun compareSchemes(samples: List<WeightSample>): SchemeComparison {
        val balanced = rank(samples, samples.size, WeightScheme.BALANCED)
        val dark = rank(samples, samples.size, WeightScheme.DARK_PRIOR)
        val balancedTop = topId(balanced)
        val darkTop = topId(dark)
        val avgConcShare = averageShare(balanced.rows, true)
        val avgAmountShare = averageShare(balanced.rows, false)
        return SchemeComparison(
            balancedTop,
            darkTop,
            balancedTop == darkTop && balancedTop != WeightConstants.EMPTY_TOP_ID,
            avgConcShare,
            avgAmountShare
        )
    }

    // 平均贡献占比：按项求均值；空表记 0。
    private fun averageShare(rows: List<RankedRow>, conc: Boolean): Double {
        if (rows.isEmpty()) return 0.0
        val values = rows.map {
            val total = it.contribution.total
            if (total <= 0.0) 0.0 else {
                val part = if (conc) it.contribution.concPart else it.contribution.amountPart
                part / total
            }
        }
        return values.average()
    }

    // 按方案名排序：方案名未知名归均权，保证外部传入文案总有兜底。
    fun rankByLabel(samples: List<WeightSample>, k: Int, schemeLabel: String): RankOutcome {
        return rank(samples, k, WeightScheme.byLabel(schemeLabel))
    }

    // 单条总分：供清单行内单独取分；样例非法时返 0，不抛异常。
    fun scoreOf(sample: WeightSample, scheme: WeightScheme, maxAmount: Double): Double {
        return contributionOf(sample, scheme, maxAmount).total
    }

    // 过滤合法样例：非法条目剔除并丢弃，供只看可排行子集的场景。
    fun validSamples(samples: List<WeightSample>): List<WeightSample> {
        return samples.filter { validateSample(it) == WeightErrorCode.OK }
    }

    // 批次最大墨量：空表或全零记 0，作为归一除数的兜底。
    fun maxAmountOf(samples: List<WeightSample>): Double {
        return samples.maxOfOrNull { it.amount } ?: 0.0
    }
}
