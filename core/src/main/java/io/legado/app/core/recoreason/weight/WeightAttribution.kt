package io.legado.app.core.recoreason.weight

import kotlin.math.abs

/**
 * 因子归因件：把总分拆到各因子贡献，负贡献转抑制理由，差额挂兜底因子守恒落账。
 *
 * 〔口径〕
 * 1. 合计守恒：因子贡献合计与总分之差在 [TOLERANCE] 内判平衡；超出容差则把差额
 *    作为独立兜底因子追加进归因表，保证归因条目合计恒等于总分，不摊派到既有因子；
 * 2. 占比 share = 贡献 / 总分；总分为 0 时给 0.0，不除零；
 * 3. 抑制列只收负贡献因子；中性 0 与正贡献留在归因表，不转抑制理由；
 * 4. 归因条目按贡献分降序排列，兜底差额项恒定在末尾；
 * 5. 纯函数：同一输入两次归因逐字段一致；不联网、不读时钟、不持随机源。
 *
 * 浮点容差说明：[TOLERANCE] 取 1e-6，对应各因子 double 累加的尾差量级；
 * 小于容差的差额视为守恒，不再单开兜底因子，避免界面上出现肉眼不可见的「其他」项。
 */
object WeightAttribution {

    /** 守恒判定容差：double 累加尾差量级，见类头浮点容差说明。 */
    const val TOLERANCE: Double = 1e-6

    /** 兜底差额因子键；与真实因子键命名空间隔离，回执回源时可识别。 */
    const val RESIDUAL_KEY: String = "__residual__"

    /** 兜底差额项可读名；固定文案，供上层归因条直接展示。 */
    private const val RESIDUAL_LABEL: String = "其他未归因"

    /**
     * 跑一轮归因。
     *
     * 为什么收口在本入口：因子贡献清单只由上层注入，本入口不就地改写；归因拆账与
     * 守恒落账只随本入口推进，同输入重复归因结论一致。
     *
     * @param factors 因子贡献清单；空表返 [WeightMark.EMPTY_INPUT] 回执
     * @param total 被归因总分；量纲与各因子贡献一致
     * @return 归因回执，含条目、抑制理由、差额与守恒标记
     */
    fun attribute(factors: List<WeightFactor>, total: Double): WeightBreakdown {
        if (factors.isEmpty()) {
            // 空输入：无因子可拆，差额即总分；守恒与否按总分是否近 0 判定。
            val balanced = abs(total) <= TOLERANCE
            return WeightBreakdown(
                total = total,
                contributions = emptyList(),
                suppressions = emptyList(),
                residual = total,
                balanced = balanced,
                mark = WeightMark.EMPTY_INPUT,
            )
        }

        val rawSum = factors.sumOf { it.contribution }
        val residual = total - rawSum
        val balanced = abs(residual) <= TOLERANCE

        val contributions = factors.map { factor ->
            WeightContribution(
                factorKey = factor.factorKey,
                label = factor.displayLabel(),
                contribution = factor.contribution,
                share = shareOf(factor.contribution, total),
            )
        }.sortedByDescending { it.contribution }

        val withResidual = if (balanced) {
            contributions
        } else {
            // 失衡差额独立落账：追加到末尾，不改动既有因子的贡献值。
            contributions + WeightContribution(
                factorKey = RESIDUAL_KEY,
                label = RESIDUAL_LABEL,
                contribution = residual,
                share = shareOf(residual, total),
            )
        }

        val suppressions = factors
            .filter { it.isSuppression() }
            .map { WeightSuppression.suppress(it) }

        val mark = if (balanced) WeightMark.BALANCED else WeightMark.UNBALANCED
        return WeightBreakdown(
            total = total,
            contributions = withResidual,
            suppressions = suppressions,
            residual = residual,
            balanced = balanced,
            mark = mark,
        )
    }

    /** 占比折算；总分为 0 给 0.0，避免除零产生 NaN / Infinity。 */
    private fun shareOf(contribution: Double, total: Double): Double =
        if (total == 0.0) 0.0 else contribution / total
}
