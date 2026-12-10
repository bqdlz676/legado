package io.legado.app.core.host.borestep

/** 宿主动作：落阶判定 / 复位统计。宿主只出 State 与 HostAction，不对外暴露判定细节。 */
sealed interface BoreStepHostAction {
    object Classify : BoreStepHostAction
    object Reset : BoreStepHostAction
}

/**
 * 分阶宿主：串起校验、落阶与统计。
 * 幂等约定：同一膛径重复 classify 得到同样的 State；计数按调用次数累加，不随结果回退。
 * 时间一律 nowMs 入参，宿主内部不读系统钟，保证纯 JVM 可测。
 */
class BoreStepHost(private var stats: BoreStepStats = BoreStepStats.Empty) {

    /** 当前最近一次分阶状态；初始为空态，未判定前不落默认工序。 */
    var lastState: BoreStepState = BoreStepState.Empty
        private set

    /** 主入口：先校验再落阶，按四态封装，失败不抛异常。 */
    fun classify(boreMm: Double, nowMs: Long): BoreStepState {
        val spec = BoreStepSpec(boreMm)
        val code = BoreStepMath.check(boreMm)
        val next: BoreStepState = when (code) {
            StepErrorCode.OK -> {
                val result = BoreStepMath.classify(boreMm)
                BoreStepState.Ready(spec, result)
            }
            // 低于最小档视为可修复的偏小坯料，降 Degraded；其余非法走 Failed。
            StepErrorCode.ERR_UNDERSIZE -> BoreStepState.Degraded(spec, BoreStepMath.describeFailure(code))
            else -> BoreStepState.Failed(code, BoreStepMath.describeFailure(code))
        }
        lastState = next
        stats = stats.record(next, nowMs)
        return next
    }

    /** 落阶文案透传：工序名加区间描述，供工艺注记直接引用。 */
    fun describe(result: BoreStepResult): String = BoreStepMath.describe(result)

    /** 前后道工序透传：返回上一道与下一道，端点处为空。 */
    fun adjacent(stage: BoreStage): Pair<BoreStage?, BoreStage?> =
        BoreStepMath.previousStage(stage) to BoreStepMath.nextStage(stage)

    /** 工序标签表透传：按工艺先后顺序返回五道工序名。 */
    fun stageLabels(): List<String> = BoreStepMath.stageLabels()

    /** 端点工序判定透传：是否首道/末道。 */
    fun isEndpoint(stage: BoreStage): Pair<Boolean, Boolean> =
        BoreStepMath.isFirstStage(stage) to BoreStepMath.isLastStage(stage)

    /** 工序与边界数量透传：供界面分段展示对照。 */
    fun counts(): Pair<Int, Int> = BoreStepMath.stageCount() to BoreStepMath.boundaryCount()

    /** 工序标签对照透传：枚举到中文工序名的映射。 */
    fun stageLabelMap(): Map<BoreStage, String> = BoreStepMath.stageLabelMap()

    /** 取当前统计快照：只读副本。 */
    fun snapshot(): BoreStepStats = stats

    /** 复位统计与状态；回到空态基线，时间戳用入参 nowMs。 */
    fun reset(nowMs: Long) {
        lastState = BoreStepState.Empty
        stats = BoreStepStats.Empty.withUpdate(nowMs)
    }
}
