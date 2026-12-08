package io.legado.app.core.host.dianstep

/**
 * 墨色浓度五阶 · 数据层。
 * 边界与等值归属在本层写死：上闭下开，边界值归更高一阶；不做插值、不做四舍五入。
 */

/** 切阶错误码：NaN 与越界分开成码，便于测试逐分支断言。 */
enum class StepErrorCode {
    /** 校验通过。 */
    OK,
    /** 浓度是 NaN：比较恒 false，必须单独拦截。 */
    VALUE_NAN,
    /** 浓度落在 [0,1] 之外。 */
    VALUE_OUT_OF_RANGE
}

/** 阶界阈值常量：集中放本对象，调边界只改一处。 */
object StepThreshold {
    /** 焦阶下边界（含）。 */
    const val JIAO_LOW = 0.85
    /** 浓阶下边界（含）。 */
    const val NONG_LOW = 0.65
    /** 重阶下边界（含）。 */
    const val ZHONG_LOW = 0.45
    /** 淡阶下边界（含）。 */
    const val DAN_LOW = 0.25
    /** 浓度归一区间下限。 */
    const val MIN = 0.0
    /** 浓度归一区间上限。 */
    const val MAX = 1.0
    /** 极浓端下限（含）：≥此值判极浓侧。 */
    const val EXTREME_THICK_MIN = 0.95
    /** 极淡端上限（含）：≤此值判极淡侧。 */
    const val EXTREME_THIN_MAX = 0.05
}

/** 阶内位置：按阶内归一值分低 / 中 / 高三段。 */
enum class BandPosition {
    /** 阶内下段：位置 < 1/3。 */
    LOW,
    /** 阶内中段：位置 [1/3, 2/3)。 */
    MID,
    /** 阶内上段：位置 ≥ 2/3。 */
    HIGH
}

/**
 * 五阶墨色，由浓到淡：焦 → 浓 → 重 → 淡 → 清。
 * @param label 阶名（中文）。
 * @param ord 阶序号：清 0 … 焦 4，便于相邻阶距离比较。
 */
enum class InkGrade(val label: String, val ord: Int) {
    /** 焦：最浓，边界 ≥ 0.85。 */
    JIAO("焦", 4),
    /** 浓：[0.65, 0.85)。 */
    NONG("浓", 3),
    /** 重：[0.45, 0.65)。 */
    ZHONG("重", 2),
    /** 淡：[0.25, 0.45)。 */
    DAN("淡", 1),
    /** 清：[0.0, 0.25)。 */
    QING("清", 0);

    /** 本阶下边界（含）：落在边界上的浓度归本阶。 */
    fun bandLow(): Double = when (this) {
        JIAO -> StepThreshold.JIAO_LOW
        NONG -> StepThreshold.NONG_LOW
        ZHONG -> StepThreshold.ZHONG_LOW
        DAN -> StepThreshold.DAN_LOW
        QING -> StepThreshold.MIN
    }

    /** 本阶上边界（不含）：边界值归更高一阶。 */
    fun bandHigh(): Double = when (this) {
        JIAO -> StepThreshold.MAX
        NONG -> StepThreshold.JIAO_LOW
        ZHONG -> StepThreshold.NONG_LOW
        DAN -> StepThreshold.ZHONG_LOW
        QING -> StepThreshold.DAN_LOW
    }

    /** 本阶带宽：上边界减下边界；焦阶带宽 0.15，其余各 0.20。 */
    fun bandWidth(): Double = bandHigh() - bandLow()

    /** 是否比另一阶更浓；序号大者更浓。 */
    fun denserThan(other: InkGrade): Boolean = ord > other.ord

    /** 更浓一阶；焦阶已是最浓，返回 null。 */
    fun nextDenser(): InkGrade? = entries.firstOrNull { it.ord == ord + 1 }

    /** 更淡一阶；清阶已是最淡，返回 null。 */
    fun nextLighter(): InkGrade? = entries.firstOrNull { it.ord == ord - 1 }

    /** 阶带中点：下边界加半个带宽，供阶位条标记中心刻度。 */
    fun bandCenter(): Double = bandLow() + bandWidth() / 2.0

    /** 序号加阶名的串接表示：供日志与调试输出唯一定位一阶。 */
    fun ordinalName(): String = "$ord-$label"

    /** 与另一阶的序号差：绝对值，供阶位条标注跨阶距离。 */
    fun ordinalGap(other: InkGrade): Int = Math.abs(ord - other.ord)

    /** 是否还有更浓一阶；焦阶没有。 */
    fun hasDenser(): Boolean = nextDenser() != null

    /** 是否还有更淡一阶；清阶没有。 */
    fun hasLighter(): Boolean = nextLighter() != null

    companion object {
        /** 由浓到淡全阶列表，供阶位条等距铺设。 */
        fun ordered(): List<InkGrade> = entries.sortedByDescending { it.ord }

        /** 全部阶界值：四条内界加区间两端，供边界表绘制。 */
        fun boundaries(): List<Double> = listOf(
            StepThreshold.MIN,
            StepThreshold.DAN_LOW,
            StepThreshold.ZHONG_LOW,
            StepThreshold.NONG_LOW,
            StepThreshold.JIAO_LOW,
            StepThreshold.MAX
        )
    }
}

/** 浓度输入：归一化 [0,1]，1 最浓。 */
data class ConcentrationInput(val value: Double) {

    /** 校验：先拦 NaN 再拦区间，NaN 比较恒 false 不能先走区间判断。 */
    fun validate(): StepErrorCode {
        if (value.isNaN()) return StepErrorCode.VALUE_NAN
        if (value < StepThreshold.MIN || value > StepThreshold.MAX) return StepErrorCode.VALUE_OUT_OF_RANGE
        return StepErrorCode.OK
    }

    /** 是否落在四条阶界上；等值归属契约的可观测出口。 */
    fun isBoundary(): Boolean = when {
        value == StepThreshold.JIAO_LOW -> true
        value == StepThreshold.NONG_LOW -> true
        value == StepThreshold.ZHONG_LOW -> true
        value == StepThreshold.DAN_LOW -> true
        else -> false
    }

    /** 到给定边界的绝对距离；供界面标注距上 / 下阶多远。 */
    fun distanceTo(boundary: Double): Double = Math.abs(value - boundary)

    /** 钳到 [0,1] 的副本值：非法区间外由 Host 拒绝，本方法只做归一兜底。 */
    fun clampedValue(): Double = when {
        value.isNaN() -> 0.0
        value < StepThreshold.MIN -> StepThreshold.MIN
        value > StepThreshold.MAX -> StepThreshold.MAX
        else -> value
    }

    /** 是否极端浓淡：≥极浓端或≤极淡端，与采样环极端口径对齐。 */
    fun isExtreme(): Boolean = !value.isNaN() && (value >= StepThreshold.EXTREME_THICK_MIN || value <= StepThreshold.EXTREME_THIN_MAX)

    /** 是否极浓侧：≥极浓端。 */
    fun isExtremeThick(): Boolean = !value.isNaN() && value >= StepThreshold.EXTREME_THICK_MIN

    /** 是否极淡侧：≤极淡端。 */
    fun isExtremeThin(): Boolean = !value.isNaN() && value <= StepThreshold.EXTREME_THIN_MAX
}

/** 阶位趋势：相对上一帧变浓 / 持平 / 变淡，供界面画阶位走向。 */
enum class GradeTrend {
    /** 比上一帧更浓。 */
    DENSER,
    /** 与上一帧同阶。 */
    SAME,
    /** 比上一帧更淡。 */
    LIGHTER
}
