package io.legado.app.core.host.basketbodyform

/**
 * 篓身形制门面：对外只暴露入参 / 出参数据类，计算走 Model 内纯函数。
 * Host 自身不持可变状态，重复调用同入参必得等值结果（幂等），
 * 适用条件：批次内所有篓样口径单位统一为 mm；跨单位换算由上游完成。
 */
class BasketbodyformHost {

    /** 单条形制评估：越界返回带错误码的输出，不抛异常、不置 null。 */
    fun evaluate(input: BasketBodyFormInput): BasketBodyFormOutput {
        // 直接转交纯函数；Host 不做二次包装，避免口径与 Model 校验分叉
        return BasketBodyFormCalc.evaluate(
            diameter = input.diameter,
            height = input.height,
            stripWidth = input.stripWidth
        )
    }

    /** 批量评估：逐条独立计算，单条失败不拖累同批其余条目。 */
    fun evaluateAll(inputs: List<BasketBodyFormInput>): List<BasketBodyFormOutput> {
        // 用映射而非可变累加器：批次顺序保留，失败条目原样落列表，便于事后对账
        return inputs.map { evaluate(it) }
    }

    /** 汇总入口：把一批输出交给 Stats 聚合，空批次返回零值统计。 */
    fun summarize(outputs: List<BasketBodyFormOutput>): BasketbodyformStats {
        return BasketbodyformStats.from(outputs)
    }

    /** 幂等校验辅助：同入参连算两次结果等值，供测试与调用方自检。 */
    fun evaluateTwice(input: BasketBodyFormInput): Pair<BasketBodyFormOutput, BasketBodyFormOutput> {
        // 连跑两次而非比对缓存：纯函数语义下第二次只是重复求值，结果必须结构等值
        val first = evaluate(input)
        val second = evaluate(input)
        return first to second
    }
}
