package io.legado.app.core.host.crackleblank

// Host 是六种兜底的执行层：先按优先级分拣触发类别，再把数值钳回界内，产出确定对象。
// 为什么分拣有固定优先级：一个样本可能同时踩多条规则（如零厚且着色剂为负），
// 固定优先级保证同一输入永远落到同一类别，测试与复盘才可对齐；空釉层最先判，
// 因为没有层记录时其他参数无意义。
// 适用条件：纯函数；不抛异常、不返回 null；归一化值恒在闭区间内。

/** 兜底执行入口，六个工厂与一个分拣器并存：工厂供定向构造，分拣器供批量兜底。 */
class CrackleBlankHost {

    /** 空釉层：无挂釉记录，厚度与着色剂置最小占位，不参与发色推算。 */
    fun emptyLayer(): CrackleBlankFallback {
        return CrackleBlankFallback(
            kind = CrackleBlankKind.EMPTY_GLAZE,
            normalizedThicknessMm = CrackleBlankBounds.THICKNESS_MIN_MM,
            normalizedColorantPercent = CrackleBlankBounds.COLORANT_MIN_PERCENT,
            note = "空釉层：无挂釉记录，按空批兜底，待补釉样"
        )
    }

    /** 零釉厚：厚度记为下限占位；着色剂钳到非负，避免负量随兜底流出。 */
    fun zeroThickness(colorant: Double): CrackleBlankFallback {
        return CrackleBlankFallback(
            kind = CrackleBlankKind.ZERO_THICKNESS,
            normalizedThicknessMm = CrackleBlankBounds.THICKNESS_MIN_MM,
            normalizedColorantPercent = clampColorant(colorant),
            note = "零釉厚：挂釉厚度为零，厚度按下限占位，待复测施釉量"
        )
    }

    /** 负着色量：着色剂归零；厚度钳回界内。负配方不进入发色统计。 */
    fun negativeColorant(thickness: Double): CrackleBlankFallback {
        return CrackleBlankFallback(
            kind = CrackleBlankKind.NEGATIVE_COLORANT,
            normalizedThicknessMm = clampThickness(thickness),
            normalizedColorantPercent = CrackleBlankBounds.COLORANT_MIN_PERCENT,
            note = "负着色量：着色剂占比为负，按零添加兜底，待核对配方记录"
        )
    }

    /** 全 NaN：两项均非数值，双置最小占位；原始读数待重新采集。 */
    fun allNan(): CrackleBlankFallback {
        return CrackleBlankFallback(
            kind = CrackleBlankKind.ALL_NAN,
            normalizedThicknessMm = CrackleBlankBounds.THICKNESS_MIN_MM,
            normalizedColorantPercent = CrackleBlankBounds.COLORANT_MIN_PERCENT,
            note = "参数全 NaN：读数非数值，按最小占位兜底，待重新采集窑测数据"
        )
    }

    /** 极巨超上限：两项钳到上限；超量程样只留档，不按原值推算。 */
    fun oversized(thickness: Double, colorant: Double): CrackleBlankFallback {
        return CrackleBlankFallback(
            kind = CrackleBlankKind.OVERSIZED,
            normalizedThicknessMm = CrackleBlankBounds.THICKNESS_MAX_MM,
            normalizedColorantPercent = CrackleBlankBounds.COLORANT_MAX_PERCENT,
            note = "极巨超上限：参数超量程，钳到上限留档，待核测量工具量程"
        )
    }

    /** 极微低于下限：两项钳到下限；欠量程样只留档，不按原值推算。 */
    fun underMin(thickness: Double, colorant: Double): CrackleBlankFallback {
        return CrackleBlankFallback(
            kind = CrackleBlankKind.UNDER_MIN,
            normalizedThicknessMm = CrackleBlankBounds.THICKNESS_MIN_MM,
            normalizedColorantPercent = CrackleBlankBounds.COLORANT_MIN_PERCENT,
            note = "极微低于下限：参数欠量程，钳到下限留档，待核测量精度"
        )
    }

    /**
     * 批量分拣入口。
     * @param layerSize 釉层记录条数；≤0 视为空釉层。
     * 优先级：空釉层 → 全 NaN → 零釉厚 → 负着色量 → 极巨 → 极微 → 合法。
     */
    fun resolve(
        thickness: Double,
        colorant: Double,
        layerSize: Int
    ): CrackleBlankFallback {
        if (layerSize <= 0) {
            return emptyLayer()
        }
        if (thickness.isNaN() || colorant.isNaN()) {
            return allNan()
        }
        if (thickness == 0.0) {
            return zeroThickness(colorant)
        }
        if (colorant < CrackleBlankBounds.COLORANT_MIN_PERCENT) {
            return negativeColorant(thickness)
        }
        if (thickness > CrackleBlankBounds.THICKNESS_MAX_MM ||
            colorant > CrackleBlankBounds.COLORANT_MAX_PERCENT
        ) {
            return oversized(thickness, colorant)
        }
        if (thickness < CrackleBlankBounds.THICKNESS_MIN_MM ||
            colorant < CrackleBlankBounds.COLORANT_MIN_PERCENT
        ) {
            return underMin(thickness, colorant)
        }
        return CrackleBlankFallback(
            kind = CrackleBlankKind.NONE,
            normalizedThicknessMm = clampThickness(thickness),
            normalizedColorantPercent = clampColorant(colorant),
            note = "合法入参：未触发兜底，参数按原值留档"
        )
    }

    /**
     * 严重度判定：合法为 INFO；空釉层 / 全 NaN / 负着色为 BLOCKING（数据不成立）；
     * 零厚 / 极巨 / 极微为 WARN（量在但超量程，复测后可复用）。
     * 为什么这样分：BLOCKING 样不得进入发色统计，WARN 样复测合格后可回到正常批次。
     */
    fun severityOf(kind: CrackleBlankKind): CrackleSeverity {
        return when (kind) {
            CrackleBlankKind.NONE -> CrackleSeverity.INFO
            CrackleBlankKind.EMPTY_GLAZE,
            CrackleBlankKind.ALL_NAN,
            CrackleBlankKind.NEGATIVE_COLORANT -> CrackleSeverity.BLOCKING
            CrackleBlankKind.ZERO_THICKNESS,
            CrackleBlankKind.OVERSIZED,
            CrackleBlankKind.UNDER_MIN -> CrackleSeverity.WARN
        }
    }

    /** 各类复测提示：指明下一步取数方向，避免兜底样被当成成品数据沿用。 */
    fun retryHint(kind: CrackleBlankKind): String {
        return when (kind) {
            CrackleBlankKind.NONE -> "无需复测"
            CrackleBlankKind.EMPTY_GLAZE -> "补挂釉记录与施釉照片"
            CrackleBlankKind.ZERO_THICKNESS -> "复测釉厚，确认施釉工序是否漏喷"
            CrackleBlankKind.NEGATIVE_COLORANT -> "核对配方称量记录，排查负号录入"
            CrackleBlankKind.ALL_NAN -> "重新采集窑测读数，检查传感器接线"
            CrackleBlankKind.OVERSIZED -> "核对量具量程，必要时分档测量"
            CrackleBlankKind.UNDER_MIN -> "提升测量精度，确认是否欠施釉"
        }
    }

    /** 出具审计记录：分拣结果 + 严重度 + 复测提示，三段一一对应。 */
    fun audit(thickness: Double, colorant: Double, layerSize: Int): CrackleBlankAudit {
        val fallback = resolve(thickness, colorant, layerSize)
        return CrackleBlankAudit(
            fallback = fallback,
            severity = severityOf(fallback.kind),
            retryHint = retryHint(fallback.kind)
        )
    }

    /** 批量分拣：每条独立出兜底对象，顺序与输入一致，单项异常不拖累整批。 */
    fun resolveBatch(records: List<Triple<Double, Double, Int>>): List<CrackleBlankFallback> {
        return records.map { (thickness, colorant, layerSize) ->
            resolve(thickness, colorant, layerSize)
        }
    }

    /** 厚度钳制；NaN 在进入前已拦截，这里只做大小比较。 */
    private fun clampThickness(value: Double): Double {
        return value.coerceIn(
            CrackleBlankBounds.THICKNESS_MIN_MM,
            CrackleBlankBounds.THICKNESS_MAX_MM
        )
    }

    /** 着色剂钳制；负值在分拣层已归 NEGATIVE_COLORANT，此处再兜一道防流出负值。 */
    private fun clampColorant(value: Double): Double {
        if (value.isNaN()) return CrackleBlankBounds.COLORANT_MIN_PERCENT
        return value.coerceIn(
            CrackleBlankBounds.COLORANT_MIN_PERCENT,
            CrackleBlankBounds.COLORANT_MAX_PERCENT
        )
    }
}
