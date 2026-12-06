package io.legado.app.core.a11y.deepen.touch

/**
 * 触达尺寸校验纯计算内核：px → dp 等效换算，对照最小触达 48dp 出达标 / 过小 / 非法结论；
 * 过小项给建议值，全程不修改原尺寸，只回报。
 *
 * 为什么是纯对象：不读系统钟、不引平台 View API；同一输入两次校验逐字段一致。
 * 密度（px / dp）由入参带入，非法密度兜底默认值并标记，不静默吞掉入参异常。
 */
object TouchTargetValidator {

    /** 最小触达尺寸：48dp（读屏 / 无障碍通行口径）。 */
    const val MIN_TOUCH_DP: Float = 48f

    /** 密度兜底值：px / dp；入参密度 NaN / ≤ 0 时采用。 */
    const val DEFAULT_DENSITY: Float = 2f

    /** 空表原因：无待校验目标。 */
    const val REASON_NO_TARGETS: String = "目标表为空，无可校验项"

    /** 达标原因：宽高均不小于最小触达。 */
    private const val REASON_PASS: String = "宽高均不小于最小触达"

    /** 过小原因：存在不足最小触达的维度，需扩大。 */
    private const val REASON_TOO_SMALL: String = "存在不足最小触达的维度，需扩大"

    /** 非法尺寸原因：NaN / 负值，不猜默认尺寸。 */
    private const val REASON_INVALID_SIZE: String = "尺寸为 NaN / 负值，记非法输入"

    /** 密度兜底原因：入参密度非法，已回落到默认密度。 */
    private const val REASON_DENSITY_FALLBACK: String = "密度非法已兜底默认值"

    /**
     * 校验入口。
     *
     * 规则：dp = px / 密度；宽高任一不足 48dp 判 [TouchVerdict.TooSmall]，建议不足侧扩到
     * 48dp、达标侧保留实测；NaN / 负尺寸判 [TouchVerdict.Invalid]；原始 px 原样进回报。
     *
     * @param targets 待校验目标序列；空表返回 [TouchReport.NoTargets]。
     * @param density 密度（px / dp）；NaN / ≤ 0 兜底 [DEFAULT_DENSITY] 并标记。
     * @param nowMs 校验时刻（毫秒，入参化，禁读系统钟）。
     */
    fun validate(targets: List<TouchTarget>, density: Float, nowMs: Long): TouchReport {
        if (targets.isEmpty()) {
            return TouchReport.NoTargets(reason = REASON_NO_TARGETS)
        }

        // 密度先归一：非法密度兜底默认值；标记透出到整批结果，便于对账。
        val densityFallback = density.isNaN() || density <= 0f
        val useDensity = if (densityFallback) DEFAULT_DENSITY else density

        val items = mutableListOf<TouchItemReport>()
        val traces = mutableListOf<Trace>()

        targets.forEach { target ->
            val invalidSize = target.widthPx.isNaN() || target.heightPx.isNaN() ||
                target.widthPx < 0f || target.heightPx < 0f
            if (invalidSize) {
                // 非法尺寸不参与换算：dp 记 NaN，建议值仍给最小触达供返修参考。
                items += TouchItemReport(
                    targetId = target.id,
                    label = target.label,
                    originalWidthPx = target.widthPx,
                    originalHeightPx = target.heightPx,
                    verdict = TouchVerdict.Invalid(REASON_INVALID_SIZE),
                )
                traces += Trace(
                    targetId = target.id,
                    reportedDpWidth = Float.NaN,
                    reportedDpHeight = Float.NaN,
                    suggestDpWidth = MIN_TOUCH_DP,
                    suggestDpHeight = MIN_TOUCH_DP,
                    reason = REASON_INVALID_SIZE,
                    nowMs = nowMs,
                )
                return@forEach
            }

            val dpWidth = target.widthPx / useDensity
            val dpHeight = target.heightPx / useDensity
            val passWidth = dpWidth >= MIN_TOUCH_DP
            val passHeight = dpHeight >= MIN_TOUCH_DP
            // 建议值：达标侧保留实测，不足侧抬到最小触达；只回报，不回写原尺寸。
            val suggestWidth = if (passWidth) dpWidth else MIN_TOUCH_DP
            val suggestHeight = if (passHeight) dpHeight else MIN_TOUCH_DP

            val verdict = if (passWidth && passHeight) {
                TouchVerdict.Pass(dpWidth = dpWidth, dpHeight = dpHeight)
            } else {
                TouchVerdict.TooSmall(
                    dpWidth = dpWidth,
                    dpHeight = dpHeight,
                    suggestDpWidth = suggestWidth,
                    suggestDpHeight = suggestHeight,
                )
            }
            val reason = if (passWidth && passHeight) REASON_PASS else REASON_TOO_SMALL
            items += TouchItemReport(
                targetId = target.id,
                label = target.label,
                originalWidthPx = target.widthPx,
                originalHeightPx = target.heightPx,
                verdict = verdict,
            )
            traces += Trace(
                targetId = target.id,
                reportedDpWidth = dpWidth,
                reportedDpHeight = dpHeight,
                suggestDpWidth = suggestWidth,
                suggestDpHeight = suggestHeight,
                reason = reason,
                nowMs = nowMs,
            )
        }

        // 密度兜底单独留一条痕：无对应目标，targetId 留空串，原因挂密度级分支。
        if (densityFallback) {
            traces += Trace(
                targetId = "",
                reportedDpWidth = Float.NaN,
                reportedDpHeight = Float.NaN,
                suggestDpWidth = Float.NaN,
                suggestDpHeight = Float.NaN,
                reason = REASON_DENSITY_FALLBACK,
                nowMs = nowMs,
            )
        }

        return TouchReport.Validated(
            items = items,
            traces = traces,
            densityUsed = useDensity,
            densityFallback = densityFallback,
        )
    }
}
