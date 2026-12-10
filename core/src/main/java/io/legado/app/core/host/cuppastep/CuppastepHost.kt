package io.legado.app.core.host.cuppastep

import kotlin.math.abs

/**
 * 铸座分阶判定入口。
 *
 * 落阶规则（边界归高阶，理由见下）：
 * 阶1 制范：d < 25；阶2 熔锡：25 ≤ d < 60；阶3 浇座：60 ≤ d < 100；
 * 阶4 接杆：100 ≤ d < 150；阶5 装插：d ≥ 150。
 *
 * 为什么边界归高阶：临界尺寸按“够得上高档工序用料”备货更保守；
 * 若把边界件压到低档，范腔与锡量按小档准备，到高档工序会欠料返工。
 * 因此直径恰等于 25 / 60 / 100 / 150 时，分别归入阶2 / 阶3 / 阶4 / 阶5。
 */
class CuppastepHost {

    /** 四档边界值（毫米），切出五阶；顺序即档位升序。 */
    val boundaries: List<Double> = listOf(25.0, 60.0, 100.0, 150.0)

    /** 五档工序静态描述，阶号与 classify 返回值一一对应。 */
    val stages: List<Stage> = listOf(
        Stage(1, "制范", "d < 25"),
        Stage(2, "熔锡", "25 ≤ d < 60"),
        Stage(3, "浇座", "60 ≤ d < 100"),
        Stage(4, "接杆", "100 ≤ d < 150"),
        Stage(5, "装插", "d ≥ 150")
    )

    /** 直径上限：超过即极巨件，不再落阶。 */
    private val diameterMax = 500.0

    /** 数值容差：贴零按非正处理；边界比对也用它吸收浮点抖动。 */
    private val eps = 1.0e-6

    /**
     * 按座盘径落阶。
     * @param diameter 座盘径（毫米）
     * @return 确定的 StepRecord；非法情形回写错误码，不抛异常。
     */
    fun classify(diameter: Double): StepRecord {
        // 有限性先行：NaN 与无穷大参与比较会绕过所有档位，单列错误码。
        if (!isFinite(diameter)) {
            return invalid(diameter, StepCode.ERR_NAN, "直径含 NaN 或无穷大，无法落阶")
        }

        // 非正与贴零：铸座底盘必须有实体直径，负值不构成档位。
        if (diameter <= eps) {
            return invalid(diameter, StepCode.ERR_DIAM, "座盘径非正或贴零，无法落阶")
        }

        // 超上限：极巨件超出本注记口径，直接兜底，不硬塞进阶5。
        if (diameter > diameterMax) {
            return invalid(diameter, StepCode.ERR_OVERSIZE, "直径超出工艺上限，属极巨件")
        }

        // 落阶：边界用闭区间下界（≥），体现“边界归高阶”。
        val stageCode = when {
            diameter < boundaries[0] -> 1
            diameter < boundaries[1] -> 2
            diameter < boundaries[2] -> 3
            diameter < boundaries[3] -> 4
            else -> 5
        }
        val stage = stages[stageCode - 1]
        val bounds = stageBounds(stageCode)

        return StepRecord(
            diameter = diameter,
            stageCode = stage.code,
            stageName = stage.name,
            bandLabel = stage.band,
            lowerBound = bounds.first,
            upperBound = bounds.second,
            code = StepCode.OK,
            message = "落入阶${stage.code} ${stage.name}"
        )
    }

    /**
     * 批量落阶：逐件走单阶口径，单件错误语义不变。
     * 适用条件：台账批量入注；空列表返回空表，不抛异常。
     */
    fun classifyAll(diameters: List<Double>): List<StepRecord> {
        val out = ArrayList<StepRecord>(diameters.size)
        for (d in diameters) {
            out.add(classify(d))
        }
        return out
    }

    /**
     * 判断直径是否恰落在任一边界上。
     * 用途：边界件在台账里要单独提示归属规则；浮点比对用 EPS 吸收录入抖动。
     */
    fun isBoundary(diameter: Double): Boolean {
        if (!isFinite(diameter) || diameter <= eps) {
            return false
        }
        for (boundary in boundaries) {
            if (abs(diameter - boundary) <= eps) {
                return true
            }
        }
        return false
    }

    /**
     * 找离给定直径最近的边界值。
     * 适用条件：落阶存疑时的辅助回源；直径非有限时返回边界首值，不抛异常。
     */
    fun nearestBoundary(diameter: Double): Double {
        if (!isFinite(diameter)) {
            return boundaries.first()
        }
        var nearest = boundaries.first()
        var nearestGap = abs(diameter - nearest)
        for (boundary in boundaries) {
            val gap = abs(diameter - boundary)
            if (gap < nearestGap) {
                nearest = boundary
                nearestGap = gap
            }
        }
        return nearest
    }

    /** 边界说明表：每条边界注明两侧阶号与归高阶的理由。 */
    fun boundaryNotes(): List<StepBoundary> {
        val notes = ArrayList<StepBoundary>(boundaries.size)
        for (index in boundaries.indices) {
            val lower = index + 1
            val upper = index + 2
            notes.add(
                StepBoundary(
                    value = boundaries[index],
                    upperStage = upper,
                    lowerStage = lower,
                    note = "临界尺寸按够得上高档用料备货，归阶$upper 而非阶$lower"
                )
            )
        }
        return notes
    }

    /** 按阶号取工序名；阶号越界时返回空串，不抛异常。 */
    fun stageNameOf(code: Int): String {
        if (code < 1 || code > stages.size) {
            return ""
        }
        return stages[code - 1].name
    }

    /** 全部档位区间文字，按阶号顺序列出，供报告逐档对照。 */
    fun allBandLabels(): List<String> {
        return stages.map { it.band }
    }

    /** 工序档位总数：固定五档，供报告校验档位齐全。 */
    fun stageCount(): Int {
        return stages.size
    }

    /** 落阶直径的可判定下界：小于此值进阶1，恒为 0.0。 */
    fun diameterFloor(): Double {
        return 0.0
    }

    /** 落阶直径的可判定上界：达到此值进阶5，与极巨上限区分开。 */
    fun diameterCeil(): Double {
        return boundaries[boundaries.size - 1]
    }

    /** 生成单件台账一句话注记；非法件写明错误原因。 */
    fun describe(record: StepRecord): String {
        if (!record.valid) {
            return "落阶未通过：${record.message}"
        }
        return "直径${record.diameter}mm → 阶${record.stageCode} ${record.stageName}（${record.bandLabel}）"
    }

    /** 取某阶的下界与上界；阶号越界时回落零区间，不抛异常。 */
    private fun stageBounds(stageCode: Int): Pair<Double, Double> {
        return when (stageCode) {
            1 -> 0.0 to boundaries[0]
            2 -> boundaries[0] to boundaries[1]
            3 -> boundaries[1] to boundaries[2]
            4 -> boundaries[2] to boundaries[3]
            else -> boundaries[3] to diameterMax
        }
    }

    /** 统一构造非法记录：档位字段归零留痕，保留原始直径。 */
    private fun invalid(diameter: Double, code: Int, message: String): StepRecord {
        return StepRecord(
            diameter = diameter,
            stageCode = 0,
            stageName = "",
            bandLabel = "",
            lowerBound = 0.0,
            upperBound = 0.0,
            code = code,
            message = message
        )
    }

    /** 有限性判断：NaN 与正负无穷都视为不可用。 */
    private fun isFinite(value: Double): Boolean = !value.isNaN() && !value.isInfinite()
}
