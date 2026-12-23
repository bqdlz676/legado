package io.legado.app.ui.map.crossing.engine

/**
 * P2-9 风险预演只读卡：[RiskPreview.RiskPreviewResult] → 卡面文案纯映射（纯 JVM，不引 Compose /
 * Android 类型）。
 *
 * 口径边界（对齐任务卡 9）：
 * - 预演是下令前估算，卡面档位一律标「预估」，不写成必然结果；预演读数与下一回合实际裁决可能不一致。
 * - 盲区敌军只经 [RiskPreview.RiskPreviewResult.blindEnemyCount] 计数单独成项，卡面不下发其
 *   位置 / 意图 / 姓名；已观测与盲区互不并入接触判定展示。
 * - 旗标文案复用 [RiskPreview] 既有标签常量，本文件是唯一一份标签挂文案处，不在壳层再建第二套表。
 * - 日行预算取原值透传，不在映射层四舍五入或改写单位口径。
 */

/** 只读卡一行：标签 + 文案；与棋子详情卡行结构同口径。 */
internal data class RiskPreviewLine(
    val label: String,
    val value: String,
)

/** 只读卡展示态：可见文案与无障碍描述同口径（[semantics] 由同一组行与旗标拼出）。 */
internal data class RiskPreviewCardView(
    val tierLabel: String,
    val contactLabel: String,
    val lines: List<RiskPreviewLine>,
    val flagLabels: List<String>,
    val observedEnemyCount: Int,
    val blindEnemyCount: Int,
    val semantics: String,
)

/** 三档风险 → 卡面档位文案；前缀「预估」标明估算口径。 */
private fun tierLabel(tier: RiskPreview.RiskTier): String = when (tier) {
    RiskPreview.RiskTier.SAFE -> "预估·安全"
    RiskPreview.RiskTier.CONTACT -> "预估·可能接战"
    RiskPreview.RiskTier.HAZARDOUS -> "预估·高危冒进"
}

/** 疲劳走向 → 短标；与名册士气短标同一纯映射口径。 */
private fun fatigueLabel(trend: RiskPreview.FatigueTrend): String = when (trend) {
    RiskPreview.FatigueTrend.STABLE -> "平稳"
    RiskPreview.FatigueTrend.RISING -> "偏高"
    RiskPreview.FatigueTrend.CRITICAL -> "临界"
}

/** 旗标常量 → 卡面文案；未知标签原样保留，不吞旗标、不猜语义。 */
private fun flagLabel(flag: String): String = when (flag) {
    RiskPreview.FLAG_DEGRADED -> "选中军不可作战"
    RiskPreview.FLAG_FATIGUE_HIGH -> "疲劳偏高"
    RiskPreview.FLAG_FATIGUE_MAX -> "疲劳触顶"
    RiskPreview.FLAG_MORALE_WAVERING -> "士气动摇"
    RiskPreview.FLAG_MORALE_BROKEN -> "士气溃散"
    RiskPreview.FLAG_CONTACT -> "预判进入接触圈"
    RiskPreview.FLAG_EXPOSED -> "姿态暴露"
    RiskPreview.FLAG_ROUTE_DEGRADED -> "路线降级绕行"
    RiskPreview.FLAG_INTEL_BLIND -> "存在未侦察敌军"
    RiskPreview.FLAG_TARGET_MISSING -> "缺少目标点"
    RiskPreview.FLAG_CONTACT_UNVERIFIABLE -> "接触未能核验"
    else -> flag
}

/**
 * 预演结论 → 只读卡展示态纯映射：只读入参、不回写、不碰运行态。
 *
 * 行序固定：接触预判 / 疲劳走向 / 士气风险 / 日行预算 / 已观测敌军 / 盲区敌军；
 * 盲区敌军独立成行并标注「方位不明」，不与已观测计数混列。
 */
internal fun buildRiskPreviewCard(result: RiskPreview.RiskPreviewResult): RiskPreviewCardView {
    val contactText = if (result.contact) "可能接战" else "未见接触"
    val lines = mutableListOf(
        RiskPreviewLine("接触预判", contactText),
        RiskPreviewLine("疲劳走向", fatigueLabel(result.fatigueTrend)),
        RiskPreviewLine("士气风险", if (result.moraleAtRisk) "存在动摇风险" else "暂无明显风险"),
        // 日行预算：原值透传，不四舍五入、不改写单位；单位「格」为壳层既有口径。
        RiskPreviewLine("日行预算", "约 ${result.reachBudgetCells} 格"),
        RiskPreviewLine("已观测敌军", "${result.observedEnemyCount} 支"),
        RiskPreviewLine("盲区敌军", "${result.blindEnemyCount} 支（方位不明）"),
    )
    // 旗标去重：Set 已天然去重，展示侧再 distinct 保底，按入参顺序稳定陈列。
    val flagLabels = result.hazardFlags.distinct().map { flagLabel(it) }
    val semantics = buildString {
        append("风险预演（预估）：").append(tierLabel(result.tier))
        lines.forEach { append("，").append(it.label).append(it.value) }
        if (flagLabels.isNotEmpty()) append("，").append(flagLabels.joinToString("、"))
    }
    return RiskPreviewCardView(
        tierLabel = tierLabel(result.tier),
        contactLabel = contactText,
        lines = lines,
        flagLabels = flagLabels,
        observedEnemyCount = result.observedEnemyCount,
        blindEnemyCount = result.blindEnemyCount,
        semantics = semantics,
    )
}
