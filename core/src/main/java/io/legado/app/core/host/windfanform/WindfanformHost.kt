package io.legado.app.core.host.windfanform

import kotlin.math.PI

// 宿主：形制测算 + 累计计数；任何入参分支都返回确定报告，不抛异常、不留 null，除法前先守分母
class WindfanformHost {

    // 当前报告与累计计数：空态用默认报告占位，计数从零起算
    private var report: FanReport = emptyReport()
    private var inspectCount: Int = 0
    private var validCount: Int = 0
    private var invalidCount: Int = 0
    private var capacityTotal: Double = 0.0
    private var breezeCount: Int = 0
    private var gentleCount: Int = 0
    private var strongCount: Int = 0
    private var galeCount: Int = 0

    fun report(): FanReport = report

    fun stats(): WindfanformStats = report.toStats(
        inspectCount = inspectCount,
        validCount = validCount,
        invalidCount = invalidCount,
        capacityTotal = capacityTotal,
        breezeCount = breezeCount,
        gentleCount = gentleCount,
        strongCount = strongCount,
        galeCount = galeCount,
    )

    fun dispatch(action: WindfanformAction): FanReport = when (action) {
        is WindfanformAction.Inspect -> inspect(action.spec)
        WindfanformAction.Reset -> reset()
    }

    // 主入口：先校验三件入参，校验通过再按工艺公式连算；越界直接回退零值报告
    fun inspect(spec: FanSpec): FanReport {
        inspectCount += 1
        val check = validate(spec)
        val error = firstError(check)
        val next = if (error == FormError.OK) {
            compute(spec)
        } else {
            FanReport(
                diameterM = spec.diameterM,
                speedRpm = spec.speedRpm,
                ductAreaM2 = spec.ductAreaM2,
                tipSpeed = 0.0,
                windSpeed = 0.0,
                airflowM3s = 0.0,
                liftCapacityKgS = 0.0,
                circumferenceM = 0.0,
                grade = FormGrade.BREEZE,
                error = error,
            )
        }
        if (next.valid) {
            validCount += 1
            capacityTotal += next.liftCapacityKgS
            countGrade(next.grade)
        } else {
            invalidCount += 1
        }
        report = next
        return next
    }

    // 校验顺序：先查非有限值（NaN、无穷都在此拦下，避免参与比较与除法），再逐项查上下界
    private fun validate(spec: FanSpec): FieldCheck {
        val diameter = checkDiameter(spec.diameterM)
        val speed = checkSpeed(spec.speedRpm)
        val area = checkArea(spec.ductAreaM2)
        return FieldCheck(diameter = diameter, speed = speed, area = area)
    }

    // 直径：必须有限、为正、且落在扇叶可加工区间内；零与负都归越界，不做除零兜底
    private fun checkDiameter(value: Double): FormError = when {
        !value.isFinite() -> FormError.NON_FINITE
        value < DIAMETER_MIN || value > DIAMETER_MAX -> FormError.DIAMETER_OUT_OF_RANGE
        else -> FormError.OK
    }

    // 转速：必须有限、达到最低转动门槛、不超出机械上限；零转速归入越界，由兜底模块另案处置
    private fun checkSpeed(value: Double): FormError = when {
        !value.isFinite() -> FormError.NON_FINITE
        value < SPEED_MIN || value > SPEED_MAX -> FormError.SPEED_OUT_OF_RANGE
        else -> FormError.OK
    }

    // 截面：必须有限、大于最小风道开度、不超出机身宽度上限；截面为零会让风量除式失义，故拦下
    private fun checkArea(value: Double): FormError = when {
        !value.isFinite() -> FormError.NON_FINITE
        value < AREA_MIN || value > AREA_MAX -> FormError.AREA_OUT_OF_RANGE
        else -> FormError.OK
    }

    // 取首个非 OK 码：校验顺序与字段书写顺序一致，同一入参多错时只报最先一项，避免码值堆叠
    private fun firstError(check: FieldCheck): FormError = when {
        check.diameter != FormError.OK -> check.diameter
        check.speed != FormError.OK -> check.speed
        check.area != FormError.OK -> check.area
        else -> FormError.OK
    }

    // 工艺计算三连：叶尖线速度 → 出口风速折减 → 风量 → 扬谷能力，另记叶轮周长与风力档位
    private fun compute(spec: FanSpec): FanReport {
        // 叶轮周长 = π·D：供注记核对扇叶扫过的圆径，不参与产能公式
        val circumference = PI * spec.diameterM
        // 叶尖线速度 u = π·D·n/60：直径乘周长系数再把转/分换成转/秒，分母 60 为常量不会为零
        val tipSpeed = PI * spec.diameterM * spec.speedRpm / 60.0
        // 出口风速按滑流系数折减：扇叶推出的气流经叶间空隙与风道阻力损耗，实际出口小于叶尖速度
        val windSpeed = SLIP_FACTOR * tipSpeed
        // 风量 Q = v·A：风速乘风道截面；截面已在上一步校验为正，此处乘法不会得负风量
        val airflow = windSpeed * spec.ductAreaM2
        // 扬谷能力：风量携空气密度与托谷系数折算成每秒可托起的谷粒质量，仅作扇车工艺估算
        val liftCapacity = airflow * AIR_DENSITY * LIFT_FACTOR
        val grade = gradeOf(windSpeed)
        return FanReport(
            diameterM = spec.diameterM,
            speedRpm = spec.speedRpm,
            ductAreaM2 = spec.ductAreaM2,
            tipSpeed = tipSpeed,
            windSpeed = windSpeed,
            airflowM3s = airflow,
            liftCapacityKgS = liftCapacity,
            circumferenceM = circumference,
            grade = grade,
            error = FormError.OK,
        )
    }

    // 风力落档：四档按出口风速切分，边界值归入较高一档，与分阶模块的左闭右开口径保持一致
    private fun gradeOf(windSpeed: Double): FormGrade = when {
        windSpeed < GENTLE_LOWER -> FormGrade.BREEZE
        windSpeed < STRONG_LOWER -> FormGrade.GENTLE
        windSpeed < GALE_LOWER -> FormGrade.STRONG
        else -> FormGrade.GALE
    }

    // 档位计数：四档各留一份，统计件直接取用，不在读取时再汇总
    private fun countGrade(grade: FormGrade) {
        when (grade) {
            FormGrade.BREEZE -> breezeCount += 1
            FormGrade.GENTLE -> gentleCount += 1
            FormGrade.STRONG -> strongCount += 1
            FormGrade.GALE -> galeCount += 1
        }
    }

    private fun reset(): FanReport {
        report = emptyReport()
        inspectCount = 0
        validCount = 0
        invalidCount = 0
        capacityTotal = 0.0
        breezeCount = 0
        gentleCount = 0
        strongCount = 0
        galeCount = 0
        return report
    }

    // 空态报告：数值全零、错误码留 NON_FINITE 占位；统计件据此给出 valid=false 的空态口径
    private fun emptyReport(): FanReport = FanReport(
        diameterM = 0.0,
        speedRpm = 0.0,
        ductAreaM2 = 0.0,
        tipSpeed = 0.0,
        windSpeed = 0.0,
        airflowM3s = 0.0,
        liftCapacityKgS = 0.0,
        circumferenceM = 0.0,
        grade = FormGrade.BREEZE,
        error = FormError.NON_FINITE,
    )

    companion object {
        // 空气密度取常温常压估值 1.2 kg/m³；滑流系数 0.55 为老式木制扇叶的经验折减
        const val AIR_DENSITY = 1.2
        const val SLIP_FACTOR = 0.55
        // 托谷系数：单位体积气流每秒可托谷的质量比，按扬谷工艺注记取经验小值
        const val LIFT_FACTOR = 0.12
        // 形制上下界：直径 0.05–5.0 米；转速 1–3000 转/分；截面 0.001–2.0 平方米
        const val DIAMETER_MIN = 0.05
        const val DIAMETER_MAX = 5.0
        const val SPEED_MIN = 1.0
        const val SPEED_MAX = 3000.0
        const val AREA_MIN = 0.001
        const val AREA_MAX = 2.0
        // 风力档位边界（米/秒）：微风 <2；和顺 2–4；劲吹 4–6；狂风 ≥6
        const val GENTLE_LOWER = 2.0
        const val STRONG_LOWER = 4.0
        const val GALE_LOWER = 6.0
    }
}
