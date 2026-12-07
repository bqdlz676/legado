package io.legado.app.core.host.stockpilestep

/**
 * 库存水位五阶 Host：校验库存/容量并按写死的边界落阶，纯函数、无平台依赖。
 * 为什么等值归属写死在判定里：边界值归哪一阶是业务口径，不能留给浮点比较临场发挥；
 * 区间统一左闭右开，唯满阶右端闭合（恰装满归满）。
 * 适用条件：库存与容量同量纲；非法情形返回错误码结果，绝不抛异常。
 */
class StockpilestepHost {

    /** 主入口：库存、容量落阶；非法入参返回 isValid=false 的结果对象。 */
    fun classify(stockKg: Double, capacityKg: Double): StepResult {
        // 先拦非有限值：NaN 参与区间比较会静默落空，必须最先判。
        if (!isFinite(stockKg) || !isFinite(capacityKg)) {
            return invalid(StepErrorCode.NOT_FINITE, "库存或容量为 NaN 或无穷大")
        }
        // 容量为零或负时水位比无定义，单独成码，不拿零比零硬算。
        if (capacityKg <= 0.0) {
            return invalid(StepErrorCode.BAD_CAPACITY, "仓容为零或负，无法计算水位比")
        }
        if (stockKg < 0.0) {
            return invalid(StepErrorCode.NEGATIVE_STOCK, "库存为负，账实不符")
        }
        val ratio = stockKg / capacityKg
        return levelOf(ratio)
    }

    /** 便捷入口：走 StepInput 包装，口径与主入口一致。 */
    fun classify(input: StepInput): StepResult {
        return classify(input.stockKg, input.capacityKg)
    }

    /** 批量落阶：逐条判定，单条非法不影响其余条目；保持输入顺序输出。 */
    fun classifyBatch(inputs: List<StepInput>): List<StepResult> {
        return inputs.map { classify(it) }
    }

    /** 取阶别元数据：展示层的中文名与处置建议统一从目录取。 */
    fun metaOf(level: StepLevel) = StepCatalog.metaOf(level)

    /** 入参预检：两值有限、容量为正、库存非负，才算可落阶。 */
    fun isJudgable(stockKg: Double, capacityKg: Double): Boolean {
        return isFinite(stockKg) && isFinite(capacityKg) && capacityKg > 0.0 && stockKg >= 0.0
    }

    /** 阶别名直取：只给中文名，不带处置建议，供短标签场景使用。 */
    fun labelOf(level: StepLevel): String {
        return StepCatalog.metaOf(level).label
    }

    /**
     * 走势判定：前后两期水位比相减，按平稳阈值分涨、跌、持平。
     * 为什么先判有限值：NaN 差额会让三个方向标志同时落空，必须先拦。
     */
    fun trend(previousRatio: Double, currentRatio: Double): StepTrend {
        if (!isFinite(previousRatio) || !isFinite(currentRatio)) {
            return StepTrend(previousRatio, currentRatio, 0.0, false, false, false, false)
        }
        val delta = currentRatio - previousRatio
        val rising = delta > STEADY_EPSILON
        val falling = delta < -STEADY_EPSILON
        return StepTrend(
            previousRatio = previousRatio,
            currentRatio = currentRatio,
            delta = delta,
            rising = rising,
            falling = falling,
            steady = !rising && !falling,
            isValid = true
        )
    }

    /** 结果描述：把阶别名、处置建议与等值说明拼成一句，供界面直接展示。 */
    fun describe(result: StepResult): String {
        if (!result.isValid) return result.equalityNote
        val meta = StepCatalog.metaOf(result.level)
        return "${meta.label}阶｜建议${meta.action}｜${result.equalityNote}"
    }

    /**
     * 落阶判定：边界归属写死在比较顺序里。
     * 空阶 [0,0.05)；薄阶 [0.05,0.35)；常阶 [0.35,0.70)；
     * 满阶 [0.70,1.00] 右端闭合；溢阶 (1.00,+∞)。
     */
    private fun levelOf(ratio: Double): StepResult {
        return when {
            ratio < StepBand.EMPTY_MAX -> levelOf(
                StepLevel.EMPTY, ratio, 0.0, StepBand.EMPTY_MAX,
                "空阶左闭右开：等于 0.05 归薄"
            )
            ratio < StepBand.THIN_MAX -> levelOf(
                StepLevel.THIN, ratio, StepBand.EMPTY_MAX, StepBand.THIN_MAX,
                "薄阶左闭右开：0.05 归薄，等于 0.35 归常"
            )
            ratio < StepBand.NORMAL_MAX -> levelOf(
                StepLevel.NORMAL, ratio, StepBand.THIN_MAX, StepBand.NORMAL_MAX,
                "常阶左闭右开：0.35 归常，等于 0.70 归满"
            )
            ratio <= StepBand.FULL_MAX -> levelOf(
                StepLevel.FULL, ratio, StepBand.NORMAL_MAX, StepBand.FULL_MAX,
                "满阶两端闭合：0.70 与 1.00 都归满"
            )
            else -> levelOf(
                StepLevel.OVERFLOW, ratio, StepBand.FULL_MAX, Double.POSITIVE_INFINITY,
                "溢阶右端开放：超过 1.00 即溢"
            )
        }
    }

    /** 构造合法落阶结果：边界与说明随阶别带出，供上层展示与对账。 */
    private fun levelOf(
        level: StepLevel,
        ratio: Double,
        lower: Double,
        upper: Double,
        note: String
    ): StepResult {
        return StepResult(
            level = level,
            ratio = ratio,
            lowerBound = lower,
            upperBound = upper,
            equalityNote = note,
            isValid = true,
            errorCode = StepErrorCode.OK
        )
    }

    /** 构造非法结果：水位比置零、区间归零，调用方凭 errorCode 分支处理。 */
    private fun invalid(code: StepErrorCode, message: String): StepResult {
        return StepResult(
            level = StepLevel.EMPTY,
            ratio = 0.0,
            lowerBound = 0.0,
            upperBound = 0.0,
            equalityNote = message,
            isValid = false,
            errorCode = code
        )
    }

    /** 有限性判断：NaN 与正负无穷都拦在入口。 */
    private fun isFinite(value: Double): Boolean {
        return !value.isNaN() && !value.isInfinite()
    }
}
