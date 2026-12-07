package io.legado.app.core.host.skeinhankblank

/**
 * 六种兜底 Host：每种坏输入都回确定对象，不 null、不抛异常。
 * 路由优先级：脏值 → 空缸 → 零液深 → 负布量 → 极巨 → 极微；
 * 先拦脏值是因为 NaN 参与大小比较会失真，必须最先判。
 */
class SkeinhankblankHost {

    /** 兜底一：空染缸——缸径为零，液面、溶氧、布长全部归零 */
    fun emptyVat(): BlankResult {
        return BlankResult(
            kind = BlankKind.EMPTY_VAT,
            errorCode = BlankCode.EMPTY_VAT,
            surfaceArea = 0.0,
            doDemandGrams = 0.0,
            dyeableLength = 0.0,
            clothAmount = 0.0,
            note = "空染缸：缸径为零，无液面可铺布"
        )
    }

    /** 兜底二：零液深——保留参考缸面几何，但液层为零，溶氧与布长归零 */
    fun zeroDepth(): BlankResult {
        val area = BlankLimits.areaOf(BlankLimits.REFERENCE_DIAMETER)
        return BlankResult(
            kind = BlankKind.ZERO_DEPTH,
            errorCode = BlankCode.ZERO_DEPTH,
            surfaceArea = area,
            doDemandGrams = 0.0,
            dyeableLength = 0.0,
            clothAmount = 0.0,
            note = "零液深：液层为零，布无法浸没"
        )
    }

    /** 兜底三：负布量——布量钳到零，缸体几何按参考值给出，避免下游空指针 */
    fun negativeCloth(amount: Double): BlankResult {
        val area = BlankLimits.areaOf(BlankLimits.REFERENCE_DIAMETER)
        val demand = referenceDemand(area, BlankLimits.REFERENCE_DIAMETER)
        return BlankResult(
            kind = BlankKind.NEGATIVE_CLOTH,
            errorCode = BlankCode.NEGATIVE_CLOTH,
            surfaceArea = area,
            doDemandGrams = demand,
            dyeableLength = referenceLength(area),
            clothAmount = 0.0,
            note = "负布量：原记账 $amount 已钳为 0"
        )
    }

    /** 兜底四：参数全 NaN——所有计量字段退化零值，类别固定为脏值 */
    fun allNaN(): BlankResult {
        return BlankResult(
            kind = BlankKind.ALL_NAN,
            errorCode = BlankCode.ALL_NAN,
            surfaceArea = 0.0,
            doDemandGrams = 0.0,
            dyeableLength = 0.0,
            clothAmount = 0.0,
            note = "参数全 NaN：浮点脏值已退化"
        )
    }

    /** 兜底五：极巨超上限——尺寸钳到上下限边界，给出边界容量而不放大数值 */
    fun extremeHuge(): BlankResult {
        val area = BlankLimits.areaOf(BlankLimits.DIAMETER_MAX)
        val volume = area * BlankLimits.DEPTH_MAX
        val demand = volume * BlankLimits.LITRE_PER_M3 *
            BlankLimits.DO_MG_PER_LITRE / BlankLimits.MG_PER_GRAM
        val length = area * BlankLimits.COVERAGE / BlankLimits.CLOTH_WIDTH
        return BlankResult(
            kind = BlankKind.EXTREME_HUGE,
            errorCode = BlankCode.EXTREME_HUGE,
            surfaceArea = area,
            doDemandGrams = demand,
            dyeableLength = length,
            clothAmount = length,
            note = "极巨：已钳到缸体上限边界"
        )
    }

    /** 兜底六：极微低于下限——按无有效缸体处理，计量全部归零 */
    fun extremeTiny(): BlankResult {
        return BlankResult(
            kind = BlankKind.EXTREME_TINY,
            errorCode = BlankCode.EXTREME_TINY,
            surfaceArea = 0.0,
            doDemandGrams = 0.0,
            dyeableLength = 0.0,
            clothAmount = 0.0,
            note = "极微：尺寸低于下限，按无有效缸体处理"
        )
    }

    /** 统一路由：按优先级把入参归入六种兜底之一；正常入参回几何结果且码为 0 */
    fun resolve(diameter: Double, depth: Double, cloth: Double): BlankResult {
        // 第一优先级：任一参数 NaN 即全脏值兜底
        if (diameter.isNaN() || depth.isNaN() || cloth.isNaN()) {
            return allNaN()
        }
        // 无穷大归入极巨：数值上压到上限边界，不放大
        if (!diameter.isFinite() || !depth.isFinite() || !cloth.isFinite()) {
            return extremeHuge()
        }
        // 缸径非正：空染缸
        if (diameter <= 0.0) {
            return emptyVat()
        }
        // 液深非正：零液深
        if (depth <= 0.0) {
            return zeroDepth()
        }
        // 布量为负：负布量兜底
        if (cloth < 0.0) {
            return negativeCloth(cloth)
        }
        // 尺寸或布量超上限：极巨兜底
        if (diameter > BlankLimits.DIAMETER_MAX || depth > BlankLimits.DEPTH_MAX) {
            return extremeHuge()
        }
        // 尺寸低于下限：极微兜底
        if (diameter < BlankLimits.DIAMETER_MIN || depth < BlankLimits.DEPTH_MIN) {
            return extremeTiny()
        }

        // 正常入参：按同口径给几何结果，errorCode 为 0，未触发任何兜底
        val area = BlankLimits.areaOf(diameter)
        val volume = area * depth
        val demand = volume * BlankLimits.LITRE_PER_M3 *
            BlankLimits.DO_MG_PER_LITRE / BlankLimits.MG_PER_GRAM
        val length = area * BlankLimits.COVERAGE / BlankLimits.CLOTH_WIDTH
        return BlankResult(
            kind = BlankKind.EMPTY_VAT,
            errorCode = 0,
            surfaceArea = area,
            doDemandGrams = demand,
            dyeableLength = length,
            clothAmount = cloth,
            note = "入参正常，未触发兜底"
        )
    }

    /** 参考溶氧：零液深/负布量兜底时按参考缸深折算，口径与形制模块一致 */
    private fun referenceDemand(area: Double, depth: Double): Double {
        val volume = area * depth
        return volume * BlankLimits.LITRE_PER_M3 *
            BlankLimits.DO_MG_PER_LITRE / BlankLimits.MG_PER_GRAM
    }

    /** 参考可染布长：缸面铺布系数除以布幅宽，幅宽常量恒正，不存在除零 */
    private fun referenceLength(area: Double): Double {
        return area * BlankLimits.COVERAGE / BlankLimits.CLOTH_WIDTH
    }

    /** 是否全零退化：三计量皆 0 记为全零；负布量钳零但缸体有参考值，不算全零 */
    fun isAllZero(result: BlankResult): Boolean {
        return result.surfaceArea == 0.0 && result.doDemandGrams == 0.0 &&
            result.dyeableLength == 0.0
    }

    /** 类别描述反查：台账批注直接取类别中文名 */
    fun describe(kind: BlankKind): String = kind.label

    /** 退化档案转换：把结果转成台账用的账本记录，全零标记一并带上 */
    fun ledgerOf(result: BlankResult): BlankLedger {
        return BlankLedger(
            kind = result.kind,
            code = result.errorCode,
            note = result.note,
            allZero = isAllZero(result)
        )
    }

    /** 规则版本反查：返回当前兜底口径版本号，便于回溯 */
    fun ruleVersion(): String = BLANK_RULE_VERSION
}
