package io.legado.app.core.host.staveleakblank

/**
 * 六种兜底形态裁决器：识别坏输入并回一份修复后的确定对象。
 * 设计约束：任何分支都不返回 null、不抛异常；修复值一律夹到安全区间，
 * 调用方拿到的数值可直接进入下游计算。
 */
class StaveLeakBlankHost {

    /**
     * 兜底主入口。
     * 识别顺序：全 NaN → 空桶身 → 零板厚 → 负桶高 → 极巨 → 极微 → 正常。
     * 为什么按这个先后：全 NaN 必须最先判，否则后续零值、负值比较都会被 NaN 干扰；
     * 空桶身先于零板厚判，避免全零输入被板厚一条单独认领。
     */
    fun resolve(input: BlankInput): BlankResult {
        val kind = classify(input)

        val recoveredTop = repair(input.topDiameter, BlankLimits.DEFAULT_DIAMETER)
        val recoveredBottom = repair(input.bottomDiameter, BlankLimits.DEFAULT_DIAMETER)
        val recoveredHeight = repair(input.height, BlankLimits.DEFAULT_HEIGHT)
        val recoveredThickness = repairThickness(input.staveThickness)

        val recovered = kind != BlankKind.NONE
        val note = if (recovered) {
            "已按${kind.label}兜底修复到安全区间"
        } else {
            "参数正常，直接采用"
        }

        return BlankResult(
            kind = kind,
            recoveredTop = recoveredTop,
            recoveredBottom = recoveredBottom,
            recoveredHeight = recoveredHeight,
            recoveredThickness = recoveredThickness,
            recovered = recovered,
            note = note,
        )
    }

    /** 逐类识别兜底形态；命中首个匹配即返回，保证同一输入只有一个归类。 */
    private fun classify(input: BlankInput): BlankKind {
        if (allNaN(input)) {
            return BlankKind.ALL_NAN
        }
        if (input.topDiameter == 0.0 && input.bottomDiameter == 0.0 && input.height == 0.0) {
            return BlankKind.EMPTY_BODY
        }
        if (input.staveThickness == 0.0) {
            return BlankKind.ZERO_THICKNESS
        }
        if (input.height < 0.0) {
            return BlankKind.NEGATIVE_HEIGHT
        }
        if (isOverSize(input.topDiameter) || isOverSize(input.bottomDiameter) ||
            isOverSize(input.height) || isOverSize(input.staveThickness)
        ) {
            return BlankKind.OVER_SIZE
        }
        if (isUnderSize(input.topDiameter) || isUnderSize(input.bottomDiameter) ||
            isUnderSize(input.height) || isUnderThickness(input.staveThickness)
        ) {
            return BlankKind.UNDER_SIZE
        }
        return BlankKind.NONE
    }

    /** 四个数值全部为 NaN 才算全 NaN；无穷不算 NaN，另归极巨/极微处理。 */
    private fun allNaN(input: BlankInput): Boolean {
        return input.topDiameter.isNaN() && input.bottomDiameter.isNaN() &&
            input.height.isNaN() && input.staveThickness.isNaN()
    }

    /** 极巨判定：有限且超过上限；NaN 与无穷在此不认领，避免重复归类。 */
    private fun isOverSize(value: Double): Boolean {
        return !value.isNaN() && !value.isInfinite() && value > BlankLimits.MAX_SIZE
    }

    /** 极微判定：有限的正值但低于下限；零值与负值由前置类别认领。 */
    private fun isUnderSize(value: Double): Boolean {
        return !value.isNaN() && !value.isInfinite() && value > 0.0 && value < BlankLimits.MIN_SIZE
    }

    /** 板厚极薄判定：有限的正值但低于最小板厚；零值与负值由前置类别认领。 */
    private fun isUnderThickness(value: Double): Boolean {
        return !value.isNaN() && !value.isInfinite() && value > 0.0 && value < BlankLimits.MIN_THICKNESS
    }

    /**
     * 尺寸修复：NaN 回默认值；负值夹到下限；超上限夹到上限；其余保留。
     * 为什么显式分支而不是直接 clamp：NaN 经 clamp 仍为 NaN，必须先单独替换。
     */
    private fun repair(value: Double, defaultValue: Double): Double {
        if (value.isNaN() || value.isInfinite()) {
            return defaultValue
        }
        if (value < BlankLimits.MIN_SIZE) {
            return BlankLimits.MIN_SIZE
        }
        if (value > BlankLimits.MAX_SIZE) {
            return BlankLimits.MAX_SIZE
        }
        return value
    }

    /** 板厚修复：零与负值夹到最小板厚，超厚夹到上限，NaN 回默认板厚。 */
    private fun repairThickness(thickness: Double): Double {
        if (thickness.isNaN() || thickness.isInfinite()) {
            return BlankLimits.DEFAULT_THICKNESS
        }
        if (thickness < BlankLimits.MIN_THICKNESS) {
            return BlankLimits.MIN_THICKNESS
        }
        if (thickness > BlankLimits.MAX_SIZE) {
            return BlankLimits.MAX_SIZE
        }
        return thickness
    }
}
