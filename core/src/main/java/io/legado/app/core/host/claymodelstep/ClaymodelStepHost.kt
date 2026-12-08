package io.legado.app.core.host.claymodelstep

/**
 * 模塑分阶主管：按含水率落五道工序阶，给出边界命中标记与错误回执。
 * 口径：非法输入返回带错误码的确定对象，不抛异常；NaN/无穷先于区间比较拦下。
 */
class ClaymodelStepHost {

    /**
     * 落阶规则（边界归属写死，不做就近四舍五入）：
     * 制泥：w ≥ 26.0；塑形：22.0 ≤ w < 26.0；合模：18.0 ≤ w < 22.0；
     * 修坯：14.0 ≤ w < 18.0；入窑：w < 14.0。
     * 归属理由：各道边界上界归入含水率更高的早阶（湿阶）。泥料在边界值时仍偏湿，
     * 未达到下一阶可操作的收敛湿度；塑造成型惯例"宁湿勿干"——湿泥可回练，过干不可逆，
     * 因此边界向湿侧归，避免把尚需回湿的坯件误判进下一阶。
     */
    fun classify(moisture: Double): ClaystepResult {
        // 非有限值先拦下：NaN 参与比较恒为 false，若不拦截会静默落入入窑阶，属隐蔽错误。
        if (!moisture.isFinite()) {
            return fail(ClaystepCode.ERR_NON_FINITE, "含水率含 NaN 或无穷值")
        }
        // 区间校验：负含水率无物理意义，超 60% 属泥水分离，均判越界。
        if (moisture < ClaystepBounds.MOISTURE_MIN || moisture > ClaystepBounds.MOISTURE_MAX) {
            return fail(ClaystepCode.ERR_OUT_OF_RANGE, "含水率超出合法区间")
        }

        // 边界命中判定：与四道边界逐一比对，命中即标注，供统计核对归属口径。
        val hitEdge = moisture == ClaystepBounds.EDGE_LIANI ||
            moisture == ClaystepBounds.EDGE_SUXING ||
            moisture == ClaystepBounds.EDGE_HEMO ||
            moisture == ClaystepBounds.EDGE_XIUPI

        val stage = when {
            moisture >= ClaystepBounds.EDGE_LIANI -> ClaystepStage.LIANI
            moisture >= ClaystepBounds.EDGE_SUXING -> ClaystepStage.SUXING
            moisture >= ClaystepBounds.EDGE_HEMO -> ClaystepStage.HEMO
            moisture >= ClaystepBounds.EDGE_XIUPI -> ClaystepStage.XIUPI
            else -> ClaystepStage.RUYAO
        }
        return ClaystepResult(
            errorCode = ClaystepCode.OK,
            stageIndex = stage.index,
            stageLabel = stage.label,
            moisture = moisture,
            boundaryHit = hitEdge,
            note = stage.note
        )
    }

    /**
     * 批量落阶：逐条判定，单条非法不影响其余记录。
     * 为什么逐条独立映射：一条坏记录只在自身回执里落错误码，不中断整批，
     * 批量归属口径与单条 classify 共用同一套边界，避免批处理另立阈值。
     */
    fun classifyAll(moistures: List<Double>): List<ClaystepResult> {
        // 逐条映射；空列表返回空表，调用方按空态处理，不补默认记录。
        return moistures.map { classify(it) }
    }

    /**
     * 校验含水率：返回错误码，0 表示合法。
     * 为什么单独抽校验：批量场景需要先筛合法记录再落阶，避免在 map 里重复写区间判断。
     */
    private fun validate(moisture: Double): Int {
        if (!moisture.isFinite()) {
            return ClaystepCode.ERR_NON_FINITE
        }
        if (moisture < ClaystepBounds.MOISTURE_MIN || moisture > ClaystepBounds.MOISTURE_MAX) {
            return ClaystepCode.ERR_OUT_OF_RANGE
        }
        return ClaystepCode.OK
    }

    /** 手感描述：按阶段给出泥料干湿观感，供注记文案取用；非法值回落空串。 */
    fun describe(moisture: Double): String {
        if (validate(moisture) != ClaystepCode.OK) {
            return ""
        }
        val stage = when {
            moisture >= ClaystepBounds.EDGE_LIANI -> ClaystepStage.LIANI
            moisture >= ClaystepBounds.EDGE_SUXING -> ClaystepStage.SUXING
            moisture >= ClaystepBounds.EDGE_HEMO -> ClaystepStage.HEMO
            moisture >= ClaystepBounds.EDGE_XIUPI -> ClaystepStage.XIUPI
            else -> ClaystepStage.RUYAO
        }
        return "${stage.label}：${stage.note}"
    }

    /** 按阶段归集含水率：返回阶段序号到记录列表的映射，空输入返回空表。 */
    fun groupByStage(results: List<ClaystepResult>): Map<Int, List<ClaystepResult>> {
        val groups = HashMap<Int, MutableList<ClaystepResult>>()
        for (result in results) {
            if (result.errorCode != ClaystepCode.OK) {
                continue
            }
            val bucket = groups.getOrPut(result.stageIndex) { mutableListOf() }
            bucket.add(result)
        }
        return groups
    }

    /** 湿件与干件分界：含水率不低于塑形下界视为湿件，便于排产区分可回练与不可回练。 */
    fun splitWetDry(results: List<ClaystepResult>): Pair<List<ClaystepResult>, List<ClaystepResult>> {
        val wet = ArrayList<ClaystepResult>()
        val dry = ArrayList<ClaystepResult>()
        for (result in results) {
            if (result.errorCode != ClaystepCode.OK) {
                continue
            }
            if (result.moisture >= ClaystepBounds.EDGE_SUXING) {
                wet.add(result)
            } else {
                dry.add(result)
            }
        }
        return wet to dry
    }

    /** 四道边界值清单：固定按湿到干排列，供测试与统计核对归属口径。 */
    fun edgePoints(): List<Double> = listOf(
        ClaystepBounds.EDGE_LIANI,
        ClaystepBounds.EDGE_SUXING,
        ClaystepBounds.EDGE_HEMO,
        ClaystepBounds.EDGE_XIUPI
    )

    /** 失败回执：阶段字段回落为 0 与空标签，错误码与说明保留，对象字段全部确定。 */
    private fun fail(code: Int, note: String): ClaystepResult {
        return ClaystepResult(
            errorCode = code,
            stageIndex = 0,
            stageLabel = "",
            moisture = 0.0,
            boundaryHit = false,
            note = note
        )
    }
}
