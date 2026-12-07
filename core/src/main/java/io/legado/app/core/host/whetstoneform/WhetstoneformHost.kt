package io.legado.app.core.host.whetstoneform

/**
 * 磨石形制评定宿主（whetstoneform）。
 * 为什么全部走错误码而不是异常：形制输入来自手工登记或批量导入，
 * 脏值是常态；本包要求越界返回确定对象，调用方按错误码分流即可。
 */
object WhetstoneformHost {

    // 判断一个浮点值是否为可用实数：NaN 与正负无穷都判脏，
    // 适用条件：进入任何乘除之前先过这道闸，避免脏值传播成 NaN 面积。
    private fun isFiniteReal(x: Double): Boolean = !x.isNaN() && !x.isInfinite()

    // 长度校验：先判脏值再判区间，区间为闭区间，边界值视为合法。
    private fun lengthError(x: Double): Int = when {
        !isFiniteReal(x) -> FORM_ERR_DIRTY
        x < FORM_LENGTH_MIN_MM || x > FORM_LENGTH_MAX_MM -> FORM_ERR_LENGTH
        else -> FORM_ERR_OK
    }

    // 宽度校验：口径与长度一致，独立成码便于登记时定位是哪条边填错。
    private fun widthError(x: Double): Int = when {
        !isFiniteReal(x) -> FORM_ERR_DIRTY
        x < FORM_WIDTH_MIN_MM || x > FORM_WIDTH_MAX_MM -> FORM_ERR_WIDTH
        else -> FORM_ERR_OK
    }

    // 厚度校验：厚度决定可磨耗余量，越界时寿命直接不可估算。
    private fun thicknessError(x: Double): Int = when {
        !isFiniteReal(x) -> FORM_ERR_DIRTY
        x < FORM_THICK_MIN_MM || x > FORM_THICK_MAX_MM -> FORM_ERR_THICKNESS
        else -> FORM_ERR_OK
    }

    // 目数校验：目数驱动磨损率，脏值或越界都不能进除法。
    private fun gritError(x: Double): Int = when {
        !isFiniteReal(x) -> FORM_ERR_DIRTY
        x < FORM_GRIT_MIN || x > FORM_GRIT_MAX -> FORM_ERR_GRIT
        else -> FORM_ERR_OK
    }

    // 有效磨面面积：长乘宽，不扣边角余量；
    // 为什么不扣边：登记尺寸本身就是可用磨面尺寸，扣边会重复折损。
    private fun computeArea(lengthMm: Double, widthMm: Double): Double =
        lengthMm * widthMm

    // 预计寿命（磨削次数）：可磨耗厚度 / 单次磨损率，向下取整。
    // 适用条件：厚度已合法；可磨耗厚度小于等于保底厚度时寿命记 0。
    private fun computeLifespan(thicknessMm: Double, gritMesh: Double): Long {
        // 可磨耗余量：总厚度减去保底厚度，保底下的部分不再计入寿命。
        val usableMm = thicknessMm - FORM_RESERVE_THICK_MM
        // 余量不足：磨石已接近报废面，可磨次数记 0，不做负数寿命。
        if (usableMm <= 0.0) return 0L
        // 单次磨损率：目数越高颗粒越细，每次磨掉的石料越薄。
        val wearPerGrind = FORM_WEAR_BASE_MM / gritMesh
        // 除零兜底：磨损率非正说明目数异常，虽已在前面拦截，这里再保一次。
        if (wearPerGrind <= 0.0) return 0L
        // 寿命取下界整数次，余量不足以支撑一次完整磨削时不计入寿命。
        val grinds = (usableMm / wearPerGrind).toLong()
        return if (grinds < 0L) 0L else grinds
    }

    // 需水量：基础水量随磨面面积走，再按厚度与目数微调。
    // 为什么厚度要进公式：厚石蓄热多，单次磨削带走近料更多，需要更多水降温。
    private fun computeWater(
        areaMm2: Double,
        thicknessMm: Double,
        gritMesh: Double
    ): Double {
        // 厚度修正项：以 10 毫米为基准厚度，厚于此加水，薄于此减量。
        val thicknessFactor = thicknessMm / 10.0
        // 目数修正项：细磨 slurry 更细更易干结，比粗磨多留一成上下的水。
        val gritFactor = 1.0 + gritMesh / FORM_GRIT_MAX
        // 三项相乘得毫升数，面积非正（理论上不会）时回落为 0，不输出负水量。
        val raw = areaMm2 * FORM_WATER_UNIT_ML_PER_MM2 * thicknessFactor * gritFactor
        return if (raw.isFinite() && raw > 0.0) raw else 0.0
    }

    // 零值兜底结果：任何错误分支都返回同一个结构，字段为安全零值。
    private fun fallback(errorCode: Int, note: String): FormResult =
        FormResult(
            areaMm2 = 0.0,
            lifespanGrinds = 0L,
            waterNeedMl = 0.0,
            errorCode = errorCode,
            note = note
        )

    /**
     * 评定一块磨石的形制。
     * 校验顺序：脏值 → 长 → 宽 → 厚 → 目数；任一项不合法即返回该错误码，
     * 后续算式不再执行，保证越界输入不会触发除零或无穷结果。
     */
    fun assess(input: FormInput): FormResult {
        // 先拦脏值：四项任一为 NaN/无穷都归 FORM_ERR_DIRTY，避免逐项报重复错。
        val dirty = listOf(input.lengthMm, input.widthMm, input.thicknessMm, input.gritMesh)
            .any { !isFiniteReal(it) }
        if (dirty) return fallback(FORM_ERR_DIRTY, "输入含 NaN 或无穷大，未参与评定")

        // 长度不合法：面积无从谈起，直接回退。
        val lenErr = lengthError(input.lengthMm)
        if (lenErr != FORM_ERR_OK) return fallback(lenErr, "磨石长度越界：${input.lengthMm}")

        // 宽度不合法：同长度口径回退。
        val widErr = widthError(input.widthMm)
        if (widErr != FORM_ERR_OK) return fallback(widErr, "磨石宽度越界：${input.widthMm}")

        // 厚度不合法：寿命与水量修正都依赖厚度，回退。
        val thickErr = thicknessError(input.thicknessMm)
        if (thickErr != FORM_ERR_OK) return fallback(thickErr, "磨石厚度越界：${input.thicknessMm}")

        // 目数不合法：磨损率不可信，回退。
        val gritErr = gritError(input.gritMesh)
        if (gritErr != FORM_ERR_OK) return fallback(gritErr, "磨料目数越界：${input.gritMesh}")

        // 四项全合法：依次算面积、寿命、需水量，三者互不覆盖对方的失败兜底。
        val area = computeArea(input.lengthMm, input.widthMm)
        val lifespan = computeLifespan(input.thicknessMm, input.gritMesh)
        val water = computeWater(area, input.thicknessMm, input.gritMesh)
        return FormResult(
            areaMm2 = area,
            lifespanGrinds = lifespan,
            waterNeedMl = water,
            errorCode = FORM_ERR_OK,
            note = "形制评定完成"
        )
    }

    // 便捷重载：直接传四个数构造输入，省去调用方写数据类。
    fun assess(
        lengthMm: Double,
        widthMm: Double,
        thicknessMm: Double,
        gritMesh: Double
    ): FormResult = assess(FormInput(lengthMm, widthMm, thicknessMm, gritMesh))

    // 复核入口：对已评定结果再算一遍，结果必须一致；
    // 为什么需要：形制算法要幂等，重复评定不得因为内部状态漂移而变值。
    fun recheck(input: FormInput): FormResult = assess(input)

    // 单次磨损率公开入口：目数合法时返回毫米/次，非法目数回 0，
    // 适用条件：工艺台账需要单列磨损率时调用，不再重复造算式。
    fun wearPerGrind(gritMesh: Double): Double {
        if (!isFiniteReal(gritMesh) || gritMesh < FORM_GRIT_MIN || gritMesh > FORM_GRIT_MAX) {
            return 0.0
        }
        val rate = FORM_WEAR_BASE_MM / gritMesh
        return if (rate > 0.0) rate else 0.0
    }

    // 净磨面：长宽各扣两侧握持边，扣完非正回 0，避免出现负面积。
    fun netArea(lengthMm: Double, widthMm: Double): Double {
        val netLength = lengthMm - 2.0 * FORM_HANDLING_EDGE_MM
        val netWidth = widthMm - 2.0 * FORM_HANDLING_EDGE_MM
        if (netLength <= 0.0 || netWidth <= 0.0) return 0.0
        return netLength * netWidth
    }

    // 按磨面总面积分尺寸档：小 / 中 / 大，边界值归入较大一档。
    fun gradeOf(areaMm2: Double): FormSizeGrade = when {
        areaMm2 <= FORM_AREA_SMALL_MAX -> FormSizeGrade.SMALL
        areaMm2 <= FORM_AREA_MEDIUM_MAX -> FormSizeGrade.MEDIUM
        else -> FormSizeGrade.LARGE
    }

    // 推荐按压压力：厚石支承稳可加压，薄石减压力防崩；以基准压力按厚度比例修正。
    fun suggestedPressure(thicknessMm: Double): Double {
        if (!isFiniteReal(thicknessMm) || thicknessMm <= 0.0) return 0.0
        val factor = thicknessMm / 10.0
        val pressure = FORM_BASE_PRESSURE_N * factor
        return if (pressure.isFinite() && pressure > 0.0) pressure else 0.0
    }

    // 形制建议组合入口：合法输入才给建议，错误件回空建议口径由上层按错误码分流。
    fun advise(input: FormInput): FormAdvice {
        val assessed = assess(input)
        val grade = gradeOf(assessed.areaMm2)
        val net = netArea(input.lengthMm, input.widthMm)
        val pressure = suggestedPressure(input.thicknessMm)
        return FormAdvice(
            grade = grade,
            netAreaMm2 = net,
            handlingEdgeMm = FORM_HANDLING_EDGE_MM,
            suggestedPressureN = pressure,
            note = if (assessed.errorCode == FORM_ERR_OK) "形制建议生成" else "输入未通过评定，建议仅供参考"
        )
    }

    // 寿命换算工时：磨削次数除以每分钟磨次；磨速非正回 0，不除零。
    fun lifespanInMinutes(lifespanGrinds: Long, grindsPerMinute: Double): Double {
        if (lifespanGrinds <= 0L) return 0.0
        if (!isFiniteReal(grindsPerMinute) || grindsPerMinute <= 0.0) return 0.0
        val minutes = lifespanGrinds.toDouble() / grindsPerMinute
        return if (minutes.isFinite() && minutes > 0.0) minutes else 0.0
    }

    // 错误码转说明文案：上层展示用，未知码归为未知错误，不抛异常。
    fun describeErrorCode(code: Int): String = when (code) {
        FORM_ERR_OK -> "评定通过"
        FORM_ERR_DIRTY -> "输入含脏值"
        FORM_ERR_LENGTH -> "长度越界"
        FORM_ERR_WIDTH -> "宽度越界"
        FORM_ERR_THICKNESS -> "厚度越界"
        FORM_ERR_GRIT -> "目数越界"
        else -> "未知错误码"
    }

    // 批量评定：逐条走同一校验链，顺序与输入一致；空列表返回空表。
    fun assessBatch(inputs: List<FormInput>): List<FormResult> =
        inputs.map { assess(it) }
}
