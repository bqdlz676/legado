package io.legado.app.core.host.rackcarvestep

/**
 * 开凹阶·分阶 Host：编排"校验 → 落阶 → 组结果"，对外返确定对象，不抛异常。
 */
class RackcarvestepHost {

    /**
     * 主入口：由凹槽宽度判定工序档位。
     * 流程：先校验；非法宽度回退阶号 -1 的零值结果；合法宽度再落阶、取区间、标边界。
     */
    fun classify(width: Double): RackcarvestepResult {
        val code = RackcarvestepCalc.validate(width)
        if (code != RackcarvestepCode.OK) {
            // 失败回退：阶号 -1，区间与命中标记置零值，message 说明原因。
            return RackcarvestepResult(
                code = code,
                stage = -1,
                stageName = RackcarvestepStage.nameOf(-1),
                lowerBound = 0.0,
                upperBound = 0.0,
                boundaryHit = false,
                message = messageOf(code),
            )
        }
        // 落阶：按左闭右开口径归入工序档。
        val stage = RackcarvestepCalc.classify(width)
        // 取本档区间：下界含、上界不含。
        val bounds = RackcarvestepCalc.bandBounds(stage)
        // 边界命中标记：恰压分界值时置真。
        val hit = RackcarvestepCalc.isBoundaryHit(width)
        return RackcarvestepResult(
            code = RackcarvestepCode.OK,
            stage = stage,
            stageName = RackcarvestepStage.nameOf(stage),
            lowerBound = bounds.first,
            upperBound = bounds.second,
            boundaryHit = hit,
            message = "落入${RackcarvestepStage.nameOf(stage)}档",
        )
    }

    /**
     * 批量落阶：保持入参顺序逐条判定。
     * 为什么保序：工序流转按来料顺序登记，乱序会把槽件错配到相邻工单。
     */
    fun classifyAll(widths: List<Double>): List<RackcarvestepResult> {
        return widths.map { classify(it) }
    }

    /**
     * 幂等复核：同一宽度连判两次，阶号与边界标记应一致。
     * 纯函数无时序量，复算必然等值。
     */
    fun isIdempotent(width: Double): Boolean {
        val first = classify(width)
        val second = classify(width)
        return first.code == second.code &&
            first.stage == second.stage &&
            first.boundaryHit == second.boundaryHit
    }

    /**
     * 工序注记描述：把落阶结果拼成一行中文说明，供工单与日志展示。
     * 非法宽度说明原因，合法条目写工序名与区间口径。
     */
    fun describe(width: Double): String {
        val result = classify(width)
        if (result.code != RackcarvestepCode.OK) {
            return "未工序流转：${result.message}"
        }
        return "槽宽$width 落入${result.stageName}档" +
            "（${RackcarvestepCalc.bandLabel(result.stage)}）" +
            if (result.boundaryHit) "，临界待复核" else ""
    }

    /** 从批量结果中挑出指定工序档的条目：供按档排产取件。 */
    fun filterStage(results: List<RackcarvestepResult>, stage: Int): List<RackcarvestepResult> {
        return results.filter { it.code == RackcarvestepCode.OK && it.stage == stage }
    }

    /** 批量结果中临界件数：恰压分界值的条目，优先复核防返工。 */
    fun boundaryCount(results: List<RackcarvestepResult>): Int {
        return results.count { it.boundaryHit }
    }

    /** 批量结果中未定阶条数：非法宽度占比的分子，供看板展示流转合格率。 */
    fun unresolvedCount(results: List<RackcarvestepResult>): Int {
        return results.count { it.code != RackcarvestepCode.OK }
    }

    /** 按宽度直取工序名：不组结果对象，供只需文案的轻量场景调用。 */
    fun stageNameOf(width: Double): String {
        return classify(width).stageName
    }

    /** 宽度是否可落阶：合法宽度才进入工序流转，非法宽度直接退回。 */
    fun isValidWidth(width: Double): Boolean {
        return RackcarvestepCalc.validate(width) == RackcarvestepCode.OK
    }

    /** 状态码中文说明表：集中维护，文案一改只动一处。 */
    internal fun messageOf(code: Int): String = when (code) {
        RackcarvestepCode.OK -> "落阶完成"
        RackcarvestepCode.ERR_NAN -> "宽度为 NaN，无法落阶"
        RackcarvestepCode.ERR_NEGATIVE -> "宽度为负，尺寸非法"
        RackcarvestepCode.ERR_OVERSIZE -> "宽度超出工艺上限"
        else -> "未知状态码 $code"
    }
}
