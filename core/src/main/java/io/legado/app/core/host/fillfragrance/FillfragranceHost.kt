package io.legado.app.core.host.fillfragrance

/**
 * 装香分阶 Host：包装纯模型落阶，逐结论累计工序计数快照。
 *
 * 为什么 Host 只收口计数：分阶口径收敛在 Model，Host 不另立边界，
 * 保证单测对 Model 的边界归属断言同样约束 Host；纯 JVM，不读钟、不做 IO。
 */
class FillfragranceHost {

    /** 最近一次分阶结论（不可变，外部只读；初始为兜底结论）。 */
    var state: FillfragranceResult = FillfragranceResult()
        private set

    /** 累计统计：私有可变，对外只吐快照。 */
    private var stats: FillfragranceStats = FillfragranceStats.Empty

    /** 最近一批次汇总：单条判定也记一条临时汇总，供壳层直接取合格率。 */
    private var lastSummary: BatchSummary = BatchSummary()

    /** 入口判定：孔隙率原样交模型，结论回写 state 并累加工序计数；
     *  边界归属只在 Model 一处定口径，Host 不另立阈值，单测对模型边界的约束同样罩住本入口。 */
    fun classify(porosity: Double): FillfragranceResult {
        val result = FillfragranceModel.classify(porosity)
        state = result
        stats = bump(stats, result)
        lastSummary = FillfragranceModel.summarize(listOf(result))
        return result
    }

    /** 批量判定：逐条收口，返回与入参同序的结论列表；汇总计数并入累计统计。 */
    fun classifyAll(porosities: List<Double>): List<FillfragranceResult> {
        val results = FillfragranceModel.classifyAll(porosities)
        results.forEach { state = it; stats = bump(stats, it) }
        lastSummary = FillfragranceModel.summarize(results)
        return results
    }

    /** 最近批次汇总：只读副本，含工序分布与合格占比。 */
    fun lastSummary(): BatchSummary = lastSummary

    /** 工序链：委托模型按序返回五道工序，供排程核对流转顺序。 */
    fun guideChain(): List<FillStage> = FillfragranceModel.guideChain()

    /** 工序导览清单：委托模型返回逐道工时与文案键，供壳层铺开说明。 */
    fun guides(): List<StageGuide> = FillfragranceModel.guides()

    /** 最近批次中计数最重的工序；空批由模型兜底回首道。 */
    fun busiestStage(): FillStage = FillfragranceModel.busiestStage(lastSummary.byStage)

    /** 最近批次中计数最轻的工序；空批由模型兜底回首道。 */
    fun lightestStage(): FillStage = FillfragranceModel.lightestStage(lastSummary.byStage)

    /** 归因标签：委托模型按归因码取文案键，供壳层标注结论来由。 */
    fun reasonLabel(reason: FillfragranceReason): String = FillfragranceModel.reasonLabel(reason)

    /** 取当前统计快照：返回累计值副本，外部改不动内部计数。 */
    fun stats(): FillfragranceStats = stats

    /** 按命中工序累加对应道次；非法归因进 invalid；边界命中另计一列临界料；成功条目累加工时。 */
    private fun bump(s: FillfragranceStats, r: FillfragranceResult): FillfragranceStats {
        val base = s.copy(eventTotal = s.eventTotal + 1)
        val withBoundary = if (r.boundaryHit) base.copy(boundaryCount = base.boundaryCount + 1) else base
        return when (r.reason) {
            FillfragranceReason.READY -> {
                val valid = withBoundary.copy(
                    validCount = withBoundary.validCount + 1,
                    minutesTotal = withBoundary.minutesTotal + r.minutes,
                )
                when (r.stage) {
                    FillStage.CUT_MATERIAL -> valid.copy(
                        cutCount = valid.cutCount + 1,
                        minutesCut = valid.minutesCut + r.minutes,
                    )
                    FillStage.SEW -> valid.copy(
                        sewCount = valid.sewCount + 1,
                        minutesSew = valid.minutesSew + r.minutes,
                    )
                    FillStage.FILL -> valid.copy(
                        fillCount = valid.fillCount + 1,
                        minutesFill = valid.minutesFill + r.minutes,
                    )
                    FillStage.SEAL -> valid.copy(
                        sealCount = valid.sealCount + 1,
                        minutesSeal = valid.minutesSeal + r.minutes,
                    )
                    FillStage.TIE_CORD -> valid.copy(
                        tieCount = valid.tieCount + 1,
                        minutesTie = valid.minutesTie + r.minutes,
                    )
                }
            }
            FillfragranceReason.NAN_INPUT, FillfragranceReason.OUT_OF_RANGE ->
                withBoundary.copy(invalidCount = withBoundary.invalidCount + 1)
        }
    }
}
