package io.legado.app.core.host.axlestep

/**
 * 载重阶枚举：轻 / 常 / 重 / 大 / 超，外加一支非法阶。
 * 为什么留 ILLEGAL 而不是返回 null：空态与坏输入也要落到确定档位，渲染层无需判空。
 */
enum class StepLevel(
    val rank: Int,
    val label: String
) {
    LIGHT(1, "轻"),
    NORMAL(2, "常"),
    HEAVY(3, "重"),
    LARGE(4, "大"),
    OVER(5, "超"),
    ILLEGAL(0, "非法")
}

/** 载重输入注记：load 单位为吨，双精度纯数值；入参只承载数值，校验与落阶口径统一归 Host。 */
data class AxleStepInput(val load: Double)

/**
 * 阶边界描述：下界闭、上界开。
 * 恰在边界值归属写死：1.0 / 3.0 / 8.0 / 15.0 这些分界点归入更高一阶，
 * 即左闭右开 [lower, upper)；OVER 阶上界为无穷。
 */
data class StepBoundary(
    val level: StepLevel,
    val lower: Double,
    val upper: Double,
    val label: String
) {

    /** 区间可读式：OVER 阶上界写作 ∞，其余写作开括号。 */
    fun intervalText(): String {
        if (level == StepLevel.OVER) {
            return "[$lower, ∞)"
        }
        return "[$lower, $upper)"
    }

    /** 判定给定值是否落在本阶区间内；NaN 与负值不在任何合法阶内。 */
    fun contains(load: Double): Boolean {
        if (!load.isFinite()) return false
        if (load < lower) return false
        return if (level == StepLevel.OVER) true else load < upper
    }

    /** 阶宽：OVER 阶无上界，宽度记为无穷；其余阶为上界减下界。 */
    fun span(): Double {
        if (level == StepLevel.OVER) return Double.POSITIVE_INFINITY
        return upper - lower
    }

    /** 阶中点：OVER 阶取下界作代表点；中点用于注记刻度定位。 */
    fun midpoint(): Double {
        if (level == StepLevel.OVER) return lower
        return (lower + upper) / 2.0
    }

    /** 是否为最末阶：超阶之后不再升阶，调度上需单独标记封顶。 */
    fun isTopLevel(): Boolean {
        return level == StepLevel.OVER
    }

    /** 是否为最初阶：轻阶之前不再降阶，零与小载重都落在这里。 */
    fun isBottomLevel(): Boolean {
        return level == StepLevel.LIGHT
    }
}

/**
 * 各阶调度注记：只作文字提示，不参与数值判定。
 * 注记按从重到轻的保守倾向书写：越重的阶限速越严、限轴数越多。
 */
object StepAdvice {
    fun forLevel(level: StepLevel): String {
        return when (level) {
            StepLevel.LIGHT -> "轻载：可按常规车速通行，轴系余量充足。"
            StepLevel.NORMAL -> "常载：按常规线路调度，注意弯道减速。"
            StepLevel.HEAVY -> "重载：避让陡坡与软基路段，弯道提前减速。"
            StepLevel.LARGE -> "大载：限速通行，优先选平直加固线路。"
            StepLevel.OVER -> "超载：须专项勘验，按超限运输方案护送。"
            StepLevel.ILLEGAL -> "非法：载重缺数或越界，先补全参数再调度。"
        }
    }
}

/**
 * 各阶限速与限轴政策：数值只作注记参考，不接管控信号。
 * 为什么单列政策对象：注记文案与限值分开，改限速不必动文案，反之亦然。
 */
object StepPolicy {

    /** 建议车速上限（公里每小时）：阶越重限速越低；非法阶回退零速。 */
    fun speedLimit(level: StepLevel): Double {
        return when (level) {
            StepLevel.LIGHT -> 60.0
            StepLevel.NORMAL -> 50.0
            StepLevel.HEAVY -> 40.0
            StepLevel.LARGE -> 30.0
            StepLevel.OVER -> 15.0
            StepLevel.ILLEGAL -> 0.0
        }
    }

    /** 允许轴数上限：重载车型才允许多轴；轻载两轴即可，非法阶记一轴兜底。 */
    fun axleLimit(level: StepLevel): Int {
        return when (level) {
            StepLevel.LIGHT -> 2
            StepLevel.NORMAL -> 2
            StepLevel.HEAVY -> 3
            StepLevel.LARGE -> 4
            StepLevel.OVER -> 6
            StepLevel.ILLEGAL -> 1
        }
    }

    /** 政策是否偏保守：超阶与大阶属保守管控档，供调度提示取用。 */
    fun isConservative(level: StepLevel): Boolean {
        return level == StepLevel.LARGE || level == StepLevel.OVER
    }
}

/** 非法入参码：与轮制族一致走码值返回，不抛异常。 */
enum class StepErrorCode {
    OK,
    E_NAN,
    E_INFINITE,
    E_NEGATIVE
}
