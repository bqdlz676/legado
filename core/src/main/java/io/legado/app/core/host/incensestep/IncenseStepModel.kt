package io.legado.app.core.host.incensestep

/**
 * 燃时阶判定的错误码。
 * 为什么按 NaN 与非正分开：NaN 表示输入根本没填数，非正数表示填了但不成立，
 * 两类问题在上层补救路径不同，分开计数才好定位。
 */
enum class IncenseStepError {
    OK,
    ERR_DURATION_NAN,       // 时长为 NaN，无法参与区间比较
    ERR_DURATION_ILLEGAL    // 时长为无穷、零或负数，不构成一次燃时
}

/**
 * 五阶燃时：半刻、一刻、一炷、半时、一辰。
 * 区间约定写死：左闭右开 [lowBound, highBound)，边界值归上一阶的下一档；
 * 例如 450 秒整归一刻，900 秒整归一炷，判定口径不随调用方偏好漂移。
 */
enum class IncenseStep(
    val order: Int,
    val label: String,
    val lowBound: Double,
    val highBound: Double
) {
    BANKE(1, "半刻", 0.0, 450.0),
    YIKE(2, "一刻", 450.0, 900.0),
    YIZHU(3, "一炷", 900.0, 1800.0),
    BANSHI(4, "半时", 1800.0, 3600.0),
    YICHEN(5, "一辰", 3600.0, Double.POSITIVE_INFINITY);

    /** 该阶是否覆盖给定时长；最后一阶无上界，直接兜底。 */
    fun covers(duration: Double): Boolean =
        duration >= lowBound && duration < highBound

    /** 是否为最高阶；最高阶没有下一档可过渡。 */
    fun isLast(): Boolean = highBound.isInfinite()

    /** 下一档阶位；最高阶返回 null，调用方按末档处理。 */
    fun nextStep(): IncenseStep? = values().firstOrNull { it.order == order + 1 }
}

/**
 * 落阶结果。
 * step 在错误分支为 null，order 取 0；marginToNext 为距本阶上界的余量（秒），
 * marginToNextMinutes 为同余量的分钟口径；isLast 标记是否末档；
 * 对象本身恒为非空，调用方无需判空再解引用。
 */
data class IncenseStepOutcome(
    val durationSeconds: Double,
    val step: IncenseStep?,
    val order: Int,
    val label: String,
    val nextLabel: String,
    val isLast: Boolean,
    val lowBound: Double,
    val highBound: Double,
    val errorCode: IncenseStepError,
    val marginToNext: Double,
    val marginToNextMinutes: Double
)

/** 阶位边界表：把五阶上下界集中陈列，供展示与复核，判定仍走 enum 区间。 */
internal object IncenseStepTable {

    /** 按阶序返回全部阶位，顺序即燃时由短到长。 */
    fun all(): List<IncenseStep> = IncenseStep.values().toList()

    /** 总阶数；固定为五，外部展示进度时以此为分母。 */
    fun count(): Int = IncenseStep.values().size

    /** 各阶上界（秒），末档上界记无穷，由展示层翻译为“及以上”。 */
    fun upperBounds(): List<Double> = all().map { it.highBound }

    /** 各阶下界（秒），首档下界为 0。 */
    fun lowerBounds(): List<Double> = all().map { it.lowBound }

    /**
     * 各阶区间的文字说明：左闭右开口径写进文案，避免展示层自行猜边界归属。
     * 末档无上界，文案写“及以上”。
     */
    fun describeRange(step: IncenseStep): String {
        val low = step.lowBound.toLong()
        if (step.isLast()) return "${step.label}：${low} 秒及以上"
        val high = step.highBound.toLong()
        return "${step.label}：[${low}, ${high}) 秒"
    }

    /** 按阶序返回全部区间文案，供刻度图例一次性渲染。 */
    fun rangeDescriptions(): List<String> = all().map { describeRange(it) }

    /** 按阶序号反查阶位；越序返回 null，调用方按未定阶处理。 */
    fun byOrder(order: Int): IncenseStep? = all().firstOrNull { it.order == order }
}

/** 判定辅助：把纯区间匹配与单位换算集中在此，Host 只做校验与统计。 */
internal object IncenseStepMath {

    /**
     * 按阶序找到首个覆盖时长的阶。
     * 为什么按序遍历：五阶区间首尾相接且左闭右开，顺序匹配一次即可确定归属，
     * 不需要查表或二分，阶数固定为五，遍历成本可忽略。
     */
    fun match(duration: Double): IncenseStep? {
        return IncenseStep.values().firstOrNull { it.covers(duration) }
    }

    /** 距上阶边界的余量；最后一阶无上界，余量记 0。 */
    fun margin(step: IncenseStep, duration: Double): Double {
        if (step.isLast()) return 0.0
        return step.highBound - duration
    }

    /** 秒换算为分钟；余量为负或零都归 0，避免展示出倒计时刻度。 */
    fun toMinutes(seconds: Double): Double {
        if (!seconds.isFinite() || seconds <= 0.0) return 0.0
        return seconds / 60.0
    }

    /** 错误码翻译成可读说明；OK 返回空串。 */
    fun describe(code: IncenseStepError): String = when (code) {
        IncenseStepError.OK -> ""
        IncenseStepError.ERR_DURATION_NAN -> "燃时为 NaN，无法参与区间比较"
        IncenseStepError.ERR_DURATION_ILLEGAL -> "燃时为无穷、零或负数，不构成一次燃时"
    }

    /**
     * 秒数格式化为“分:秒”展示串。
     * 适用条件：只用于展示落阶余量，不回写判定；非法时长回退为 0:00。
     */
    fun formatClock(seconds: Double): String {
        if (!seconds.isFinite() || seconds < 0.0) return "0:00"
        val totalSeconds = seconds.toLong()
        val minutes = totalSeconds / 60
        val remainder = totalSeconds % 60
        return "%d:%02d".format(minutes, remainder)
    }

    /** 判定时长是否可进区间匹配：有限且为正；其余情形交错误码分支。 */
    fun isMatchable(duration: Double): Boolean =
        duration.isFinite() && duration > 0.0
}
