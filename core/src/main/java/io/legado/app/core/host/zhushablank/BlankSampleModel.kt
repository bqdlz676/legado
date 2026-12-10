package io.legado.app.core.host.zhushablank

/**
 * 空样本兜底 · 数据层。
 * 把六种病态输入统一归类，Host 按类别给固定回退值；任何路径都返回确定对象，不许 null、不许崩。
 */

/** 病态类别：六种边界 + 正常。 */
enum class BlankKind {
    /** 空样本：采样列表为空。 */
    EMPTY,
    /** 单滴：只有一个采样点，内外环无法分开。 */
    SINGLE_DROP,
    /** 半径 0：墨滴缩成一点，外晕不成立。 */
    ZERO_RADIUS,
    /** 采样全 NaN：有效样本数为 0。 */
    ALL_NAN,
    /** 极浓：浓度 ≥ 0.95，需要封顶防溢出。 */
    SUPER_THICK,
    /** 极淡：浓度 ≤ 0.05，需要托底防归零误判。 */
    SUPER_THIN,
    /** 正常样本：不触发任何兜底分支。 */
    NORMAL,
    /** 未识别类别：防御性兜底，正常数据流不应到达。 */
    UNKNOWN_KIND;

    /** 该类别是否还需要读取样本数据；空与全 NaN 不再读样本。 */
    fun needsSampleData(): Boolean = when (this) {
        EMPTY, ALL_NAN -> false
        else -> true
    }

    /** 类别中文名：与快照 message 口径一致，供界面直接展示。 */
    fun label(): String = when (this) {
        EMPTY -> "空样本"
        SINGLE_DROP -> "单滴"
        ZERO_RADIUS -> "半径 0"
        ALL_NAN -> "采样全 NaN"
        SUPER_THICK -> "极浓"
        SUPER_THIN -> "极淡"
        NORMAL -> "正常"
        UNKNOWN_KIND -> "未知类别"
    }
}

/** 兜底错误码：分类本身不抛异常，保留成码供快照标注。 */
enum class BlankErrorCode {
    /** 分类完成，无致命错误。 */
    OK,
    /** 类别无法识别（防御性分支，正常数据流不应到达）。 */
    UNKNOWN_KIND
}

/** 极端浓淡阈值常量：集中放本对象，调阈值只改一处。 */
object BlankThreshold {
    /** 极浓下限（含）。 */
    const val THICK = 0.95
    /** 极淡上限（含）。 */
    const val THIN = 0.05
    /** 几何合法半径下限。 */
    const val MIN_RADIUS = 0.0
}

/**
 * 兜底输入：把采样环与浓度字段打包，Host 分类后归一。
 * @param radius 墨滴半径。
 * @param opacity 不透明度 [0,1]。
 * @param concentration 当前浓度 [0,1]。
 * @param samples 环带采样，允许空、允许混 NaN。
 */
data class BlankInput(
    val radius: Double,
    val opacity: Double,
    val concentration: Double,
    val samples: List<Double>
) {

    /**
     * 分类优先级：空样本 → 全 NaN → 半径 0 → 单滴 → 极浓 → 极淡 → 正常。
     * 为什么按这个顺序：先判“有没有样本”，再判“几何是否成立”，最后判浓淡极端；
     * 互斥情形先判先得，避免一条输入同时落两个类别导致快照口径摇摆。
     */
    fun classify(): BlankKind {
        if (samples.isEmpty()) return BlankKind.EMPTY
        if (samples.all { it.isNaN() }) return BlankKind.ALL_NAN
        if (radius == BlankThreshold.MIN_RADIUS) return BlankKind.ZERO_RADIUS
        if (samples.size == 1) return BlankKind.SINGLE_DROP
        if (!concentration.isNaN() && concentration >= BlankThreshold.THICK) return BlankKind.SUPER_THICK
        if (!concentration.isNaN() && concentration <= BlankThreshold.THIN) return BlankKind.SUPER_THIN
        return BlankKind.NORMAL
    }

    /** 有效样本数：剔除 NaN 后的个数。 */
    fun validSampleCount(): Int = samples.count { !it.isNaN() }

    /** 首个有效样本；没有时返回 null，由 Host 按回退值兜底。 */
    fun firstValid(): Double? = samples.firstOrNull { !it.isNaN() }

    /** 样本覆盖率：有效样本数 / 样本总数；空列表记 0，避免除零。 */
    fun sampleCoverage(): Double {
        if (samples.isEmpty()) return 0.0
        return validSampleCount().toDouble() / samples.size
    }

    /** 几何是否合法：半径非负且非 NaN；非法几何走兜底分支。 */
    fun geometryValid(): Boolean = !radius.isNaN() && radius >= BlankThreshold.MIN_RADIUS

    /** 是否极浓（独立判定，供 Host 封顶前复核）。 */
    fun isExtremeThick(): Boolean = !concentration.isNaN() && concentration >= BlankThreshold.THICK

    /** 是否极淡（独立判定，供 Host 托底前复核）。 */
    fun isExtremeThin(): Boolean = !concentration.isNaN() && concentration <= BlankThreshold.THIN
}
