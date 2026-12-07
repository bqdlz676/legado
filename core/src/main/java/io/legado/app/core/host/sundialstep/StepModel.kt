package io.legado.app.core.host.sundialstep

/**
 * 辰刻分阶模型：把一个更周期切成一更至五更共五阶，只做授时器物注记。
 * 时间单位为抽象周期内的相对量，不接系统时钟，不做真实农历换算。
 */

/** 五阶辰刻；index 与区间序号一致，便于边界表按下标取值。 */
enum class StepRank(
    /** 更次中文名，用于注记出档。 */
    val label: String,

    /** 阶序号，0 起算，对应一更到五更。 */
    val index: Int
) {
    FIRST("一更", 0),
    SECOND("二更", 1),
    THIRD("三更", 2),
    FOURTH("四更", 3),
    FIFTH("五更", 4);

    companion object {
        /** 按下标取回阶次；越界回退 FIRST，避免外部查表抛异常。 */
        fun byIndex(index: Int): StepRank = StepRank.entries.firstOrNull { it.index == index } ?: FIRST
    }
}

/** 分阶校验错误码；越界与非法边界一律返回码，不抛异常。 */
enum class StepCode {
    /** 落阶成立。 */
    OK,

    /** 周期长度非法：周期须为正有限值，否则边界比例无从定义。 */
    ERR_CYCLE,

    /** 边界表非法：四道边界须严格递增且落在周期内部。 */
    ERR_BOUNDARIES,

    /** 时刻非有限：NaN/无穷不参与比较。 */
    ERR_MOMENT_NON_FINITE,

    /** 时刻越界：相对时刻须落在 [0, cycle) 半开区间内。 */
    ERR_MOMENT_OOR
}

/** 四道更分边界：b1..b4 把周期切成五段，单位与周期一致。 */
data class StepBoundaries(
    val b1: Double,
    val b2: Double,
    val b3: Double,
    val b4: Double
) {

    /** 按下标取边界值：0 起为 b1；越界回退 b4。 */
    fun at(index: Int): Double = when (index) {
        0 -> b1
        1 -> b2
        2 -> b3
        3 -> b4
        else -> b4
    }
}

/** 单次落阶结果；失败时阶次回退 FIRST，上下界给零值，对象结构保持完整。 */
data class StepResult(
    val code: StepCode,
    val rank: StepRank,
    val index: Int,
    val lowerBound: Double,
    val upperBound: Double,
    /** 是否恰好压在边界上；用于统计边界归属命中次数。 */
    val onBoundary: Boolean,
    val cycle: Double
)

/** 分阶输入：相对时刻 moment 与周期 cycle。 */
data class StepInput(
    val moment: Double,
    val cycle: Double
)

/** 边界表校验结论：合法标记与不合法原因入档，便于注记回查是哪一道边界出问题。 */
data class StepBoundaryCheck(
    val valid: Boolean,
    val message: String
)

/** 边界归属口径登记：写死归高阶（等于边界即进入后一更）。 */
object StepOwnership {
    /** 归属方向：HIGH 表示压边界值归入后一阶。 */
    const val DIRECTION: String = "HIGH"

    /** 归属理由入档：更鼓敲过界即入新更，读数达到边界按后一更记，避免同一时刻两更并存。 */
    const val REASON: String = "时刻达到更线即视为已交更，边界值归入高阶（后一更）"
}

/** 分阶常量与判定工具。 */
object StepGuard {

    /** 周期合法：正有限值。 */
    fun validCycle(cycle: Double): Boolean = cycle.isFinite() && cycle > 0.0

    /** 时刻合法：有限且落在半开区间 [0, cycle)。 */
    fun validMoment(moment: Double, cycle: Double): Boolean =
        moment.isFinite() && moment >= 0.0 && moment < cycle

    /** 边界表合法：四道严格递增，且首道大于 0、末道小于周期。 */
    fun validBoundaries(b: StepBoundaries, cycle: Double): Boolean {
        if (!listOf(b.b1, b.b2, b.b3, b.b4).all { it.isFinite() }) return false
        if (b.b1 <= 0.0 || b.b4 >= cycle) return false
        return b.b1 < b.b2 && b.b2 < b.b3 && b.b3 < b.b4
    }

    /** 按五等分生成默认边界；周期已由上层保证为正有限值。 */
    fun equalBoundaries(cycle: Double): StepBoundaries {
        val unit = cycle / 5.0
        return StepBoundaries(unit * 1.0, unit * 2.0, unit * 3.0, unit * 4.0)
    }

    /** 边界表逐项排查并给出原因；适用于上游需要把非法边界展示给用户的场景。 */
    fun check(b: StepBoundaries, cycle: Double): StepBoundaryCheck {
        if (!validCycle(cycle)) {
            return StepBoundaryCheck(false, "周期非法，边界比例无从定义")
        }
        val values = listOf(b.b1, b.b2, b.b3, b.b4)
        if (values.any { !it.isFinite() }) {
            return StepBoundaryCheck(false, "边界含 NaN 或无穷值")
        }
        if (b.b1 <= 0.0 || b.b4 >= cycle) {
            return StepBoundaryCheck(false, "首道边界须大于 0，末道边界须小于周期")
        }
        if (!(b.b1 < b.b2 && b.b2 < b.b3 && b.b3 < b.b4)) {
            return StepBoundaryCheck(false, "四道边界未严格递增")
        }
        return StepBoundaryCheck(true, "边界表合法")
    }
}
