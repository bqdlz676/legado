package io.legado.app.core.host.slateblank

import kotlin.math.floor

/**
 * 空态兜底宿主。
 *
 * 判定顺序写死：先全 NaN，再其余非有限数，再负尺寸，再空简，
 * 再零字径，再极巨，再极微，最后成形。顺序决定等值输入归哪一类，
 * 调换顺序会改变归属，因此注释里逐条记明。
 */
class SlateBlankHost {

    /**
     * 主入口：三尺寸入，确定报告出。
     *
     * 适用条件：任意 Double 取值，包括 NaN、正负无穷、零、负值；
     * 内部逐级兜底，不抛异常，报告字段全部有值。
     */
    fun resolve(lengthCm: Double, widthCm: Double, diameterCm: Double): BlankReport {
        val category = detect(lengthCm, widthCm, diameterCm)
        return if (category == BlankCategory.VALID) {
            estimateValid(lengthCm, widthCm, diameterCm)
        } else {
            fallback(category, lengthCm, widthCm, diameterCm, messageFor(category))
        }
    }

    /** 批量入口：逐条解析，退化结果随类别带出，不中断整批。 */
    fun resolveBatch(entries: List<Triple<Double, Double, Double>>): List<BlankReport> {
        return entries.map { resolve(it.first, it.second, it.third) }
    }

    /**
     * 类别判定：按写死顺序逐级短路。
     *
     * 顺序即归属优先级：全 NaN 优先于残缺非数；负尺寸优先于空简；
     * 零字径优先于量级判定；极巨优先于极微。
     */
    private fun detect(lengthCm: Double, widthCm: Double, diameterCm: Double): BlankCategory {
        if (lengthCm.isNaN() && widthCm.isNaN() && diameterCm.isNaN()) {
            return BlankCategory.ALL_NAN
        }
        if (!isAllFinite(lengthCm, widthCm, diameterCm)) {
            return BlankCategory.GIANT
        }
        if (widthCm < 0.0 || lengthCm < 0.0) {
            return BlankCategory.NEGATIVE_WIDTH
        }
        if (lengthCm == 0.0 && widthCm == 0.0) {
            return BlankCategory.EMPTY_SLIP
        }
        if (diameterCm == 0.0) {
            return BlankCategory.ZERO_DIAMETER
        }
        if (lengthCm > BlankFallback.MAX_CM || widthCm > BlankFallback.MAX_CM ||
            diameterCm > BlankFallback.MAX_CM
        ) {
            return BlankCategory.GIANT
        }
        if (lengthCm < BlankFallback.MIN_CM || widthCm < BlankFallback.MIN_CM ||
            diameterCm < BlankFallback.MIN_CM
        ) {
            return BlankCategory.TINY
        }
        return BlankCategory.VALID
    }

    /** 成形估算：与简形包同口径的保守取整，任何守卫失败回落兜底档。 */
    private fun estimateValid(lengthCm: Double, widthCm: Double, diameterCm: Double): BlankReport {
        val rowPitch = diameterCm * 1.3
        val rows = floor((lengthCm - diameterCm * 0.3) / rowPitch).toInt().coerceAtLeast(0)
        val perRow = floor((widthCm - diameterCm * 0.3) / diameterCm).toInt().coerceAtLeast(0)
        val total = rows * perRow
        return BlankReport(
            category = BlankCategory.VALID,
            lengthCm = lengthCm,
            widthCm = widthCm,
            diameterCm = diameterCm,
            fallbackRows = rows,
            fallbackCharsPerRow = perRow,
            fallbackTotal = total,
            message = "成形"
        )
    }

    /** 兜底报告：三段载字一律取写死档位，保证退化对象字段齐整。 */
    private fun fallback(
        category: BlankCategory,
        lengthCm: Double,
        widthCm: Double,
        diameterCm: Double,
        message: String
    ): BlankReport {
        return BlankReport(
            category = category,
            lengthCm = lengthCm,
            widthCm = widthCm,
            diameterCm = diameterCm,
            fallbackRows = BlankFallback.ROWS,
            fallbackCharsPerRow = BlankFallback.CHARS_PER_ROW,
            fallbackTotal = BlankFallback.TOTAL,
            message = message
        )
    }

    /** 三个数皆有限才放行几何比较；NaN 与 Inf 都视为非有限。 */
    private fun isAllFinite(lengthCm: Double, widthCm: Double, diameterCm: Double): Boolean {
        return !lengthCm.isNaN() && !lengthCm.isInfinite() &&
            !widthCm.isNaN() && !widthCm.isInfinite() &&
            !diameterCm.isNaN() && !diameterCm.isInfinite()
    }

    /** 类别到人话说明：与枚举 label 对齐，描述坏输入的成因。 */
    private fun messageFor(category: BlankCategory): String {
        return when (category) {
            BlankCategory.VALID -> "成形"
            BlankCategory.EMPTY_SLIP -> "简身空白"
            BlankCategory.ZERO_DIAMETER -> "字径为零"
            BlankCategory.NEGATIVE_WIDTH -> "简身尺寸为负"
            BlankCategory.ALL_NAN -> "三数皆非数"
            BlankCategory.GIANT -> "尺寸超出极巨上限"
            BlankCategory.TINY -> "尺寸低于极微下限"
        }
    }

    /** 结果到人话描述：成形给估算载字，退化给类别与兜底档。 */
    fun describe(report: BlankReport): String {
        return if (report.isValid) {
            "${report.dimensionSummary}，估 ${report.fallbackRows} 行 × ${report.fallbackCharsPerRow} 字"
        } else {
            "${report.category.label}：${report.message}，兜底 ${report.fallbackTotal} 字"
        }
    }

    /** 是否需要兜底占位：退化类一律 true，成形 false。 */
    fun needsFallback(report: BlankReport): Boolean {
        return !report.isValid
    }

    /** 默认兜底报告：无任何输入时的安全占位，字段全部取写死档位。 */
    fun defaultReport(): BlankReport {
        return fallback(
            BlankCategory.EMPTY_SLIP,
            0.0,
            0.0,
            0.0,
            "默认空态占位"
        )
    }

    /** 单值有限性：NaN 与 Inf 都判非有限，供分项排查。 */
    fun isFinite(value: Double): Boolean {
        return !value.isNaN() && !value.isInfinite()
    }

    /** 退化类别清单：六类坏输入依次陈列，供批量遍历。 */
    fun degenerateCategories(): List<BlankCategory> {
        return BlankCategory.values().filter { it != BlankCategory.VALID }
    }

    /** 类别代码反查：码入类出，不匹配返回 null。 */
    fun categoryOf(code: Int): BlankCategory? {
        return BlankCategory.fromCode(code)
    }

    /** 三尺寸是否全有限：全有限才允许进入几何估算分支。 */
    fun allFinite(lengthCm: Double, widthCm: Double, diameterCm: Double): Boolean {
        return isFinite(lengthCm) && isFinite(widthCm) && isFinite(diameterCm)
    }

    /** 类别是否退化：成形为否，其余六类为是。 */
    fun isDegenerate(category: BlankCategory): Boolean {
        return category != BlankCategory.VALID
    }
}
