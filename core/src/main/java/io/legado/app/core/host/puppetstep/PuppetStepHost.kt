package io.legado.app.core.host.puppetstep

// 动幅落阶主机：把一个动幅数值判定到五档之一。
// 判定全程不抛异常；非法数值以错误码落到结构完整的失败结果上。

/** 落阶主机。无状态，重复调用同值必得同结果（幂等）。
 *
 * 收口取舍：先有限值、再量程、最后落阶，不可计算的值先拦；量程闭区间 [MIN, MAX]，端点等号合法、负值与超量程成码；各档半开、末档闭右，内边界值归上一阶（下限闭区间）；失败结果档位序号 -1、区间置零，避免被误计进首档；失败样本权重记 0、动词留空；批量保持入参顺序，坏样本照常进入结果列表；同值重复调用同结果。
 */
class PuppetStepHost {

    /** 主入口：先有限值、再量程，最后落阶。
     *  校验顺序与面具包一致：不可计算的值先拦，避免后续比较产生误导。 */
    fun classify(value: Double): PuppetStepOutcome {
        if (!value.isFinite()) {
            return failure(PuppetStepCode.NOT_FINITE)
        }
        if (value < PuppetStepAnchor.MIN) {
            return failure(PuppetStepCode.NEGATIVE)
        }
        if (value > PuppetStepAnchor.MAX) {
            return failure(PuppetStepCode.OVER_RANGE)
        }
        return resolveTier(value)
    }

    /** 批量落阶：保持入参顺序，坏样本照常进入结果列表供汇总统计。 */
    fun classifyAll(values: List<Double>): List<PuppetStepOutcome> {
        val out = ArrayList<PuppetStepOutcome>(values.size)
        for (value in values) {
            out.add(classify(value))
        }
        return out
    }

    /** 错误码注记：委托 Model 原因表，Host 不重复维护文案。 */
    fun reasonFor(code: Int): String = PuppetStepReason.of(code)

    /** 有效 / 无效拆分：供复盘页直接取有效落阶结果。 */
    fun splitValid(outcomes: List<PuppetStepOutcome>): Pair<List<PuppetStepOutcome>, List<PuppetStepOutcome>> {
        val valid = ArrayList<PuppetStepOutcome>()
        val invalid = ArrayList<PuppetStepOutcome>()
        for (outcome in outcomes) {
            if (outcome.isValid) {
                valid.add(outcome)
            } else {
                invalid.add(outcome)
            }
        }
        return valid to invalid
    }

    /** 边界查询：某动幅是否恰好压在内边界上，供记谱页高亮分界动作。 */
    fun isBoundary(value: Double): Boolean {
        return value.isFinite() && PuppetStepAnchor.boundaries.any { it == value }
    }

    /** 落阶判定：按边界升序做半开比较。
     *  第一段 [0, B1)；第二段 [B1, B2)；第三段 [B2, B3)；
     *  第四段 [B3, B4)；末段 [B4, MAX]。
     *  因为先判小于当前边界，等于边界值时落入下一段，下限闭区间由此实现。 */
    private fun resolveTier(value: Double): PuppetStepOutcome {
        val tierIndex = when {
            value < PuppetStepAnchor.B1 -> 0
            value < PuppetStepAnchor.B2 -> 1
            value < PuppetStepAnchor.B3 -> 2
            value < PuppetStepAnchor.B4 -> 3
            else -> 4
        }
        val tier = PuppetStepTierTable.tiers()[tierIndex]
        // 压界判定：与四条内边界逐一等值比较；浮点等值比较只用于录入原值，
        // 不参与计算，因此不会被精度误差干扰。
        val boundaryHit = PuppetStepAnchor.boundaries.any { it == value }
        return PuppetStepOutcome(
            tierIndex = tier.index,
            label = tier.label,
            lower = tier.lower,
            upper = tier.upper,
            boundaryHit = boundaryHit,
            errorCode = PuppetStepCode.OK
        )
    }

    /** 失败结果：档位序号记 -1，区间置零，保证结构完整。
     *  为什么序号用 -1 而不是 0：避免失败样本被误计进“微”档。 */
    private fun failure(code: Int): PuppetStepOutcome {
        return PuppetStepOutcome(
            tierIndex = -1,
            label = "",
            lower = 0.0,
            upper = 0.0,
            boundaryHit = false,
            errorCode = code
        )
    }
}
