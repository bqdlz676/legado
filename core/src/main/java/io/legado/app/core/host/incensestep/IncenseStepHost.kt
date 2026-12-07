package io.legado.app.core.host.incensestep

/**
 * 燃时阶宿主：把一次燃时时长（秒）切进五阶之一，给出阶边界与落阶判定。
 * 校验先于匹配：NaN、无穷、零、负数直接回错误码，不进入区间比较。
 */
class IncenseStepHost {

    private var stats = IncenseStepStats()

    /**
     * 判定燃时所属阶。
     * 入参 durationSeconds 为燃时秒数；返回值恒为非空对象，错误分支阶位留空、序号记 0。
     */
    fun classify(durationSeconds: Double): IncenseStepOutcome {
        val code = when {
            durationSeconds.isNaN() -> IncenseStepError.ERR_DURATION_NAN
            !durationSeconds.isFinite() -> IncenseStepError.ERR_DURATION_ILLEGAL
            durationSeconds <= 0.0 -> IncenseStepError.ERR_DURATION_ILLEGAL
            else -> IncenseStepError.OK
        }

        if (code != IncenseStepError.OK) {
            val fallback = IncenseStepOutcome(
                durationSeconds = durationSeconds,
                step = null,
                order = 0,
                label = "未定阶",
                nextLabel = "",
                isLast = false,
                lowBound = 0.0,
                highBound = 0.0,
                errorCode = code,
                marginToNext = 0.0,
                marginToNextMinutes = 0.0
            )
            stats = stats.record(fallback)
            return fallback
        }

        val matched = IncenseStepMath.match(durationSeconds)
        // 合法有限正数必然落在五阶之一；matched 为 null 只作防御，归为非法分支。
        val outcome = if (matched == null) {
            IncenseStepOutcome(
                durationSeconds = durationSeconds,
                step = null,
                order = 0,
                label = "未定阶",
                nextLabel = "",
                isLast = false,
                lowBound = 0.0,
                highBound = 0.0,
                errorCode = IncenseStepError.ERR_DURATION_ILLEGAL,
                marginToNext = 0.0,
                marginToNextMinutes = 0.0
            )
        } else {
            val margin = IncenseStepMath.margin(matched, durationSeconds)
            val next = matched.nextStep()
            IncenseStepOutcome(
                durationSeconds = durationSeconds,
                step = matched,
                order = matched.order,
                label = matched.label,
                nextLabel = next?.label ?: "",
                isLast = matched.isLast(),
                lowBound = matched.lowBound,
                highBound = matched.highBound,
                errorCode = IncenseStepError.OK,
                marginToNext = margin,
                marginToNextMinutes = IncenseStepMath.toMinutes(margin)
            )
        }

        stats = stats.record(outcome)
        return outcome
    }

    /**
     * 批量落阶：逐条复用单条口径，顺序与入参一致。
     * 为什么提供批量：一炉香多段记时一次导入，逐条调用会重复进出统计入口。
     */
    fun classifyBatch(durations: List<Double>): List<IncenseStepOutcome> {
        return durations.map { classify(it) }
    }

    /** 阶位边界表只读出口：供展示层绘制五阶刻度，不复制判定逻辑。 */
    fun boundaryTable(): List<IncenseStep> = IncenseStepTable.all()

    /**
     * 预检时长是否可匹配；返回命中的错误码列表，空表表示可进判定。
     * 适用条件：上层批量导入前先过滤坏数据，避免写入统计。
     */
    fun inspect(durationSeconds: Double): List<IncenseStepError> {
        val faults = mutableListOf<IncenseStepError>()
        if (durationSeconds.isNaN()) {
            faults.add(IncenseStepError.ERR_DURATION_NAN)
        } else if (!durationSeconds.isFinite() || durationSeconds <= 0.0) {
            faults.add(IncenseStepError.ERR_DURATION_ILLEGAL)
        }
        return faults
    }

    /** 余量的分:秒展示串；末档或非法余量回退 0:00。 */
    fun formatMargin(outcome: IncenseStepOutcome): String =
        IncenseStepMath.formatClock(outcome.marginToNext)

    /** 按阶序号取阶位说明文案；越序返回空串。 */
    fun rangeDescription(order: Int): String {
        val step = IncenseStepTable.byOrder(order) ?: return ""
        return IncenseStepTable.describeRange(step)
    }

    /** 读取当前统计快照；快照不随后续判定变动。 */
    fun snapshot(): IncenseStepStats = stats

    /** 清空调用计数与分阶桶，区间口径保持不变。 */
    fun reset() {
        stats = IncenseStepStats()
    }
}
