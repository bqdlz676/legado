package io.legado.app.core.host.indigovatform

/**
 * 靛染缸形制 Host：把缸径/液深/布量折算成液面面积、溶氧需求、单次可染布长。
 * 口径约定：全部越界都回错误码，不抛异常；浮点脏值先于大小判断拦截，避免 NaN 传染。
 */
class IndigovatformHost {

    /**
     * 主入口：形制评估；返回对象恒非空，非法入参退化为零值并带错误码。
     * 退化零值加错误码让下游直接判码分流，不必为每条入参再包一层判空与异常捕获。
     */
    fun evaluate(input: VatFormInput): VatFormResult {
        val diameter = input.diameter
        val depth = input.depth
        val cloth = input.clothAmount

        // 先拦浮点脏值：NaN/Inf 参与大小比较会失真，必须最先判
        if (diameter.isNaN() || depth.isNaN() || cloth.isNaN() ||
            !diameter.isFinite() || !depth.isFinite() || !cloth.isFinite()
        ) {
            return dirtyResult()
        }

        // 缸径非正：没有缸体几何，面积无从算起
        if (diameter <= 0.0) {
            return badResult(VatFormCode.BAD_DIAMETER, "缸径非正")
        }

        // 液深非正：液层托不住布，按空缸处理
        if (depth <= 0.0) {
            return badResult(VatFormCode.BAD_DEPTH, "液深非正")
        }

        // 布量为负属于记账方向错误，形制本身仍可估算，单独标码
        if (cloth < 0.0) {
            return badResult(VatFormCode.BAD_CLOTH, "布量为负")
        }

        // 尺寸越上下限：作坊口径容不下，返回边界外提示而不放大数值
        if (diameter > VAT_DIAMETER_MAX || depth > BATH_DEPTH_MAX ||
            diameter < VAT_DIAMETER_MIN || depth < BATH_DEPTH_MIN
        ) {
            return badResult(VatFormCode.OUT_OF_RANGE, "缸径或液深越界")
        }

        // 几何链：面积 → 体积 → 溶氧 → 可染布长，每步都用上一步的实数
        val area = VatFormGeometry.surfaceAreaOf(diameter)
        val volume = VatFormGeometry.volumeOf(area, depth)
        val demand = VatFormGeometry.oxygenDemandOf(volume)
        val capacity = VatFormGeometry.dyeableLengthOf(area)

        // 布量超过单次容量时不拒单，记余数，提示分缸续染
        val remainder = if (cloth > capacity) cloth - capacity else 0.0
        val code = if (remainder > 0.0) VatFormCode.CLOTH_OVERFLOW else VatFormCode.OK

        return VatFormResult(
            ok = code == VatFormCode.OK,
            errorCode = code,
            surfaceArea = area,
            liquidVolume = volume,
            doDemandGrams = demand,
            dyeableLength = capacity,
            clothRemainder = remainder,
            note = if (remainder > 0.0) "布量超单次容量，余数需分缸" else "形制可用"
        )
    }

    /** 便捷重载：直接传三个数值，便于测试与上层调用少包一层 data class */
    fun evaluate(diameter: Double, depth: Double, clothAmount: Double): VatFormResult {
        return evaluate(VatFormInput(diameter, depth, clothAmount))
    }

    /** 脏值退化结果：所有计量字段归零，下游拿到零值不会除零 */
    private fun dirtyResult(): VatFormResult {
        return VatFormResult(
            ok = false,
            errorCode = VatFormCode.DIRTY_FLOAT,
            surfaceArea = 0.0,
            liquidVolume = 0.0,
            doDemandGrams = 0.0,
            dyeableLength = 0.0,
            clothRemainder = 0.0,
            note = "入参含 NaN 或无穷，已退化"
        )
    }

    /** 通用越界退化结果：码与提示由调用方给，计量字段一律归零 */
    private fun badResult(code: Int, note: String): VatFormResult {
        return VatFormResult(
            ok = false,
            errorCode = code,
            surfaceArea = 0.0,
            liquidVolume = 0.0,
            doDemandGrams = 0.0,
            dyeableLength = 0.0,
            clothRemainder = 0.0,
            note = note
        )
    }

    /** 单次容量口径反查：给定缸径时可染布长，供排缸计划对照 */
    fun capacityFor(diameter: Double): Double {
        // 直径非正直接回 0，避免几何函数拿到非法值
        if (diameter.isNaN() || !diameter.isFinite() || diameter <= 0.0) return 0.0
        return VatFormGeometry.dyeableLengthOf(VatFormGeometry.surfaceAreaOf(diameter))
    }

    /** 完整档案：在评估结果上派生液重、铺布比率、停歇建议与安全容量 */
    fun profileOf(input: VatFormInput): VatFormProfile {
        val result = evaluate(input)
        return VatFormProfile(
            result = result,
            liquidWeightKg = VatFormMetrics.liquidWeightKg(result.liquidVolume),
            fitRatio = VatFormMetrics.fitRatio(input.clothAmount, result.dyeableLength),
            restMinutes = VatFormMetrics.restMinutes(0),
            safeCapacity = VatFormMetrics.safeCapacity(result.dyeableLength)
        )
    }

    /** 染液重量反查：从评估结果取液重，台账按缸记重 */
    fun liquidWeightKg(result: VatFormResult): Double {
        return VatFormMetrics.liquidWeightKg(result.liquidVolume)
    }

    /** 铺布比率反查：布量占容量几成，超过 1 即溢出需分缸 */
    fun fitRatio(cloth: Double, capacity: Double): Double {
        return VatFormMetrics.fitRatio(cloth, capacity)
    }

    /** 缸径单项校验：返回错误码，0 为合法，供表单逐字段提示 */
    fun diameterCode(diameter: Double): Int {
        if (diameter.isNaN() || !diameter.isFinite()) return VatFormCode.DIRTY_FLOAT
        if (diameter <= 0.0) return VatFormCode.BAD_DIAMETER
        if (diameter > VAT_DIAMETER_MAX || diameter < VAT_DIAMETER_MIN) return VatFormCode.OUT_OF_RANGE
        return VatFormCode.OK
    }

    /** 液深单项校验：口径与缸径一致，单独成方法便于逐字段复核 */
    fun depthCode(depth: Double): Int {
        if (depth.isNaN() || !depth.isFinite()) return VatFormCode.DIRTY_FLOAT
        if (depth <= 0.0) return VatFormCode.BAD_DEPTH
        if (depth > BATH_DEPTH_MAX || depth < BATH_DEPTH_MIN) return VatFormCode.OUT_OF_RANGE
        return VatFormCode.OK
    }

    /** 布量单项校验：负值标记账方向错误，超长记溢出码 */
    fun clothCode(cloth: Double): Int {
        if (cloth.isNaN() || !cloth.isFinite()) return VatFormCode.DIRTY_FLOAT
        if (cloth < 0.0) return VatFormCode.BAD_CLOTH
        if (cloth > CLOTH_LENGTH_MAX) return VatFormCode.CLOTH_OVERFLOW
        return VatFormCode.OK
    }

    /** 两缸容量比较：返回 1 / 0 / -1，供排缸表排序，不依赖浮点大小符号 */
    fun compareCapacity(a: VatFormResult, b: VatFormResult): Int {
        return a.dyeableLength.compareTo(b.dyeableLength)
    }
}
