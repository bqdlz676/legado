package io.legado.app.core.host.staveleakblank

/** 兜底统计：各类命中次数、救回数量、正常数量、修复后平均口径与桶高。 */
data class BlankStats(
    val kindCounts: Map<BlankKind, Int>,
    val recoveredCount: Int,
    val normalCount: Int,
    val averageRecoveredTop: Double,
    val averageRecoveredHeight: Double,
    val recoveryRate: Double,
)

/**
 * 兜底统计器。
 * 为什么统计独立成类：Host 只负责识别与修复单条输入，Stats 负责汇总一批兜底记录，
 * 便于验收判断坏输入分布与救回比例；两职责分开后改修复规则不牵动汇总。
 */
class StaveLeakBlankStats {

    /**
     * 汇总一批兜底结果。
     * 空表各量回退 0.0，recoveryRate 记 0.0，不抛异常；
     * 平均修复值只累加非空表记录，避免空清单除零。
     */
    fun summarize(results: List<BlankResult>): BlankStats {
        val counts = mutableMapOf<BlankKind, Int>()
        for (kind in BlankKind.values()) {
            counts[kind] = 0
        }
        var recovered = 0
        var normal = 0
        var totalTop = 0.0
        var totalHeight = 0.0

        for (item in results) {
            counts[item.kind] = (counts[item.kind] ?: 0) + 1
            if (item.recovered) {
                recovered += 1
            } else {
                normal += 1
            }
            totalTop += item.recoveredTop
            totalHeight += item.recoveredHeight
        }

        val size = results.size.toDouble()
        return BlankStats(
            kindCounts = counts,
            recoveredCount = recovered,
            normalCount = normal,
            averageRecoveredTop = safeDivide(totalTop, size),
            averageRecoveredHeight = safeDivide(totalHeight, size),
            recoveryRate = safeDivide(recovered.toDouble(), size),
        )
    }

    /**
     * 检查一批结果是否全部有确定修复值：任一修复尺寸非有限即视为兜底不彻底。
     * 为什么单独提供：验收环节要确认没有漏网的 NaN 渗到下游，比逐条读字段省事。
     */
    fun allDeterministic(results: List<BlankResult>): Boolean {
        for (item in results) {
            if (item.recoveredTop.isNaN() || item.recoveredTop.isInfinite()) {
                return false
            }
            if (item.recoveredBottom.isNaN() || item.recoveredBottom.isInfinite()) {
                return false
            }
            if (item.recoveredHeight.isNaN() || item.recoveredHeight.isInfinite()) {
                return false
            }
            if (item.recoveredThickness.isNaN() || item.recoveredThickness.isInfinite()) {
                return false
            }
        }
        return true
    }

    /** 统计某一兜底形态在一批记录中的命中次数；未命中回退 0。 */
    fun countKind(results: List<BlankResult>, kind: BlankKind): Int {
        var count = 0
        for (item in results) {
            if (item.kind == kind) {
                count += 1
            }
        }
        return count
    }

    /**
     * 取批中最严重的兜底形态：按码值大者优先；全正常回退 NONE。
     * 为什么按码值排序：验收要先盯最极端的坏输入是否被救回，不必逐条翻看。
     */
    fun worstKind(results: List<BlankResult>): BlankKind {
        var worst = BlankKind.NONE
        for (item in results) {
            if (item.kind.code > worst.code) {
                worst = item.kind
            }
        }
        return worst
    }

    /** 生成一句兜底说明：正常给“直接采用”，兜底给种类与修复结论。 */
    fun describe(result: BlankResult): String {
        return if (result.recovered) {
            "${result.kind.label} → 已修复"
        } else {
            result.note
        }
    }

    /** 复核修复值是否都落在安全边界内：尺寸不超上限、不低于下限、板厚达标。 */
    fun repairedWithinBounds(result: BlankResult): Boolean {
        if (result.recoveredTop > BlankLimits.MAX_SIZE) return false
        if (result.recoveredBottom > BlankLimits.MAX_SIZE) return false
        if (result.recoveredHeight > BlankLimits.MAX_SIZE) return false
        if (result.recoveredTop < BlankLimits.MIN_SIZE) return false
        if (result.recoveredBottom < BlankLimits.MIN_SIZE) return false
        if (result.recoveredHeight < BlankLimits.MIN_SIZE) return false
        if (result.recoveredThickness < BlankLimits.MIN_THICKNESS) return false
        return true
    }

    /** 提供一份安全默认入参：作为空态占位与测试基准，字段全部取默认边界内值。 */
    fun defaultInput(): BlankInput {
        return BlankInput(
            topDiameter = BlankLimits.DEFAULT_DIAMETER,
            bottomDiameter = BlankLimits.DEFAULT_DIAMETER,
            height = BlankLimits.DEFAULT_HEIGHT,
            staveThickness = BlankLimits.DEFAULT_THICKNESS,
        )
    }

    /** 修复后口径是否仍为默认值：用于判断缺尺寸输入被兜底到什么程度。 */
    fun repairedTopIsDefault(result: BlankResult): Boolean {
        return result.recoveredTop == BlankLimits.DEFAULT_DIAMETER
    }

    /** 板厚与桶高之比：反映桶身厚薄搭配；非法修复值回退 0.0。 */
    fun thicknessHeightRatio(result: BlankResult): Double {
        if (result.recoveredHeight <= 0.0) {
            return 0.0
        }
        return result.recoveredThickness / result.recoveredHeight
    }

    /** 一批记录中救回的条数：与 summarize 的 recoveredCount 同源，供快速取用。 */
    fun countRecovered(results: List<BlankResult>): Int {
        var count = 0
        for (item in results) {
            if (item.recovered) {
                count += 1
            }
        }
        return count
    }

    /** 取批中最严重兜底形态的说明文案：全正常返回“无兜底”。 */
    fun worstNote(results: List<BlankResult>): String {
        val worst = worstKind(results)
        return if (worst == BlankKind.NONE) {
            "无兜底"
        } else {
            "最严重：${worst.label}"
        }
    }

    /** 修复后底径是否仍为默认值：与口径默认检查配套，便于核对双径兜底情况。 */
    fun repairedBottomIsDefault(result: BlankResult): Boolean {
        return result.recoveredBottom == BlankLimits.DEFAULT_DIAMETER
    }

    /** 安全除法：分母非正回退 0.0，统计环节禁止除零。 */
    private fun safeDivide(numerator: Double, denominator: Double): Double {
        if (denominator.isNaN() || denominator.isInfinite() || denominator <= 0.0) {
            return 0.0
        }
        return numerator / denominator
    }
}
