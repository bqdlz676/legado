package io.legado.app.core.host.colorfastweight

/**
 * 双权重排序宿主（纯 JVM，不取系统钟、不做 IO、不抛异常）。
 *
 * 打分链：仿真度归一到 0–1；耗绸量按本批最大耗绸折算成省绸分（越省越高）；
 * 两段各乘方案权重求和得综合分；再拆出两段贡献占比。排序按综合分降序，
 * 平局按 id 升序兜底，保证同批多次排序结果稳定。
 */
class ColorfastweightHost {

    /** 默认方案排序入口：便于不传方案时走均衡口径。 */
    fun rank(candidates: List<BloomCandidate>, topK: Int): WeightReport =
        rank(candidates, WeightScheme.BALANCED, topK)

    /**
     * 全参排序入口：指定方案与 TopK 条数。
     * 为什么校验、归一化、折算与排序收口在这一个入口：非法候选剔除、省绸归一分母与打平次序
     * 只此一处确定，外部不另复刻权重折算，避免同批多次排序名次或占比漂移。
     */
    fun rank(
        candidates: List<BloomCandidate>,
        scheme: WeightScheme,
        topK: Int,
    ): WeightReport {
        // 先剔非法候选：NaN、负值不参与打分，计入 skipped，不抛异常。
        val evaluable = candidates.filter { WeightSpec.isEvaluable(it) }
        val skipped = candidates.size - evaluable.size

        // 本批最大耗绸量：作省绸分归一化分母；为零（全零耗绸）时不除零，省绸分全取 1。
        val maxConsumption = evaluable.maxOfOrNull { it.consumption } ?: 0.0

        val scored = evaluable.map { c ->
            val fidelityScore = c.fidelity.coerceIn(0.0, WeightSpec.FIDELITY_MAX) /
                WeightSpec.FIDELITY_MAX
            val economyScore = if (maxConsumption > 0.0) {
                1.0 - c.consumption / maxConsumption
            } else {
                1.0
            }
            val fidelityPart = scheme.fidelityWeight * fidelityScore
            val economyPart = scheme.economyWeight * economyScore
            val total = fidelityPart + economyPart

            // 贡献占比：综合分为零（两段都挂零）时各摊一半，避免除零且占比和仍为 1。
            val fidelityShare = if (total > 0.0) fidelityPart / total else 0.5
            val economyShare = if (total > 0.0) economyPart / total else 0.5

            ScoredEntry(
                rank = 0,
                candidate = c,
                totalScore = total,
                fidelityShare = fidelityShare,
                economyShare = economyShare,
                scheme = scheme,
            )
        }

        // 排序：综合分降序，平局 id 升序；排序结果不修改候选原始列表。
        val ordered = scored.sortedWith(
            compareByDescending<ScoredEntry> { it.totalScore }.thenBy { it.candidate.id }
        )

        // TopK 收口：K ≤ 0 返空；K 超过候选数取全部；负数已并入 ≤ 0 口径。
        val limit = when {
            topK < WeightDefaults.MIN_TOP_K -> 0
            topK > ordered.size -> ordered.size
            else -> topK
        }
        val entries = ordered.take(limit).mapIndexed { index, entry ->
            entry.copy(rank = index + 1)
        }

        return WeightReport(
            entries = entries,
            scheme = scheme,
            topK = topK,
            evaluated = evaluable.size,
            skipped = skipped,
        )
    }

    /**
     * 两套方案各排一次，返回首位花品编号对（均衡首位，省绸首位）。
     * 适用条件：观察方案切换是否改榜首；候选为空两边都返空串。
     */
    fun compareSchemeTop(candidates: List<BloomCandidate>): Pair<String, String> {
        val balanced = rank(candidates, WeightScheme.BALANCED, 1).topId
        val economy = rank(candidates, WeightScheme.ECONOMY_FIRST, 1).topId
        return balanced to economy
    }

    /** 候选编号是否可作平局兜底键：非空串即可，空串由排序侧按原顺序留档。 */
    fun hasValidId(candidate: BloomCandidate): Boolean = candidate.id.isNotBlank()

    /** 方案权重差：省绸优先相对均衡向耗绸段挪了多少权重，供口径说明。 */
    fun economyBias(scheme: WeightScheme): Double =
        scheme.economyWeight - scheme.fidelityWeight

    /** 单条条目落档：分数非法按下品兜底，不抛异常。 */
    fun bandOf(entry: ScoredEntry): ScoreBand = ScoreBand.of(entry.totalScore)

    /** 候选平均仿真度：非法候选不参与；空表返 0。 */
    fun avgFidelity(candidates: List<BloomCandidate>): Double {
        val ok = candidates.filter { WeightSpec.isEvaluable(it) }
        return if (ok.isEmpty()) 0.0 else ok.map { it.fidelity }.average()
    }

    /** 候选平均耗绸量：非法候选不参与；空表返 0。 */
    fun avgConsumption(candidates: List<BloomCandidate>): Double {
        val ok = candidates.filter { WeightSpec.isEvaluable(it) }
        return if (ok.isEmpty()) 0.0 else ok.map { it.consumption }.average()
    }

    /** 方案说明文案：权重口径一句话，供界面注记直接取。 */
    fun schemeNote(scheme: WeightScheme): String =
        "${scheme.label}：仿真段 ${scheme.fidelityWeight}，耗绸段 ${scheme.economyWeight}"

    /** 两套方案权重对照行：并排列清，供选品会对照取向。 */
    fun schemeTable(): List<SchemeRow> = WeightScheme.values().map {
        SchemeRow(it, it.fidelityWeight, it.economyWeight)
    }

    /** 逐条校验明细：哪一段坏、坏在 NaN 还是负值，供录入提示。 */
    fun validate(candidate: BloomCandidate): Validity {
        when {
            !candidate.fidelity.isFinite() ->
                return Validity(candidate, false, InvalidReason.NAN_FIDELITY)
            candidate.fidelity < 0.0 ->
                return Validity(candidate, false, InvalidReason.NEG_FIDELITY)
            !candidate.consumption.isFinite() ->
                return Validity(candidate, false, InvalidReason.NAN_CONSUMPTION)
            candidate.consumption < 0.0 ->
                return Validity(candidate, false, InvalidReason.NEG_CONSUMPTION)
            else -> return Validity(candidate, true, InvalidReason.NONE)
        }
    }

    /** 高仿真候选：仿真度不低于主推门槛，供主推清单另列。 */
    fun highFidelity(candidates: List<BloomCandidate>): List<BloomCandidate> =
        candidates.filter { it.fidelity >= WeightSpec.FIDELITY_HIGH }

    /** 最省绸候选编号：耗绸最低者；空表返空串。 */
    fun mostEconomical(candidates: List<BloomCandidate>): String {
        val ok = candidates.filter { WeightSpec.isEvaluable(it) }
        return ok.minByOrNull { it.consumption }?.id ?: ""
    }

    /** 缺省 TopK 排序：不传条数时取默认五条，方案走均衡。 */
    fun rankDefault(candidates: List<BloomCandidate>): WeightReport =
        rank(candidates, WeightScheme.BALANCED, WeightDefaults.DEFAULT_TOP_K)

    /** 候选一句话摘要：编号加仿真度与耗绸，供清单行展示直接取。 */
    fun summary(c: BloomCandidate): String =
        "${c.id}｜仿真 ${c.fidelity}｜耗绸 ${c.consumption}"

    /** 方案是否偏省绸：耗绸段权重过半即偏省绸，供勾选提示。 */
    fun prefersEconomy(scheme: WeightScheme): Boolean =
        scheme.economyWeight > scheme.fidelityWeight

    /** 候选编号列表：按入参顺序透传，供清单对照不排序。 */
    fun idsOf(candidates: List<BloomCandidate>): List<String> =
        candidates.map { it.id }

    /** 候选名是否非空：与编号校验分开，展示侧占位用。 */
    fun hasName(c: BloomCandidate): Boolean = c.name.isNotBlank()
}
