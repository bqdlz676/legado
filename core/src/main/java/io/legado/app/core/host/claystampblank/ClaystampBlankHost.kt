package io.legado.app.core.host.claystampblank

/**
 * 六种兜底场景主管：把脏输入收敛为确定的安全对象。
 * 口径：任何分支都返回 BlankResult，字段不为 null；钳制与补值分开标记，
 * 便于上游区分"参数被修正"与"缺省值被填入"。
 */
class ClaystampBlankHost {

    /**
     * 兜底主入口。
     * 判定顺序：全 NaN 优先 → 空俑体 → 零肩宽 → 负泥料 → 极巨 → 极微 → 直通。
     * 为什么全 NaN 最先：三项皆非有限时，分项钳制没有基准，只能整体回落缺省规格。
     */
    fun safeOf(heightCm: Double, shoulderCm: Double, clayKg: Double): BlankResult {
        val allNonFinite = !heightCm.isFinite() && !shoulderCm.isFinite() && !clayKg.isFinite()
        if (allNonFinite) {
            return BlankResult(
                errorCode = BlankCode.BLANK_ALL_NAN,
                caseLabel = BlankCase.ALL_NAN.label,
                heightCm = BlankBounds.DEFAULT_HEIGHT,
                shoulderCm = BlankBounds.DEFAULT_SHOULDER,
                clayKg = BlankBounds.DEFAULT_CLAY,
                clamped = false,
                filled = true,
                reason = BlankCase.ALL_NAN.reason
            )
        }

        // 分项规范化：非有限或非正的尺寸补缺省；泥料负值或非有限钳到下限。
        val height = normalizeHeight(heightCm)
        val shoulder = normalizeShoulder(shoulderCm)
        val clay = normalizeClay(clayKg)
        var filled = height.filled || shoulder.filled || clay.filled
        var clamped = height.clamped || shoulder.clamped || clay.clamped

        // 场景判定按优先级取首个命中；后续钳制只改数值，不改场景归属。
        val primary = when {
            heightCm.isNaN() || heightCm <= 0.0 -> BlankCase.EMPTY_BODY
            shoulderCm.isNaN() || shoulderCm <= 0.0 -> BlankCase.ZERO_SHOULDER
            !clayCmIsFinite(clayKg) || clayKg < 0.0 -> BlankCase.NEG_CLAY
            heightCm > BlankBounds.HEIGHT_MAX || shoulderCm > BlankBounds.SHOULDER_MAX ||
                clayKg > BlankBounds.CLAY_MAX -> BlankCase.OVERSIZE
            heightCm < BlankBounds.HEIGHT_MIN || shoulderCm < BlankBounds.SHOULDER_MIN ||
                clayKg < BlankBounds.CLAY_MIN -> BlankCase.UNDERSIZE
            else -> null
        }

        if (primary == null) {
            // 合法直通：原值落入区间，不补值也不钳制。
            return BlankResult(
                errorCode = BlankCode.OK_SAFE,
                caseLabel = "直通",
                heightCm = height.value,
                shoulderCm = shoulder.value,
                clayKg = clay.value,
                clamped = false,
                filled = false,
                reason = "参数合法，原样通过"
            )
        }
        return BlankResult(
            errorCode = primary.code,
            caseLabel = primary.label,
            heightCm = height.value,
            shoulderCm = shoulder.value,
            clayKg = clay.value,
            clamped = clamped,
            filled = filled,
            reason = primary.reason
        )
    }

    /** 空俑体场景：俑高为零的确定性兜底对象。 */
    fun emptyBody(): BlankResult = safeOf(0.0, BlankBounds.DEFAULT_SHOULDER, BlankBounds.DEFAULT_CLAY)

    /** 零肩宽场景：肩宽为零的确定性兜底对象。 */
    fun zeroShoulder(): BlankResult = safeOf(BlankBounds.DEFAULT_HEIGHT, 0.0, BlankBounds.DEFAULT_CLAY)

    /** 负泥料量场景：泥料为负的确定性兜底对象。 */
    fun negativeClay(): BlankResult = safeOf(BlankBounds.DEFAULT_HEIGHT, BlankBounds.DEFAULT_SHOULDER, -1.0)

    /** 参数全 NaN 场景：三项皆 NaN 的确定性兜底对象。 */
    fun allNaN(): BlankResult = safeOf(Double.NaN, Double.NaN, Double.NaN)

    /** 极巨场景：三项均超上限的确定性兜底对象。 */
    fun oversized(): BlankResult = safeOf(300.0, 150.0, 800.0)

    /** 极微场景：三项均低于下限的确定性兜底对象。 */
    fun undersized(): BlankResult = safeOf(1.0, 0.3, 0.02)

    /** 六种场景标签清单：固定枚举顺序，供兜底覆盖自检与报表列名使用。 */
    fun caseLabels(): List<String> = BlankCase.values().map { it.label }

    /** 按错误码取场景说明；未知码回落空串，避免备注出现未登记场景。 */
    fun reasonOf(code: Int): String = BlankCase.values().firstOrNull { it.code == code }?.reason ?: ""

    /** 缺省规格说明：返回固定备注文案，全 NaN 与缺字段场景共用同一口径。 */
    fun defaultSpecNote(): String = DEFAULT_SPEC_NOTE

    /** 是否直通：错误码为合法直通码即未经过兜底，供调用方分流处理。 */
    fun isSafe(result: BlankResult): Boolean = result.errorCode == BlankCode.OK_SAFE

    /** 场景错误码清单：与枚举一一对应，供校验表登记与测试对账。 */
    fun caseCodes(): List<Int> = BlankCase.values().map { it.code }

    /** 是否已处理：钳制或补值任一为真即记为已加工，便于区分原始值与修正值。 */
    fun processed(result: BlankResult): Boolean = result.clamped || result.filled

    /** 安全规格三元组：从兜底结果拆出高 / 肩宽 / 泥料，便于批量取用。 */
    fun safeTriple(result: BlankResult): Triple<Double, Double, Double> {
        return Triple(result.heightCm, result.shoulderCm, result.clayKg)
    }

    /** 数值钳制通用件：把输入收进 [min, max]；非有限值回落下限，由调用方决定是否补值。 */
    private fun clampRaw(raw: Double, min: Double, max: Double): Double {
        if (!raw.isFinite()) {
            return min
        }
        return raw.coerceIn(min, max)
    }

    /** 高度规范化：非有限或非正补缺省；超界钳到上下限。 */
    private fun normalizeHeight(raw: Double): Norm {
        if (!raw.isFinite() || raw <= 0.0) {
            return Norm(BlankBounds.DEFAULT_HEIGHT, clamped = false, filled = true)
        }
        val clamped = raw.coerceIn(BlankBounds.HEIGHT_MIN, BlankBounds.HEIGHT_MAX)
        return Norm(clamped, clamped != raw, filled = false)
    }

    /** 肩宽规范化：口径与高度一致，缺省肩宽单独取定。 */
    private fun normalizeShoulder(raw: Double): Norm {
        if (!raw.isFinite() || raw <= 0.0) {
            return Norm(BlankBounds.DEFAULT_SHOULDER, clamped = false, filled = true)
        }
        val clamped = raw.coerceIn(BlankBounds.SHOULDER_MIN, BlankBounds.SHOULDER_MAX)
        return Norm(clamped, clamped != raw, filled = false)
    }

    /** 泥料规范化：负值与非有限都落到下限；超上限钳到上限。 */
    private fun normalizeClay(raw: Double): Norm {
        if (!raw.isFinite() || raw < 0.0) {
            return Norm(BlankBounds.CLAY_MIN, clamped = true, filled = false)
        }
        val clamped = raw.coerceIn(BlankBounds.CLAY_MIN, BlankBounds.CLAY_MAX)
        return Norm(clamped, clamped != raw, filled = false)
    }

    /** 泥料是否非有限：单独判断，供场景归类使用。 */
    private fun clayCmIsFinite(raw: Double): Boolean = raw.isFinite()

    /** 规范化中间结果：value 为落定数值，clamped/filled 为处理标记。 */
    private data class Norm(val value: Double, val clamped: Boolean, val filled: Boolean)
}
