package io.legado.app.ui.motion

import kotlin.math.roundToLong

/**
 * 动效降级档判定 · 纯函数换算器（纯 JVM，无 IO / 时钟 / 随机，同一输入两次必得同一结论）。
 *
 * 〔职责边界〕本件只做「基准时长 × 档位因子 × 降级系数 → 实际时长」的换算与六类边界守卫；
 * 不持有动画实现，不读系统帧率 / 电池 / 无障碍开关。档位归并策略见
 * `core/motion/MotionTierPolicy.kt`，弹簧规格见 `ui/motion/contract/MotionSpec.kt`。
 *
 * 〔守卫固定序〕前置分支命中即收口，不再向下编排：
 * 1. 档位缺失 → [MotionTierGateResult.Rejected.TierMissing]；
 * 2. 档位未知 → [MotionTierGateResult.Rejected.UnknownTier]；
 * 3. 基准时长非正 → [MotionTierGateResult.Rejected.BaseDurationNonPositive]；
 * 4. 降级系数越界 → [MotionTierGateResult.Rejected.CoefficientOutOfBounds]；
 * 5. 换算结果超上限 → [MotionTierGateResult.Rejected.DurationOverCap]；
 * 6. 结果为零但档位非低 → [MotionTierGateResult.Rejected.ZeroDurationNotLow]；
 * 7. 全部通过 → [MotionTierGateResult.Accepted]。
 */
object MotionTierGateCalculator {

    /** 降级系数合法下界（含）：0.0 表示在档位因子之外再把时长压到零。 */
    const val COEFFICIENT_MIN: Float = 0.0f

    /** 降级系数合法上界（含）：1.0 表示不再额外压缩。 */
    const val COEFFICIENT_MAX: Float = 1.0f

    /**
     * 换算结果时长上限（毫秒）：兜底常量。
     *
     * 既有件无「单段交互时长上限」规格原文：`core/host/SheetHostContract.kt:98` 的 600f 是
     * 快速下甩速度阈值（px/s），不是时长，不可援引；`ui/components/ComponentPalette.kt:93`
     * `DURATION_PAGE = 350` 为既有普通转场最长档。本闸只做降级压缩，换算结果不应超过普通转场
     * 量级，故取 350ms 为上限锚点；超出即拒绝，不静默夹取。
     */
    const val MAX_CONVERTED_DURATION_MILLIS: Long = 350L

    /**
     * 判定入口：收齐输入后按固定守卫序换算，返回唯一 sealed 结论。
     *
     * @param request 基准时长 + 档位名 + 降级系数的纯数据输入
     * @return [MotionTierGateResult.Accepted] 或六类拒绝分支之一
     */
    fun evaluate(request: MotionTierGateRequest): MotionTierGateResult {
        val tier = parseTier(request.tierLabel) ?: return rejectTier(request.tierLabel)

        if (request.baseDurationMillis <= 0L) {
            return MotionTierGateResult.Rejected.BaseDurationNonPositive(
                baseDurationMillis = request.baseDurationMillis,
                reason = "基准时长必须为正：入参 ${request.baseDurationMillis}ms 非正，不进入换算",
            )
        }

        if (request.coefficient < COEFFICIENT_MIN || request.coefficient > COEFFICIENT_MAX) {
            return MotionTierGateResult.Rejected.CoefficientOutOfBounds(
                coefficient = request.coefficient,
                reason = "降级系数须落在 [$COEFFICIENT_MIN, $COEFFICIENT_MAX]：入参 ${request.coefficient} 越界",
            )
        }

        val converted = convert(
            baseDurationMillis = request.baseDurationMillis,
            tier = tier,
            coefficient = request.coefficient,
        )

        if (converted > MAX_CONVERTED_DURATION_MILLIS) {
            return MotionTierGateResult.Rejected.DurationOverCap(
                convertedMillis = converted,
                capMillis = MAX_CONVERTED_DURATION_MILLIS,
                reason = "换算结果 ${converted}ms 超上限 $MAX_CONVERTED_DURATION_MILLIS ms：拒绝夹取，回退基准档位",
            )
        }

        if (converted == 0L && tier != MotionGateTier.LOW) {
            return MotionTierGateResult.Rejected.ZeroDurationNotLow(
                tier = tier,
                reason = "结果为零但档位为${tier.label}：零时长属低档即时切换语义，非低档不得退化为零",
            )
        }

        val notes = buildNotes(tier, request.coefficient)
        return MotionTierGateResult.Accepted(
            tier = tier,
            baseDurationMillis = request.baseDurationMillis,
            coefficient = request.coefficient,
            convertedDurationMillis = converted,
            dropToTerminal = tier == MotionGateTier.LOW || converted == 0L,
            notes = notes,
        )
    }

    /**
     * 档位名解析：空白 / `null` 落 [MotionTierGateResult.Rejected.TierMissing]；
     * 非空白但不匹配三档别名落 [MotionTierGateResult.Rejected.UnknownTier]。
     * 别名大小写不敏感、先去首尾空白。
     */
    private fun parseTier(label: String?): MotionGateTier? {
        val normalized = label?.trim().orEmpty()
        if (normalized.isEmpty()) return null
        return when (normalized.lowercase()) {
            "high", "高" -> MotionGateTier.HIGH
            "mid", "中" -> MotionGateTier.MID
            "low", "低" -> MotionGateTier.LOW
            else -> null
        }
    }

    /** 缺失 / 未知统一在入口侧收口，保证解析失败只出一个分支。 */
    private fun rejectTier(label: String?): MotionTierGateResult {
        val raw = label?.trim().orEmpty()
        if (raw.isEmpty()) {
            return MotionTierGateResult.Rejected.TierMissing(
                reason = "档位输入缺失：未给档位或档位名为空白，不猜档、不兜底默认档",
            )
        }
        return MotionTierGateResult.Rejected.UnknownTier(
            rawLabel = raw,
            reason = "档位未知：\"$raw\" 不属于 高 / HIGH、中 / MID、低 / LOW 任一别名",
        )
    }

    /** 纯换算：基准 × 档位因子 × 降级系数，四舍五入到毫秒；不做夹取、不改入参。 */
    private fun convert(baseDurationMillis: Long, tier: MotionGateTier, coefficient: Float): Long =
        (baseDurationMillis.toFloat() * tier.tierFactor * coefficient).roundToLong()

    /** 留痕：低档标明即时切换；其余档标明因子与系数口径。 */
    private fun buildNotes(tier: MotionGateTier, coefficient: Float): List<String> = when (tier) {
        MotionGateTier.LOW -> listOf("低档退化为零时长，即时切换，无中间帧")
        else -> listOf(
            "按${tier.label}档位因子 ${tier.tierFactor} 与降级系数 $coefficient 换算基准时长",
        )
    }
}
