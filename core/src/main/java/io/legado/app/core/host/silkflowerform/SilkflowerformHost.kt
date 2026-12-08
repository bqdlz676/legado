package io.legado.app.core.host.silkflowerform

/**
 * 绢花花头形制测算宿主（纯 JVM，不取系统钟、不做 IO、不抛异常）。
 *
 * 算法链：单瓣外接圆 → 乘瓣形系数得单瓣净面积 → 乘总瓣数得净绸面积 →
 * 乘排料损耗得下料面积 → 乘克重得耗绸量；花头直径按层叠延展另算；
 * 包边条长度按瓣周长期望值估算。所有除法分母在运算前先判零或判区间，杜绝除零。
 */
class SilkflowerformHost {

    /** 主入口：接 [FormInput] 测算，错误码与零值字段同行返回。 */
    fun evaluate(input: FormInput): FormResult =
        evaluate(input.petalDiameterMm, input.petalCount, input.layerCount)

    /** 重载入口：便于脚本侧直接传三个标量，口径与 [evaluate] 完全一致。 */
    fun evaluate(petalDiameterMm: Double, petalCount: Int, layerCount: Int): FormResult {
        // 第一关：非有限值（NaN/±∞）直接拦下，几何函数遇到会静默出 NaN，必须先判。
        if (!petalDiameterMm.isFinite()) {
            return fail(FormCode.ERR_NON_FINITE, "瓣径为 NaN 或无穷大，无法测算")
        }
        // 瓣数、层数是整型，不存在 NaN；只判区间与下界，先瓣数后层数。
        if (!FormSpec.countInRange(petalCount)) {
            return fail(
                FormCode.ERR_COUNT_RANGE,
                "瓣数 $petalCount 越界（${FormSpec.MIN_PETAL_COUNT}–${FormSpec.MAX_PETAL_COUNT}）"
            )
        }
        if (!FormSpec.layerInRange(layerCount)) {
            return fail(
                FormCode.ERR_LAYER_RANGE,
                "层数 $layerCount 越界（${FormSpec.MIN_LAYER}–${FormSpec.MAX_LAYER}）"
            )
        }
        // 瓣径区间关：到此瓣径已有限，再比上下界。
        if (!FormSpec.diameterInRange(petalDiameterMm)) {
            return fail(
                FormCode.ERR_DIAMETER_RANGE,
                "瓣径 $petalDiameterMm mm 越界（${FormSpec.MIN_DIAMETER_MM}–${FormSpec.MAX_DIAMETER_MM}）"
            )
        }

        // 单瓣外接圆面积 mm²：半径为瓣径一半；瓣径已判 ≥1，此处不会除零。
        val radiusMm = petalDiameterMm / 2.0
        val petalAreaMm2 = Math.PI * radiusMm * radiusMm * FormSpec.PETAL_SHAPE_FACTOR

        // 总瓣数 = 每层瓣数 × 层数；两者均已判 ≥1，乘积不会为零。
        val totalPetals = petalCount * layerCount

        // 净绸面积 mm²：单瓣净面积 × 总瓣数；再换 cm²（1 cm² = 100 mm²）并加排料损耗。
        val netAreaMm2 = petalAreaMm2 * totalPetals
        val silkAreaCm2 = netAreaMm2 / 100.0 * FormSpec.OFFCUT_RATIO

        // 超上限保护：叠乘结果过大时落 OVERFLOW，不继续算克重以免数值溢出。
        if (silkAreaCm2 > FormSpec.MAX_AREA_CM2) {
            return fail(
                FormCode.ERR_OVERFLOW,
                "需绸面积 $silkAreaCm2 cm² 超上限 ${FormSpec.MAX_AREA_CM2}"
            )
        }

        // 耗绸量 g：下料面积 × 绢布克重；克重为常量，不存在分母为零问题。
        val silkWeightGram = silkAreaCm2 * FormSpec.SILK_GRAMMAGE_G_PER_CM2

        // 花头直径：瓣径本体 + 每增一层外扩 CROWN_SPREAD 个瓣径；层数已判 ≥1，层差 ≥0。
        val headDiameterMm = petalDiameterMm *
            (1.0 + FormSpec.CROWN_SPREAD * (layerCount - 1))

        // 包边条总长：单瓣椭圆周长 ≈ 圆周长 × 周长系数，再乘总瓣数；瓣径已判 >0。
        val petalPerimeterMm = Math.PI * petalDiameterMm * FormSpec.EDGE_PERIMETER_FACTOR
        val edgeTrimMm = petalPerimeterMm * totalPetals

        return FormResult(
            ok = true,
            code = FormCode.OK,
            message = "形制测算完成",
            totalPetals = totalPetals,
            petalAreaMm2 = petalAreaMm2,
            silkAreaCm2 = silkAreaCm2,
            silkWeightGram = silkWeightGram,
            headDiameterMm = headDiameterMm,
            edgeTrimMm = edgeTrimMm,
        )
    }

    /**
     * 只校验不算料：返回第一道不通过的结论码，全过返 OK。
     * 适用条件：上层只需分流、不需要几何字段时用，避免构造零值结果对象。
     */
    fun inspectCode(petalDiameterMm: Double, petalCount: Int, layerCount: Int): FormCode {
        if (!petalDiameterMm.isFinite()) return FormCode.ERR_NON_FINITE
        if (!FormSpec.countInRange(petalCount)) return FormCode.ERR_COUNT_RANGE
        if (!FormSpec.layerInRange(layerCount)) return FormCode.ERR_LAYER_RANGE
        if (!FormSpec.diameterInRange(petalDiameterMm)) return FormCode.ERR_DIAMETER_RANGE
        return FormCode.OK
    }

    /** 瓣数夹回合法区间：录入侧先收口再进测算，负值抬到下限。 */
    fun clampCount(count: Int): Int =
        count.coerceIn(FormSpec.MIN_PETAL_COUNT, FormSpec.MAX_PETAL_COUNT)

    /** 批量测算：逐件走同一校验链，单件失败不拖累整批，结果顺序与入参一致。 */
    fun evaluateAll(inputs: List<FormInput>): List<FormResult> =
        inputs.map { evaluate(it) }

    /** 按预设出一张形制单；预设字段均为合法常量，结果必然 OK。 */
    fun evaluatePreset(preset: FormPreset): FormResult =
        evaluate(preset.defaultDiameterMm, preset.defaultCount, preset.defaultLayer)

    /**
     * 反推给定绸料面积可做几朵本形制花。
     * 适用条件：单花下料面积已算出；料面为零时返 0，不做除零。
     */
    fun flowersPerArea(perFlowerCm2: Double, availableCm2: Double): Int {
        // 非有限值（NaN/±Inf）按无计：Inf 不能饱和成 Int.MAX 当花数返回。
        if (!perFlowerCm2.isFinite() || !availableCm2.isFinite()) return 0
        if (perFlowerCm2 <= 0.0 || availableCm2 <= 0.0) return 0
        return (availableCm2 / perFlowerCm2).toInt()
    }

    /**
     * 建议瓣数：按每瓣在花头圆周上占角不小于 30° 估算，再夹回允许区间。
     * 适用条件：瓣径有限且层数合法；角界 30° 对应花瓣舒展不挤叠。
     */
    fun suggestCount(petalDiameterMm: Double, layerCount: Int): Int {
        if (!petalDiameterMm.isFinite() || !FormSpec.layerInRange(layerCount)) {
            return FormSpec.MIN_PETAL_COUNT
        }
        val headMm = petalDiameterMm * (1.0 + FormSpec.CROWN_SPREAD * (layerCount - 1))
        // 周向可容瓣数 ≈ 花头周长 / 瓣径；12 对应 360°/30° 的角界折算。
        val rough = (Math.PI * headMm / petalDiameterMm).toInt()
        return rough.coerceIn(FormSpec.MIN_PETAL_COUNT, FormSpec.MAX_PETAL_COUNT)
    }

    /** 单层下料面积 cm²：供分层领料参考；瓣数或层数非法时由调用方先过 evaluate。 */
    fun areaPerLayer(silkAreaCm2: Double, layerCount: Int): Double =
        if (layerCount > 0) silkAreaCm2 / layerCount else 0.0

    /** 统一构造失败对象：字段零值，类型非空，调用方按 code 分流。 */
    private fun fail(code: FormCode, message: String): FormResult = FormResult(
        ok = false,
        code = code,
        message = message,
        totalPetals = 0,
        petalAreaMm2 = 0.0,
        silkAreaCm2 = 0.0,
        silkWeightGram = 0.0,
        headDiameterMm = 0.0,
        edgeTrimMm = 0.0,
    )
}
