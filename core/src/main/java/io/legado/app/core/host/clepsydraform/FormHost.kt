package io.legado.app.core.host.clepsydraform

/**
 * 漏刻形制 Host：对外只暴露 evaluate，负责校验顺序、公式装配与注记回填。
 * 校验一旦失败立即返回对应错误码，数值字段给零值，全程不抛异常。
 */
class FormHost {

    /**
     * 形制评估主入口。
     * 适用条件：输入为直筒漏壶的三项几何量与刻度级数；非直筒壶形需在上游另选模型。
     * 为什么校验与公式装配收口在这一个入口：校验顺序、除零红线与零值兜底只此一处，
     * 外部不另拼几何公式，避免各调用方对孔径/级数边界各写一套判定。
     * @param input 几何输入
     * @return 确定的 FormResult，错误码非 OK 时零值兜底
     */
    fun evaluate(input: FormInput): FormResult {
        // 先拦非有限值：NaN/无穷参与后续比较会污染全部错误判定，必须最先排查。
        val finiteCheck = checkFinite(input)
        if (finiteCheck != null) {
            return fail(finiteCheck, input.divisions)
        }

        // 壶径：几何底量，直径不成立则截面、体积都无从谈起，排在第二项校验。
        if (!FormGuard.isPositiveFinite(input.diameter)) {
            return fail(FormCode.ERR_DIAMETER, input.divisions)
        }

        // 水位高：决定泄流速度与储水量；负值与零值在此一并拒绝。
        if (!FormGuard.isPositiveFinite(input.height)) {
            return fail(FormCode.ERR_HEIGHT, input.divisions)
        }

        // 流孔径为零是除零红线：孔口面积与流量都会坍成 0，必须走错误码，禁止进入除法。
        if (input.orifice == 0.0) {
            return fail(FormCode.ERR_ORIFICE_ZERO, input.divisions)
        }

        // 孔径合法性先判有限再判大小：负数孔径与超壶径孔径分别归到零孔与超界两类处理。
        if (!FormGuard.isPositiveFinite(input.orifice)) {
            return fail(FormCode.ERR_ORIFICE_ZERO, input.divisions)
        }

        // 孔不得大过壶身：允许极薄工艺容差内贴边，超出即判几何矛盾。
        if (input.orifice > input.diameter * FormBoundary.ORIFICE_TOLERANCE) {
            return fail(FormCode.ERR_ORIFICE_TOO_BIG, input.divisions)
        }

        // 刻度级数：整数区间校验，非法时不阻断物理量计算，只把刻度数回退为 0。
        val divisions = normalizeDivisions(input.divisions)
        if (divisions < 0) {
            return fail(FormCode.ERR_DIVISIONS, input.divisions)
        }

        // 依次装配：截面 → 体积 → 速度 → 孔面积 → 流量 → 泄空时长 → 刻度间距。
        val vesselArea = FormGeometry.circleArea(input.diameter)
        val vesselVolume = FormGeometry.cylinderVolume(vesselArea, input.height)
        val velocity = FormGeometry.effluxVelocity(input.height, FormBoundary.GRAVITY)
        val orificeArea = FormGeometry.circleArea(input.orifice)
        val flow = FormGeometry.steadyFlow(orificeArea, velocity)
        val drainSeconds = FormGeometry.drainTime(vesselVolume, flow)
        val spacing = FormGeometry.spacing(input.height, divisions)

        // 注记逐条说明口径：流量为理论上限，未扣孔口收缩；时长按恒压近似，水位下降后会变慢。
        val notes = listOf(
            "截面按直筒圆柱计算，渐缩或鼓腹壶形不适用本口径",
            "泄流速度取托里拆利近似 v=√(2gh)，未计粘滞阻力与孔口收缩系数",
            "泄空时长按起始水位稳态流量推算，实际泄程随水位下降而减速",
            "刻度按等高等分布置，等时性只在恒截面壶身上成立"
        )

        return FormResult(
            code = FormCode.OK,
            effluxVelocity = FormGuard.clampToZero(velocity),
            orificeArea = FormGuard.clampToZero(orificeArea),
            vesselArea = FormGuard.clampToZero(vesselArea),
            vesselVolume = FormGuard.clampToZero(vesselVolume),
            flowRate = FormGuard.clampToZero(flow),
            fullDrainSeconds = FormGuard.clampToZero(drainSeconds),
            graduationSpacing = FormGuard.clampToZero(spacing),
            divisionCount = divisions,
            notes = notes
        )
    }

    /**
     * 按四等分泄程列复核点。
     * 适用条件：恒压近似下剩余水量与剩余水位同比例下降；实际末段减速偏差见注记。
     */
    fun checkpoints(result: FormResult, height: Double): List<FormCheckpoint> {
        // 错误结果不列复核点，避免伪造剩余水量曲线。
        if (result.code != FormCode.OK) {
            return emptyList()
        }
        val out = ArrayList<FormCheckpoint>()
        for (frac in FormCheckpointTable.FRACTIONS) {
            val elapsed = result.fullDrainSeconds * frac
            val remainVolume = result.vesselVolume * (1.0 - frac)
            val remainHeight = height * (1.0 - frac)
            out.add(FormCheckpoint(frac, elapsed, remainVolume, remainHeight))
        }
        return out
    }

    /** 壶身内半径：直径折半；用于截面工艺注记，不参与泄流公式。 */
    fun vesselRadius(diameter: Double): Double = if (diameter > 0.0) diameter / 2.0 else 0.0

    /** 列出各道刻度落点；校验由 evaluate 完成，本函数只做等分展开。 */
    fun graduations(result: FormResult, height: Double): List<FormGraduation> {
        // 错误结果不展开刻度，返回空表，避免调用方拿到伪造的刻度线。
        if (result.code != FormCode.OK || result.divisionCount <= 0) {
            return emptyList()
        }
        val list = ArrayList<FormGraduation>()
        // 第 0 道为壶底基准线，高度 0、下降量等于全水位。
        list.add(FormGraduation(0, 0.0, height))
        val step = result.graduationSpacing
        for (level in 1..result.divisionCount) {
            // 逐道累加高度；末道应回到起始水位，浮点残差由上层展示层取舍。
            val h = step * level
            list.add(FormGraduation(level, h, height - h))
        }
        return list
    }

    /** 有限值排查：三项几何量任一非有限即归 ERR_NON_FINITE。 */
    private fun checkFinite(input: FormInput): FormCode? {
        if (!FormGuard.isFinite(input.diameter)) return FormCode.ERR_NON_FINITE
        if (!FormGuard.isFinite(input.height)) return FormCode.ERR_NON_FINITE
        if (!FormGuard.isFinite(input.orifice)) return FormCode.ERR_NON_FINITE
        return null
    }

    /** 刻度级数归一：落在区间内返回原值，非法返回 -1 作为失败信号。 */
    private fun normalizeDivisions(raw: Int): Int {
        if (raw < FormBoundary.MIN_DIVISIONS) return -1
        if (raw > FormBoundary.MAX_DIVISIONS) return -1
        return raw
    }

    /** 失败结果装配：统一零值与注记，保证错误对象结构与成功对象一致。 */
    private fun fail(code: FormCode, rawDivisions: Int): FormResult = FormResult(
        code = code,
        effluxVelocity = 0.0,
        orificeArea = 0.0,
        vesselArea = 0.0,
        vesselVolume = 0.0,
        flowRate = 0.0,
        fullDrainSeconds = 0.0,
        graduationSpacing = 0.0,
        divisionCount = if (rawDivisions in FormBoundary.MIN_DIVISIONS..FormBoundary.MAX_DIVISIONS) rawDivisions else 0,
        notes = listOf("形制校验未通过：" + code.name)
    )
}
