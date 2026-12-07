package io.legado.app.core.host.brewvatblank

/**
 * 兜底 Host：把六种残缺 / 越界输入修复成确定标本。
 * 为什么先归类再修复：来源决定注记文案与错误码，修复只负责把数值拉回区间；
 * 两步分开便于测试分别断言“归对类”和“修对值”。
 * 适用条件：三件径高量均为 Double；任何情况下都返回对象，不抛异常、不返回 null。
 */
class BrewvatBlankHost {

    /**
     * 入口：接收原始三件径高量，返回兜底标本。
     * 判定顺序写死：全 NaN → 局部非有限 → 超上限 → 全零 → 负腹径 → 零口径 → 其余越微 → 正常。
     * 顺序固定是为了同一输入在重复调用时归类一致（幂等）。
     */
    fun safeguard(heightCm: Double, mouthDiameterCm: Double, bellyDiameterCm: Double): BrewvatBlankFallback {
        val source = classify(heightCm, mouthDiameterCm, bellyDiameterCm)
        val repairedHeight = repair(heightCm, BrewvatBlankFallback.HEIGHT_MAX, BrewvatBlankFallback.DEFAULT_HEIGHT)
        val repairedMouth = repair(mouthDiameterCm, BrewvatBlankFallback.MOUTH_MAX, BrewvatBlankFallback.DEFAULT_MOUTH)
        val repairedBelly = repair(bellyDiameterCm, BrewvatBlankFallback.BELLY_MAX, BrewvatBlankFallback.DEFAULT_BELLY)
        val repaired = source != BrewvatBlankSource.NORMAL
        return BrewvatBlankFallback(
            heightCm = repairedHeight,
            mouthDiameterCm = repairedMouth,
            bellyDiameterCm = repairedBelly,
            source = source,
            repaired = repaired,
            errorCode = errorCodeOf(source),
            note = noteOf(source)
        )
    }

    /** 归类：按固定顺序命中第一个来源；正常输入返回 [BrewvatBlankSource.NORMAL]。 */
    private fun classify(
        heightCm: Double,
        mouthDiameterCm: Double,
        bellyDiameterCm: Double
    ): BrewvatBlankSource {
        val allNan = !heightCm.isFinite() && !mouthDiameterCm.isFinite() && !bellyDiameterCm.isFinite()
        if (allNan) return BrewvatBlankSource.ALL_NAN

        val partialNan = !heightCm.isFinite() || !mouthDiameterCm.isFinite() || !bellyDiameterCm.isFinite()
        if (partialNan) return BrewvatBlankSource.EXTREME_LOW

        if (heightCm > BrewvatBlankFallback.HEIGHT_MAX ||
            mouthDiameterCm > BrewvatBlankFallback.MOUTH_MAX ||
            bellyDiameterCm > BrewvatBlankFallback.BELLY_MAX
        ) return BrewvatBlankSource.EXTREME_HIGH

        if (heightCm == 0.0 && mouthDiameterCm == 0.0 && bellyDiameterCm == 0.0) return BrewvatBlankSource.EMPTY

        if (bellyDiameterCm < 0.0) return BrewvatBlankSource.NEG_BELLY

        if (mouthDiameterCm == 0.0) return BrewvatBlankSource.ZERO_MOUTH

        if (heightCm < 0.0 || mouthDiameterCm < 0.0 || bellyDiameterCm < 0.0) return BrewvatBlankSource.EXTREME_LOW

        return BrewvatBlankSource.NORMAL
    }

    /**
     * 单值修复：非有限回落默认值；超上限压到上限；小于等于零回落默认值；其余原样保留。
     * 为什么负值也回默认而不是压到 0：零口径本身是一类残缺，修复值不能再落回残缺。
     */
    private fun repair(value: Double, max: Double, default: Double): Double {
        if (!value.isFinite()) return default
        if (value > max) return max
        if (value <= 0.0) return default
        return value
    }

    /** 修复去向判定：与 [repair] 同口径，单独列出供字段审计标注回落还是压限。 */
    private fun repairDest(value: Double, max: Double, default: Double): BrewvatRepairDest {
        if (!value.isFinite()) return BrewvatRepairDest.DEFAULT
        if (value > max) return BrewvatRepairDest.CLAMP_MAX
        if (value <= 0.0) return BrewvatRepairDest.DEFAULT
        return BrewvatRepairDest.KEPT
    }

    /** 单字段修复记录：原值、修复值、是否改动一并留存，改动判定按去向是否 KEPT。 */
    fun repairField(
        label: String,
        original: Double,
        max: Double,
        default: Double
    ): BrewvatRepairField {
        val repaired = repair(original, max, default)
        val dest = repairDest(original, max, default)
        return BrewvatRepairField(
            label = label,
            original = original,
            repaired = repaired,
            changed = dest != BrewvatRepairDest.KEPT
        )
    }

    /** 带逐项字段记录的修复报告；与 [safeguard] 同归类同修复，仅多留字段明细。 */
    fun safeguardReport(
        heightCm: Double,
        mouthDiameterCm: Double,
        bellyDiameterCm: Double
    ): BrewvatBlankReport {
        val fallback = safeguard(heightCm, mouthDiameterCm, bellyDiameterCm)
        val heightField = repairField("器高", heightCm, BrewvatBlankFallback.HEIGHT_MAX, BrewvatBlankFallback.DEFAULT_HEIGHT)
        val mouthField = repairField("口径", mouthDiameterCm, BrewvatBlankFallback.MOUTH_MAX, BrewvatBlankFallback.DEFAULT_MOUTH)
        val bellyField = repairField("腹径", bellyDiameterCm, BrewvatBlankFallback.BELLY_MAX, BrewvatBlankFallback.DEFAULT_BELLY)
        return BrewvatBlankReport(
            fallback = fallback,
            heightField = heightField,
            mouthField = mouthField,
            bellyField = bellyField
        )
    }

    /** 报告中被改动的字段数：0 表示三件量原样保留。 */
    fun changedFieldCount(report: BrewvatBlankReport): Int {
        var count = 0
        if (report.heightField.changed) count += 1
        if (report.mouthField.changed) count += 1
        if (report.bellyField.changed) count += 1
        return count
    }

    /** 批量兜底：逐条委托 [safeguard]，保持入参顺序；空列表返回空列表。 */
    fun safeguardAll(rows: List<Triple<Double, Double, Double>>): List<BrewvatBlankFallback> {
        return rows.map { (height, mouth, belly) -> safeguard(height, mouth, belly) }
    }

    /** 来源到错误码的一一映射；新增来源时在此补一行，避免码源错位。 */
    private fun errorCodeOf(source: BrewvatBlankSource): BrewvatBlankErrorCode = when (source) {
        BrewvatBlankSource.NORMAL -> BrewvatBlankErrorCode.OK
        BrewvatBlankSource.EMPTY -> BrewvatBlankErrorCode.EMPTY_INPUT
        BrewvatBlankSource.ZERO_MOUTH -> BrewvatBlankErrorCode.ZERO_MOUTH
        BrewvatBlankSource.NEG_BELLY -> BrewvatBlankErrorCode.NEGATIVE_BELLY
        BrewvatBlankSource.ALL_NAN -> BrewvatBlankErrorCode.ALL_NAN
        BrewvatBlankSource.EXTREME_HIGH -> BrewvatBlankErrorCode.OVER_LIMIT
        BrewvatBlankSource.EXTREME_LOW -> BrewvatBlankErrorCode.UNDER_LIMIT
    }

    /** 来源到人可读注记；文案固定，便于注记表对照。 */
    private fun noteOf(source: BrewvatBlankSource): String = when (source) {
        BrewvatBlankSource.NORMAL -> "器物量纲完整，未触发兜底"
        BrewvatBlankSource.EMPTY -> "空酒器，三件量全零，按默认盏型修复"
        BrewvatBlankSource.ZERO_MOUTH -> "口径为零，按默认口径修复"
        BrewvatBlankSource.NEG_BELLY -> "腹径为负，按默认腹径修复"
        BrewvatBlankSource.ALL_NAN -> "三件量均为 NaN，全部按默认盏型修复"
        BrewvatBlankSource.EXTREME_HIGH -> "任一量超上限，压回上限修复"
        BrewvatBlankSource.EXTREME_LOW -> "任一量低于下限或含局部非有限数，按默认值修复"
    }
}
