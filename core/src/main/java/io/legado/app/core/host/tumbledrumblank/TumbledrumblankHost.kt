package io.legado.app.core.host.tumbledrumblank

/**
 * 六种兜底 Host。
 * 为什么这样兜：异常输入不抛异常、不出 null，而是夹紧/回填为合法区间内的
 * 确定值，并在结果里写明触发的兜底情形，供上层区分正常料与兜底料。
 * 适用条件：六类情形各有独立工厂方法；dispatcher 按固定优先级判定，
 * 优先级先排无法比较的 NaN，再排零、负、超上限、低于下限。
 */
class TumbledrumblankHost {

    /** 兜底一：空坯料。三维全零无体积，回填默认坯料并标记无效。 */
    fun emptyBlank(): TumbledrumblankResult = TumbledrumblankResult(
        kind = TumbledrumBlankKind.EMPTY.code,
        kindLabel = TumbledrumBlankKind.EMPTY.label,
        valid = false,
        fallbackNote = "空坯料：三维尺寸全零，已回填默认坯料",
        lengthMm = TumbledrumblankLimits.DEFAULT_LENGTH,
        widthMm = TumbledrumblankLimits.DEFAULT_WIDTH,
        thicknessMm = TumbledrumblankLimits.DEFAULT_THICKNESS,
        hardnessMohs = TumbledrumblankLimits.DEFAULT_HARDNESS
    )

    /** 兜底二：零硬度。硬度夹紧到莫氏下限，尺寸保持入参并经尺寸夹紧。 */
    fun zeroHardness(
        lengthMm: Double,
        widthMm: Double,
        thicknessMm: Double,
        hardnessMohs: Double
    ): TumbledrumblankResult {
        val safeHardness = clampHardness(hardnessMohs)
        return TumbledrumblankResult(
            kind = TumbledrumBlankKind.ZERO_HARDNESS.code,
            kindLabel = TumbledrumBlankKind.ZERO_HARDNESS.label,
            valid = false,
            fallbackNote = "零硬度：硬度已夹紧到莫氏下限",
            lengthMm = clampDim(lengthMm),
            widthMm = clampDim(widthMm),
            thicknessMm = clampDim(thicknessMm),
            hardnessMohs = safeHardness
        )
    }

    /** 兜底三：负尺寸。负向尺寸夹紧到尺寸下限，不保留负值。 */
    fun negativeDim(
        lengthMm: Double,
        widthMm: Double,
        thicknessMm: Double,
        hardnessMohs: Double
    ): TumbledrumblankResult = TumbledrumblankResult(
        kind = TumbledrumBlankKind.NEGATIVE_DIM.code,
        kindLabel = TumbledrumBlankKind.NEGATIVE_DIM.label,
        valid = false,
        fallbackNote = "负尺寸：负值已夹紧到尺寸下限",
        lengthMm = clampDim(lengthMm),
        widthMm = clampDim(widthMm),
        thicknessMm = clampDim(thicknessMm),
        hardnessMohs = clampHardness(hardnessMohs)
    )

    /** 兜底四：参数全 NaN。所有数值回填默认值，不把 NaN 带进后续运算。 */
    fun allNaN(): TumbledrumblankResult = TumbledrumblankResult(
        kind = TumbledrumBlankKind.ALL_NAN.code,
        kindLabel = TumbledrumBlankKind.ALL_NAN.label,
        valid = false,
        fallbackNote = "参数全 NaN：已回填默认坯料与默认硬度",
        lengthMm = TumbledrumblankLimits.DEFAULT_LENGTH,
        widthMm = TumbledrumblankLimits.DEFAULT_WIDTH,
        thicknessMm = TumbledrumblankLimits.DEFAULT_THICKNESS,
        hardnessMohs = TumbledrumblankLimits.DEFAULT_HARDNESS
    )

    /** 兜底五：极巨超上限。各尺寸夹紧到上限，硬度同步夹紧。 */
    fun huge(
        lengthMm: Double,
        widthMm: Double,
        thicknessMm: Double,
        hardnessMohs: Double
    ): TumbledrumblankResult = TumbledrumblankResult(
        kind = TumbledrumBlankKind.HUGE.code,
        kindLabel = TumbledrumBlankKind.HUGE.label,
        valid = false,
        fallbackNote = "极巨超上限：尺寸已夹紧到上限",
        lengthMm = clampDim(lengthMm),
        widthMm = clampDim(widthMm),
        thicknessMm = clampDim(thicknessMm),
        hardnessMohs = clampHardness(hardnessMohs)
    )

    /** 兜底六：极微低于下限。各尺寸夹紧到下限，硬度同步夹紧。 */
    fun tiny(
        lengthMm: Double,
        widthMm: Double,
        thicknessMm: Double,
        hardnessMohs: Double
    ): TumbledrumblankResult = TumbledrumblankResult(
        kind = TumbledrumBlankKind.TINY.code,
        kindLabel = TumbledrumBlankKind.TINY.label,
        valid = false,
        fallbackNote = "极微低于下限：尺寸已夹紧到下限",
        lengthMm = clampDim(lengthMm),
        widthMm = clampDim(widthMm),
        thicknessMm = clampDim(thicknessMm),
        hardnessMohs = clampHardness(hardnessMohs)
    )

    /**
     * 统一兜底入口：按固定优先级判定六类情形，返回对应确定对象。
     * 优先级：全 NaN → 空坯料 → 零硬度 → 负尺寸 → 极巨 → 极微 → 正常。
     * 先判 NaN 是因为 NaN 与任何值比较都为 false，延后判会漏兜。
     */
    fun guard(
        lengthMm: Double,
        widthMm: Double,
        thicknessMm: Double,
        hardnessMohs: Double
    ): TumbledrumblankResult {
        if (lengthMm.isNaN() || widthMm.isNaN() || thicknessMm.isNaN() || hardnessMohs.isNaN()) {
            return allNaN()
        }
        if (lengthMm == 0.0 && widthMm == 0.0 && thicknessMm == 0.0) {
            return emptyBlank()
        }
        if (hardnessMohs <= 0.0) {
            return zeroHardness(lengthMm, widthMm, thicknessMm, hardnessMohs)
        }
        if (lengthMm < 0.0 || widthMm < 0.0 || thicknessMm < 0.0) {
            return negativeDim(lengthMm, widthMm, thicknessMm, hardnessMohs)
        }
        if (lengthMm > TumbledrumblankLimits.MAX_DIM ||
            widthMm > TumbledrumblankLimits.MAX_DIM ||
            thicknessMm > TumbledrumblankLimits.MAX_DIM ||
            hardnessMohs > TumbledrumblankLimits.MAX_HARDNESS
        ) {
            return huge(lengthMm, widthMm, thicknessMm, hardnessMohs)
        }
        if (lengthMm < TumbledrumblankLimits.MIN_DIM ||
            widthMm < TumbledrumblankLimits.MIN_DIM ||
            thicknessMm < TumbledrumblankLimits.MIN_DIM
        ) {
            return tiny(lengthMm, widthMm, thicknessMm, hardnessMohs)
        }
        // 正常输入：原样返回并标记有效，硬度夹紧到合法区间
        return TumbledrumblankResult(
            kind = TumbledrumBlankKind.VALID.code,
            kindLabel = TumbledrumBlankKind.VALID.label,
            valid = true,
            fallbackNote = "正常坯料",
            lengthMm = lengthMm,
            widthMm = widthMm,
            thicknessMm = thicknessMm,
            hardnessMohs = clampHardness(hardnessMohs)
        )
    }

    /** 尺寸夹紧：NaN 回填默认，低于下限取下限，高于上限取上限，其余原样。 */
    private fun clampDim(value: Double): Double = when {
        value.isNaN() -> TumbledrumblankLimits.DEFAULT_LENGTH
        value < TumbledrumblankLimits.MIN_DIM -> TumbledrumblankLimits.MIN_DIM
        value > TumbledrumblankLimits.MAX_DIM -> TumbledrumblankLimits.MAX_DIM
        else -> value
    }

    /** 硬度夹紧：NaN 回填默认，越界取莫氏上下限。 */
    private fun clampHardness(value: Double): Double = when {
        value.isNaN() -> TumbledrumblankLimits.DEFAULT_HARDNESS
        value < TumbledrumblankLimits.MIN_HARDNESS -> TumbledrumblankLimits.MIN_HARDNESS
        value > TumbledrumblankLimits.MAX_HARDNESS -> TumbledrumblankLimits.MAX_HARDNESS
        else -> value
    }

    /** 公开尺寸夹紧：供上层在不构造结果对象时复用同一夹紧口径。 */
    fun sanitizeDim(value: Double): Double = clampDim(value)

    /** 公开硬度夹紧：与兜底入口使用同一莫氏区间。 */
    fun sanitizeHardness(value: Double): Double = clampHardness(value)

    /**
     * 只判定兜底情形码：返回 VALID 或六类之一的 code，不构造完整结果。
     * 判定优先级与 guard 一致：NaN → 空 → 零硬度 → 负尺寸 → 极巨 → 极微。
     */
    fun classifyCode(
        lengthMm: Double,
        widthMm: Double,
        thicknessMm: Double,
        hardnessMohs: Double
    ): Int {
        if (lengthMm.isNaN() || widthMm.isNaN() || thicknessMm.isNaN() || hardnessMohs.isNaN()) {
            return TumbledrumBlankKind.ALL_NAN.code
        }
        if (lengthMm == 0.0 && widthMm == 0.0 && thicknessMm == 0.0) {
            return TumbledrumBlankKind.EMPTY.code
        }
        if (hardnessMohs <= 0.0) return TumbledrumBlankKind.ZERO_HARDNESS.code
        if (lengthMm < 0.0 || widthMm < 0.0 || thicknessMm < 0.0) {
            return TumbledrumBlankKind.NEGATIVE_DIM.code
        }
        if (lengthMm > TumbledrumblankLimits.MAX_DIM ||
            widthMm > TumbledrumblankLimits.MAX_DIM ||
            thicknessMm > TumbledrumblankLimits.MAX_DIM ||
            hardnessMohs > TumbledrumblankLimits.MAX_HARDNESS
        ) {
            return TumbledrumBlankKind.HUGE.code
        }
        if (lengthMm < TumbledrumblankLimits.MIN_DIM ||
            widthMm < TumbledrumblankLimits.MIN_DIM ||
            thicknessMm < TumbledrumblankLimits.MIN_DIM
        ) {
            return TumbledrumBlankKind.TINY.code
        }
        return TumbledrumBlankKind.VALID.code
    }

    /** 尺寸合法区间文案：供兜底提示展示，限值集中在 Limits 不改写。 */
    fun dimensionRangeText(): String =
        "${TumbledrumblankLimits.MIN_DIM}–${TumbledrumblankLimits.MAX_DIM} mm"

    /** 硬度合法区间文案：莫氏刻度上下限。 */
    fun hardnessRangeText(): String =
        "莫氏 ${TumbledrumblankLimits.MIN_HARDNESS}–${TumbledrumblankLimits.MAX_HARDNESS}"
}
