package io.legado.app.core.host.bindframestep

/**
 * 包边分阶入口：按扇面径把一件蒲扇归入五道工序之一。
 * 边界归属写死为左闭右开：恰在边界值上的扇面归入高阶（达到该径下限即领该档工序料）。
 * 理由：与车间领料台账一致，同径扇不会在两阶之间反复横跳；边界点的处理规则在测试中等值复核。
 */
class BindframestepHost {

    /** 单件落阶：先拦脏值与越界，再按四段边界比较；比较顺序由低到高，命中即返回，保证同径扇不会在两阶间反复横跳。 */
    fun classify(diameter: Double): BindframestepModel {
        if (!usableStepNumber(diameter)) {
            return unknown(diameter, STEP_ERR_NUMERIC)
        }
        if (diameter < STEP_DIAMETER_MIN || diameter > STEP_DIAMETER_MAX) {
            return unknown(diameter, STEP_ERR_RANGE)
        }

        // 选叶阶：径小于 BOUND_1；边界 BOUND_1 本身归晒压阶，故此处用严格小于。
        if (diameter < BOUND_1) {
            return settled(diameter, STAGE_PICK, 0.0, BOUND_1)
        }
        // 晒压阶：[BOUND_1, BOUND_2)；等于 BOUND_1 入本阶，等于 BOUND_2 归剪形阶。
        if (diameter < BOUND_2) {
            return settled(diameter, STAGE_PRESS, BOUND_1, BOUND_2)
        }
        // 剪形阶：[BOUND_2, BOUND_3)；等于 BOUND_2 入本阶，等于 BOUND_3 归包边阶。
        if (diameter < BOUND_3) {
            return settled(diameter, STAGE_CUT, BOUND_2, BOUND_3)
        }
        // 包边阶：[BOUND_3, BOUND_4)；等于 BOUND_3 入本阶，等于 BOUND_4 归装柄阶。
        if (diameter < BOUND_4) {
            return settled(diameter, STAGE_EDGE, BOUND_3, BOUND_4)
        }
        // 装柄阶：[BOUND_4, +∞)；达到 BOUND_4 即入末阶，上界在量程内收口。
        return settled(diameter, STAGE_HANDLE, BOUND_4, STEP_DIAMETER_MAX)
    }

    /** 批量落阶：逐条判阶；单条非法不阻断其余条目，结果仍为确定模型列表。 */
    fun classifyBatch(diameters: List<Double>): List<BindframestepModel> {
        val out = ArrayList<BindframestepModel>()
        for (d in diameters) {
            out.add(classify(d))
        }
        return out
    }

    /** 只回阶号：供工序看板取数；脏值与越界回落未定阶，避免看板拿到越界阶号。 */
    fun stageOf(diameter: Double): Int {
        return classify(diameter).stage
    }

    /** 下一阶：末阶之后停在末阶不下溢；未定阶按选叶阶起算，保证排程有确定终点。 */
    fun nextStage(stage: Int): Int {
        if (stage < STAGE_PICK || stage >= STAGE_HANDLE) return STAGE_HANDLE
        return stage + 1
    }

    /** 上一阶：选叶之前停在选叶阶不上溢；未定阶回选叶阶，避免工序链上溢到不存在的前阶。 */
    fun prevStage(stage: Int): Int {
        if (stage <= STAGE_PICK) return STAGE_PICK
        return stage - 1
    }

    /** 四档边界只读回写：供外部画分阶刻度，边界口径与落阶判定保持一致，改边界只动一处。 */
    fun boundaries(): List<Double> {
        return BOUNDARIES
    }

    /** 阶号取中文名：查表兜底未定阶，避免阶号散落时出现空名。 */
    fun nameOf(stage: Int): String {
        return STAGE_NAMES[stage] ?: STAGE_NAMES[STAGE_UNKNOWN] ?: "未定阶"
    }

    // 落阶回包：带上所属段上下界，供台账按段复核。
    private fun settled(
        diameter: Double,
        stage: Int,
        lower: Double,
        upper: Double
    ): BindframestepModel {
        return BindframestepModel(
            diameter = diameter,
            stage = stage,
            stageName = nameOf(stage),
            lower = lower,
            upper = upper,
            code = STEP_OK,
            message = stepMessageOf(STEP_OK)
        )
    }

    // 未定阶回包：段界落零，保留原始径与错误码。
    private fun unknown(diameter: Double, code: Int): BindframestepModel {
        return BindframestepModel(
            diameter = diameter,
            stage = STAGE_UNKNOWN,
            stageName = nameOf(STAGE_UNKNOWN),
            lower = 0.0,
            upper = 0.0,
            code = code,
            message = stepMessageOf(code)
        )
    }
}
