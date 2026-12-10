package io.legado.app.core.host.frayedgeblank

import kotlin.math.abs

/**
 * 兜底 Host：六种坏输入各返回确定对象，纠正到安全默认值后再交上层。
 * 设计原则：识别与纠正分离——先定工况，再按工况统一清洗；任何分支都不允许落到 null 或异常。
 */
class FrayEdgeHost {

    /**
     * 解析入口。
     * @param present 整条蒲团记录是否存在；false 直接按空蒲团兜底。
     */
    fun resolve(present: Boolean, d: Double, h: Double, r: Double): FrayEdgeBlankResult {
        // 工况一：空蒲团。记录缺失时不读数值，直接回默认尺寸，避免空指针。
        if (!present) {
            return FrayEdgeBlankResult(
                caseKey = FrayEdgeBlankResult.CASE_EMPTY,
                caseLabel = "空蒲团",
                recovered = true,
                diameterCm = FrayEdgeBlankResult.DEFAULT_DIAMETER,
                thicknessCm = FrayEdgeBlankResult.DEFAULT_THICKNESS,
                ropeDiameterCm = FrayEdgeBlankResult.DEFAULT_ROPE,
                note = "记录缺失，按常规默认尺寸兜底",
                errorCode = FrayEdgeBlankResult.CODE_RECOVERED
            )
        }

        // 工况四：参数全 NaN。必须在负径/极微判定之前识别，否则 NaN 比较会全部落空。
        if (d.isNaN() && h.isNaN() && r.isNaN()) {
            return recovered(
                FrayEdgeBlankResult.CASE_ALL_NAN,
                "参数全为 NaN，已回安全默认值",
                d, h, r
            )
        }

        // 工况三：任一尺寸为负。负号说明方位反向，直径取绝对值；绳径/厚度负值按越下限夹紧。
        if (d < 0.0 || h < 0.0 || r < 0.0) {
            return recovered(
                FrayEdgeBlankResult.CASE_NEGATIVE_DIAMETER,
                "尺寸为负，已纠正到安全区间",
                d, h, r
            )
        }

        // 工况二：零厚度。厚度为 0 叠不成层，厚度字段回默认值。
        if (h == 0.0) {
            return recovered(
                FrayEdgeBlankResult.CASE_ZERO_THICKNESS,
                "厚度为零，已回默认厚度",
                d, h, r
            )
        }

        // 工况五：极巨。任一参数超上限，统一夹紧到上限。
        if (d > FrayEdgeBlankResult.DIAMETER_MAX ||
            h > FrayEdgeBlankResult.THICKNESS_MAX ||
            r > FrayEdgeBlankResult.ROPE_MAX
        ) {
            return recovered(
                FrayEdgeBlankResult.CASE_HUGE,
                "参数超出上限，已夹紧到最大值",
                d, h, r
            )
        }

        // 工况六：极微。任一参数在 (0, 下限) 之间，夹紧到下限；NaN 到此已被前面分支拦截。
        if (d in 0.0..FrayEdgeBlankResult.DIAMETER_MIN ||
            h in 0.0..FrayEdgeBlankResult.THICKNESS_MIN ||
            r in 0.0..FrayEdgeBlankResult.ROPE_MIN
        ) {
            return recovered(
                FrayEdgeBlankResult.CASE_TINY,
                "参数低于下限，已夹紧到最小值",
                d, h, r
            )
        }

        // 兜底拦截：任一字段非有限值（单个 NaN/Inf）在此收口，回默认值，
        // 避免非有限值原样透传到正常分支污染上层计算。
        if (!isFinite(d) || !isFinite(h) || !isFinite(r)) {
            return recovered(
                FrayEdgeBlankResult.CASE_ALL_NAN,
                "含非有限值，已回安全默认值",
                d, h, r
            )
        }

        // 正常入参：原样保留，不做改写。
        return FrayEdgeBlankResult(
            caseKey = FrayEdgeBlankResult.CASE_NORMAL,
            caseLabel = "正常",
            recovered = false,
            diameterCm = d,
            thicknessCm = h,
            ropeDiameterCm = r,
            note = "ok",
            errorCode = FrayEdgeBlankResult.CODE_OK
        )
    }

    /** 兜底分支统一构造：先把坏值清洗成安全值，再挂工况标签。 */
    private fun recovered(
        key: String,
        note: String,
        d: Double,
        h: Double,
        r: Double
    ): FrayEdgeBlankResult {
        val (safeD, safeH, safeR) = sanitize(d, h, r)
        val label = when (key) {
            FrayEdgeBlankResult.CASE_ZERO_THICKNESS -> "零厚度"
            FrayEdgeBlankResult.CASE_NEGATIVE_DIAMETER -> "负直径"
            FrayEdgeBlankResult.CASE_ALL_NAN -> "全 NaN"
            FrayEdgeBlankResult.CASE_HUGE -> "极巨"
            FrayEdgeBlankResult.CASE_TINY -> "极微"
            else -> "兜底"
        }
        return FrayEdgeBlankResult(
            caseKey = key,
            caseLabel = label,
            recovered = true,
            diameterCm = safeD,
            thicknessCm = safeH,
            ropeDiameterCm = safeR,
            note = note,
            errorCode = FrayEdgeBlankResult.CODE_RECOVERED
        )
    }

    /** 工况中文描述：按键名给一句处置说明，供兜底卡片直接引用。 */
    fun caseDescription(caseKey: String): String {
        return when (caseKey) {
            FrayEdgeBlankResult.CASE_EMPTY -> "记录缺失，整团蒲团按默认尺寸补位"
            FrayEdgeBlankResult.CASE_ZERO_THICKNESS -> "厚度为零，补回默认厚度再成型"
            FrayEdgeBlankResult.CASE_NEGATIVE_DIAMETER -> "直径反向，取绝对值后夹紧区间"
            FrayEdgeBlankResult.CASE_ALL_NAN -> "数值失稳，整组回安全默认值"
            FrayEdgeBlankResult.CASE_HUGE -> "尺寸超上限，夹紧到最大可成型值"
            FrayEdgeBlankResult.CASE_TINY -> "尺寸低于下限，夹紧到最小可成型值"
            FrayEdgeBlankResult.CASE_NORMAL -> "入参正常，无需纠正"
            else -> "未知工况"
        }
    }

    /** 安全区间表：三个维度各自的下限与上限，供上层做同类夹紧时对齐口径。 */
    fun safeRanges(): Map<String, Pair<Double, Double>> {
        return mapOf(
            "diameter" to (FrayEdgeBlankResult.DIAMETER_MIN to FrayEdgeBlankResult.DIAMETER_MAX),
            "thickness" to (FrayEdgeBlankResult.THICKNESS_MIN to FrayEdgeBlankResult.THICKNESS_MAX),
            "rope" to (FrayEdgeBlankResult.ROPE_MIN to FrayEdgeBlankResult.ROPE_MAX)
        )
    }

    /**
     * 首个失效字段定位：按直径、厚度、绳径顺序找第一个非有限值，返回字段名；都有效回 "none"。
     * 适用条件：排障用，只报告第一个坏字段，避免一次刷屏；不改变纠正结果。
     */
    fun firstBrokenField(d: Double, h: Double, r: Double): String {
        if (!isFinite(d)) {
            return "diameter"
        }
        if (!isFinite(h)) {
            return "thickness"
        }
        if (!isFinite(r)) {
            return "rope"
        }
        return "none"
    }

    /**
     * 数值清洗：非有限值回默认；负值取绝对值；最后按各自区间夹紧。
     * 顺序不能反：先修非有限值，否则 NaN 进 clamp 会原样透传。
     */
    private fun sanitize(d: Double, h: Double, r: Double): Triple<Double, Double, Double> {
        val safeD = when {
            !isFinite(d) -> FrayEdgeBlankResult.DEFAULT_DIAMETER
            d < 0.0 -> abs(d).coerceIn(FrayEdgeBlankResult.DIAMETER_MIN, FrayEdgeBlankResult.DIAMETER_MAX)
            else -> d.coerceIn(FrayEdgeBlankResult.DIAMETER_MIN, FrayEdgeBlankResult.DIAMETER_MAX)
        }
        val safeH = when {
            !isFinite(h) -> FrayEdgeBlankResult.DEFAULT_THICKNESS
            h < 0.0 -> abs(h).coerceIn(FrayEdgeBlankResult.THICKNESS_MIN, FrayEdgeBlankResult.THICKNESS_MAX)
            else -> h.coerceIn(FrayEdgeBlankResult.THICKNESS_MIN, FrayEdgeBlankResult.THICKNESS_MAX)
        }
        val safeR = when {
            !isFinite(r) -> FrayEdgeBlankResult.DEFAULT_ROPE
            r < 0.0 -> r.coerceIn(FrayEdgeBlankResult.ROPE_MIN, FrayEdgeBlankResult.ROPE_MAX)
            else -> r.coerceIn(FrayEdgeBlankResult.ROPE_MIN, FrayEdgeBlankResult.ROPE_MAX)
        }
        return Triple(safeD, safeH, safeR)
    }

    /** 有限性判断：NaN 与正负无穷都视为不可用。 */
    private fun isFinite(value: Double): Boolean = !value.isNaN() && !value.isInfinite()
}
