package io.legado.app.core.host.penrackform

/**
 * 笔架山·峰形形制 Host：编排"校验 → 推算 → 组结果"，对外只暴露确定对象，不抛异常。
 * 适用条件：所有入口先过 validate，失败路径返回零值结果与中文说明，调用方无需 try-catch。
 */
class PenrackformHost {

    /**
     * 主入口：由输入对象推算形制。
     * 流程：先校验状态码；非成功码直接回退零值结果；成功码再依次算槽数、槽宽、可架数、底面积。
     */
    fun evaluate(input: PenrackformInput): PenrackformResult {
        // 校验先行：状态码决定后续走成功路径还是回退路径。
        val code = PenrackformCalc.validate(input)
        if (code != PenrackformCode.OK) {
            // 失败回退：数值字段全部置零，message 说明失败原因，保证对象字段齐全。
            return PenrackformResult(
                code = code,
                grooves = 0,
                capacity = 0,
                grooveWidth = 0.0,
                baseArea = 0.0,
                message = messageOf(code),
            )
        }
        // 成功路径：凹槽数由峰数推得。
        val grooves = PenrackformCalc.grooveCount(input.peakCount)
        // 单槽宽由架长与槽数推得，内部已防除零。
        val width = PenrackformCalc.grooveWidth(input.rackLength, grooves)
        // 可架笔数由槽宽达标情况推得。
        val cap = PenrackformCalc.capacity(grooves, width)
        // 底面接触面积由架长、峰高、峰数推得。
        val area = PenrackformCalc.baseArea(input.rackLength, input.peakHeight, input.peakCount)
        // 组成功结果：message 固定为完成说明，便于上层统一识别。
        return PenrackformResult(
            code = PenrackformCode.OK,
            grooves = grooves,
            capacity = cap,
            grooveWidth = width,
            baseArea = area,
            message = "形制推算完成",
        )
    }

    /**
     * 便捷重载：直接传三项数值，少组一个输入对象。
     * 适用条件：测试与上层快速调用；内部仍走同一校验与推算路径，口径不分叉。
     */
    fun evaluate(rackLength: Double, peakHeight: Double, peakCount: Int): PenrackformResult {
        return evaluate(PenrackformInput(rackLength, peakHeight, peakCount))
    }

    /**
     * 批量推算：保持入参顺序逐条出结果。
     * 为什么保留顺序：工艺注记常按来料编号归档，乱序会导致结果与料号对不上。
     */
    fun evaluateAll(inputs: List<PenrackformInput>): List<PenrackformResult> {
        // map 逐条编排，单条失败不影响其余条目。
        return inputs.map { evaluate(it) }
    }

    /**
     * 工艺注记描述：把推算结果拼成一行中文说明，供卡片与日志直接展示。
     * 失败条目描述失败原因，成功条目写槽数、笔位与槽宽档位。
     */
    fun describe(input: PenrackformInput): String {
        val result = evaluate(input)
        if (result.code != PenrackformCode.OK) {
            return "形制未成立：${result.message}"
        }
        val label = PenrackformCalc.grooveWidthLabel(result.grooveWidth)
        return "架长${input.rackLength} 峰高${input.peakHeight} 峰数${input.peakCount}，" +
            "槽${result.grooves} 道，可架笔${result.capacity} 支，$label，底面积${"%.2f".format(result.baseArea)}"
    }

    /** 从批量结果中挑出可架笔的成功条目：供选料时先看能上架的架品。 */
    fun filterCapable(results: List<PenrackformResult>): List<PenrackformResult> {
        return results.filter { it.code == PenrackformCode.OK && it.capacity > 0 }
    }

    /** 批量结果中最宽槽宽：无成功条目时回退 0.0，不取 NaN。 */
    fun widestGroove(results: List<PenrackformResult>): Double {
        return results.filter { it.code == PenrackformCode.OK }.maxOfOrNull { it.grooveWidth } ?: 0.0
    }

    /**
     * 幂等复核：同一输入连算两次，结果字段应完全一致。
     * 适用条件：纯函数推算无随机量、无时序量，复算必然等值；供测试与自检调用。
     */
    fun isIdempotent(input: PenrackformInput): Boolean {
        // 连算两次比较全部数值字段与状态码。
        val first = evaluate(input)
        val second = evaluate(input)
        return first.code == second.code &&
            first.grooves == second.grooves &&
            first.capacity == second.capacity &&
            first.grooveWidth == second.grooveWidth &&
            first.baseArea == second.baseArea
    }

    /**
     * 状态码中文说明表：按码回源到具体工艺原因。
     * 为什么集中成表：避免各处散落 if-else 写说明，文案一改只动一处。
     */
    internal fun messageOf(code: Int): String = when (code) {
        PenrackformCode.OK -> "形制推算完成"
        PenrackformCode.ERR_NAN -> "存在 NaN 参数，无法推算"
        PenrackformCode.ERR_NEGATIVE -> "架长或峰高为负，尺寸非法"
        PenrackformCode.ERR_ZERO_COUNT -> "峰数小于 1，无峰不成架"
        PenrackformCode.ERR_OVERSIZE -> "尺寸或峰数超出工艺上限"
        PenrackformCode.ERR_TINY -> "尺寸低于工艺下限，料小不成器"
        // 未知码兜底：理论上不会出现，留一条说明防止 when 分支漏挂。
        else -> "未知状态码 $code"
    }
}
