package io.legado.app.core.host.weavestage

/**
 * 分阶门面：输入工序待判样本，输出落阶结果。Host 无可变状态，同入参重复调用等值。
 * 适用条件：篾宽单位统一为 mm；批量内单条非法不影响其余条目落阶。
 */
class WeavestageHost {

    /** 单条落阶：转交分类纯函数，非法样本返回错误码结果。 */
    fun classify(input: WeaveStageInput): WeaveStageResult {
        return WeaveStageClassifier.classify(input.stripWidth)
    }

    /** 批量落阶：保留输入顺序，逐条独立判定。 */
    fun classifyAll(inputs: List<WeaveStageInput>): List<WeaveStageResult> {
        return inputs.map { classify(it) }
    }

    /** 批次汇总：把落阶结果交给统计层做分布盘点。 */
    fun summarize(results: List<WeaveStageResult>): WeavestageStats {
        return WeavestageStats.from(results)
    }

    /** 幂等自检：同一样本连判两次，结果等值。 */
    fun classifyTwice(input: WeaveStageInput): Pair<WeaveStageResult, WeaveStageResult> {
        val first = classify(input)
        val second = classify(input)
        return first to second
    }

    /** 工序跃迁核对：给定前后两阶，出跨度、相邻性与结论报告。 */
    fun transition(from: WeaveStage, to: WeaveStage): TransitionReport {
        // 跃迁判定全部走 StageTransition 纯函数，Host 不另立口径
        val span = StageTransition.span(from.code, to.code)
        val adjacent = StageTransition.adjacent(from.code, to.code)
        val direction = StageTransition.direction(from.code, to.code)
        val conclusion = StageTransition.describe(from.code, to.code)
        return TransitionReport(
            fromCode = from.code,
            toCode = to.code,
            span = span,
            adjacent = adjacent,
            direction = direction,
            conclusion = conclusion
        )
    }
}
