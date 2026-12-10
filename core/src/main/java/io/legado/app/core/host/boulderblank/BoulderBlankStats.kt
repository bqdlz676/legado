package io.legado.app.core.host.boulderblank

/**
 * boulderblank 只读快照：Host 分类完成后对外暴露的不可变结果。
 * 字段全部 val；与报告同构，便于上层只读订阅，不能回写 Host 状态。
 */
data class BoulderBlankStats(
    val kind: BlankKind,
    val cellCount: Int,
    val validCount: Int,
    val nanCount: Int,
    val minM: Double,
    val maxM: Double,
    val spreadM: Double,
    val meanM: Double,
    val nanRatio: Double,
    val flatnessRatio: Double,
    val meanSlope: Double,
    val slopePairCount: Int,
    val highThresholdM: Double,
    val lowSlopeThreshold: Double,
    val reasonCode: String,
    val note: String
) {
    /** 退化类别标记：真表示上层应走空态/兜底渲染分支。 */
    val isDegenerate: Boolean
        get() = kind != BlankKind.NORMAL

    /** 极值区间是否非负；防护缺测污染导致 min 大于 max 的反向区间。 */
    val rangeConsistent: Boolean
        get() = maxM >= minM

    /** 单元守恒：有效点与缺测点之和等于总单元数；空表两边皆零。 */
    val cellCountConsistent: Boolean
        get() = validCount + nanCount == cellCount

    /** 离散度是否非负；防护减法顺序写反产生负 spread。 */
    val spreadNonNegative: Boolean
        get() = spreadM >= 0.0

    /** 坡度样本对数是否非负；无邻对时为零。 */
    val slopePairsNonNegative: Boolean
        get() = slopePairCount >= 0

    /** 缺测比例是否落在 [0,1]；防护分母为零或统计越界。 */
    val nanRatioInRange: Boolean
        get() = nanRatio in 0.0..1.001

    /** 平坦度是否落在 [0,1]；全平为 1，起伏越大越趋近 0。 */
    val flatnessInRange: Boolean
        get() = flatnessRatio in 0.0..1.001

    /** 均值是否有限；空态默认零，不允许出现 NaN 或无穷。 */
    val meanFinite: Boolean
        get() = meanM.isFinite()

    /** 类别中文标签，供空态界面直接展示。 */
    val kindLabel: String
        get() = kind.label

    /** 距极高阈值的余量（米）；负值表示已越界，供上层判断逼近程度。 */
    val highHeadroom: Double
        get() = highThresholdM - maxM

    /** 距极缓阈值的余量；负值表示已低于极缓线，供上层判断逼近程度。 */
    val lowSlopeHeadroom: Double
        get() = lowSlopeThreshold - meanSlope

    /** 是否存在有效采样点；空表与全缺测时为假。 */
    val hasValidCells: Boolean
        get() = validCount > 0
}
