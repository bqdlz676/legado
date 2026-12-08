package io.legado.app.core.host.fanbladestep

// 宿主：风速判阶 + 分阶计数 + 阶段切换注记；越界与非有限值都回退到确定占位报告，不抛异常、不留 null
class FanbladestepHost {

    private var report: StepReport = emptyReport()
    private var previousStage: StepStage? = null
    private var classifyCount: Int = 0
    private var invalidCount: Int = 0
    private var transitionCount: Int = 0
    private var throughputTotal: Double = 0.0
    private var loadCount: Int = 0
    private var openCount: Int = 0
    private var fallCount: Int = 0
    private var splitCount: Int = 0
    private var cleanCount: Int = 0

    /** 当前落定报告只读快照：上层取当前帧注记，经此出口读，不直接碰内部可变累计。 */
    fun report(): StepReport = report

    /** 聚合统计只读出口：计数由宿主在判阶时累加带入，读取时不再重算区间与速率。 */
    fun stats(): FanbladestepStats = report.toStats(
        classifyCount = classifyCount,
        invalidCount = invalidCount,
        transitionCount = transitionCount,
        throughputTotal = throughputTotal,
        loadCount = loadCount,
        openCount = openCount,
        fallCount = fallCount,
        splitCount = splitCount,
        cleanCount = cleanCount,
    )

    // 四档边界表：按顺序透出边界常量，上层画刻度时直接取用，不在调用方重写阈值
    fun boundaries(): List<Double> = listOf(BOUNDARY_1, BOUNDARY_2, BOUNDARY_3, BOUNDARY_4)

    // 边界注记：分界名称与风速值成对透出，名称顺序与四档边界一一对应
    fun boundaryNotes(): List<BoundaryNote> = listOf(
        BoundaryNote("装谷—开风", BOUNDARY_1),
        BoundaryNote("开风—落谷", BOUNDARY_2),
        BoundaryNote("落谷—分流", BOUNDARY_3),
        BoundaryNote("分流—收净", BOUNDARY_4),
    )

    // 阶段要点：按落定阶段取出动作要点，透传给上层注记，避免要点文本散落到调用方
    fun guideOf(stage: StepStage): String = stage.guide

    // 五阶窗口全表：按阶序陈列，边界与要点取自枚举本身，不在宿主另抄一套阈值
    fun windows(): List<StepSummary> = StepStage.values().map { stage ->
        StepSummary(
            stageCode = stage.code,
            label = stage.label,
            guide = stage.guide,
            lowerBound = stage.lowerBound,
            upperBound = stage.upperBound,
        )
    }

    fun dispatch(action: FanbladestepAction): StepReport = when (action) {
        is FanbladestepAction.Classify -> classify(action.spec)
        FanbladestepAction.Reset -> reset()
    }

    // 主入口：先守非有限与越界，再按左闭右开区间落阶；落阶结果计入对应阶段计数并核对阶段切换
    fun classify(spec: StepSpec): StepReport {
        classifyCount += 1
        val speed = spec.windSpeed
        val error = validate(speed)
        val next = if (error == StepError.OK) {
            val stage = stageOf(speed)
            val boundary = hitsBoundary(speed)
            val throughput = speed * THROUGHPUT_FACTOR
            countStage(stage)
            registerTransition(stage)
            throughputTotal += throughput
            StepReport(
                windSpeed = speed,
                stage = stage,
                boundaryHit = boundary,
                throughputKgS = throughput,
                error = error,
            )
        } else {
            invalidCount += 1
            StepReport(
                windSpeed = speed,
                stage = StepStage.LOAD,
                boundaryHit = false,
                throughputKgS = 0.0,
                error = error,
            )
        }
        previousStage = next.stage
        report = next
        return next
    }

    // 校验：先非有限（NaN、无穷不可比较），再判机械可测区间；负风速不视作低速阶，单列越界
    private fun validate(speed: Double): StepError = when {
        !speed.isFinite() -> StepError.NON_FINITE
        speed < 0.0 || speed > SPEED_MAX -> StepError.OUT_OF_RANGE
        else -> StepError.OK
    }

    // 落阶口径写死为左闭右开：边界值归高阶。
    // 理由：旧式扇车风门拨到档位即按该档作业，边界风速对应风门已拨到位，归高阶与操作习惯一致；
    // 左闭右开还保证相邻区间不重不漏，同一边界值只有唯一归属，计数不会重复。
    private fun stageOf(speed: Double): StepStage = when {
        speed < BOUNDARY_1 -> StepStage.LOAD
        speed < BOUNDARY_2 -> StepStage.OPEN
        speed < BOUNDARY_3 -> StepStage.FALL
        speed < BOUNDARY_4 -> StepStage.SPLIT
        else -> StepStage.CLEAN
    }

    // 边界命中：与四档边界任一相等（容差 EPS 吸收浮点尾差）；命中只作注记，不改变归属
    private fun hitsBoundary(speed: Double): Boolean = listOf(
        BOUNDARY_1, BOUNDARY_2, BOUNDARY_3, BOUNDARY_4,
    ).any { kotlin.math.abs(it - speed) <= EPS }

    // 阶段切换：与上一次落阶不同即记一次切换；首次判阶无上一阶段，不计切换
    private fun registerTransition(stage: StepStage) {
        val prev = previousStage
        if (prev != null && prev != stage) {
            transitionCount += 1
        }
    }

    // 计数按阶累加：五个阶段各留一份计数，统计件直接取用，不在读取时再汇总
    private fun countStage(stage: StepStage) {
        when (stage) {
            StepStage.LOAD -> loadCount += 1
            StepStage.OPEN -> openCount += 1
            StepStage.FALL -> fallCount += 1
            StepStage.SPLIT -> splitCount += 1
            StepStage.CLEAN -> cleanCount += 1
        }
    }

    private fun reset(): StepReport {
        report = emptyReport()
        previousStage = null
        classifyCount = 0
        invalidCount = 0
        transitionCount = 0
        throughputTotal = 0.0
        loadCount = 0
        openCount = 0
        fallCount = 0
        splitCount = 0
        cleanCount = 0
        return report
    }

    // 空态报告：占位装谷阶、无边界命中、落谷速率归零；统计件据此给出 valid=false
    private fun emptyReport(): StepReport = StepReport(
        windSpeed = 0.0,
        stage = StepStage.LOAD,
        boundaryHit = false,
        throughputKgS = 0.0,
        error = StepError.NON_FINITE,
    )

    companion object {
        // 四档边界（米/秒）：装谷—开风 1.5；开风—落谷 3.0；落谷—分流 4.5；分流—收净 6.0
        const val BOUNDARY_1 = 1.5
        const val BOUNDARY_2 = 3.0
        const val BOUNDARY_3 = 4.5
        const val BOUNDARY_4 = 6.0
        // 风速可测上限：超过即越界；EPS 为浮点比较容差，边界等值判定用
        const val SPEED_MAX = 100.0
        const val EPS = 1e-9
        // 落谷速率折算系数：出口风速每 1 米/秒对应的估算落谷千克/秒，仅作工艺注记
        const val THROUGHPUT_FACTOR = 0.4
    }
}
