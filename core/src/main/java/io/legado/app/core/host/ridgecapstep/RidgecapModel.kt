package io.legado.app.core.host.ridgecapstep

/**
 * 铺瓦分阶（瓦作—铺瓦阶）的数据模型。
 *
 * 五阶工序：分中 → 铺底瓦 → 铺筒瓦 → 扣脊 → 勾缝。
 * 坡角决定落在哪一档施工难度，档级只影响加固措施与工时系数，不删减工序。
 */

/** 铺瓦五道工序，顺序即施工先后，枚举自带中文名与工序说明。 */
enum class RidgeStep(val label: String, val note: String) {
    CENTER_MARK("分中", "在脊线与檐口弹出中线，确定垄位对称起点"),
    LAY_UNDERTILE("铺底瓦", "自檐口向脊底顺坡铺板瓦，俯仰搭接排齐"),
    LAY_CAP_TILE("铺筒瓦", "在底瓦垄上扣筒瓦，缝口对齐垄距"),
    RIDGE_CAP("扣脊", "脊线处安脊瓦与脊兽，封住两坡交汇"),
    GROUT("勾缝", "瓦垄与脊缝勾灰浆，密实防漏")
}

/**
 * 坡角四档。
 * 边界归属写死为“就高不就低”：达到某档下限即归入该档。
 * 理由：坡角一旦达到档界，防滑、坐浆等加固措施就应按高阶执行，
 * 若把边界值留在低阶，施工口径会漏做防护，故边界值归高阶。
 *
 * @param effortCoeff 工时系数：坡越陡，同垄位用工越多，用于排程估算
 * @param hoursPerRidge 每道垄基础用工（工时），随档级递增，供估工
 */
enum class RidgeGrade(
    val label: String,
    val lowerBound: Double,
    val upperBound: Double,
    val effortCoeff: Double,
    val hoursPerRidge: Double
) {
    /** 缓坡：[0, 15) 度，常规坐浆即可，工时系数 1.0，每垄 0.08 工。 */
    GENTLE("缓坡档", 0.0, 15.0, 1.0, 0.08),

    /** 中坡：[15, 30) 度，底瓦座浆加厚，工时系数 1.15，每垄 0.10 工。 */
    MEDIUM("中坡档", 15.0, 30.0, 1.15, 0.10),

    /** 陡坡：[30, 45) 度，筒瓦加防滑座钉，工时系数 1.30，每垄 0.13 工。 */
    STEEP("陡坡档", 30.0, 45.0, 1.30, 0.13),

    /** 极陡坡：[45, 上限) 度，瓦件全数拴牢并增设防滑网，工时系数 1.50，每垄 0.16 工。 */
    PRECIPITOUS("极陡坡档", 45.0, RidgecapConst.MAX_ANGLE_DEG, 1.50, 0.16)
}

/** 分阶错误码，口径同屋面形制：越界落错误码，不抛异常。 */
enum class RidgecapErr {
    OK,
    ERR_ANGLE,
    ERR_RIDGE,
    ERR_NAN
}

/** 分阶计算入参。 */
data class RidgecapStepInput(
    val angleDeg: Double,
    val ridgeCount: Int
)

/**
 * 分阶结果。
 * @param grade 落档结果
 * @param steps 五道工序（恒为完整五阶，不按档删减）
 * @param reinforcement 是否需要陡坡加固措施
 * @param boundaryHit 坡角是否恰好落在某条档界上
 * @param effortCoeff 本档工时系数，供排程估算用工
 * @param estimatedManHours 估算用工（工时）= 垄数 × 每垄基础工 × 工时系数
 * @param stepMinutes 五阶标准节拍合计（分钟），与屋面规模无关
 * @param checklist 本档附加注意事项清单，随档级生成
 * @param err 错误码
 * @param message 落档与加固说明
 */
data class RidgecapStepResult(
    val grade: RidgeGrade,
    val steps: List<RidgeStep>,
    val reinforcement: Boolean,
    val boundaryHit: Boolean,
    val effortCoeff: Double,
    val estimatedManHours: Double,
    val stepMinutes: Int,
    val checklist: List<String>,
    val err: RidgecapErr,
    val message: String
) {
    val isValid: Boolean
        get() = err == RidgecapErr.OK
}

/** 分阶工艺常量与边界判定工具。 */
object RidgecapConst {

    /** 坡角上限（度），与屋面形制口径一致；超过即不属常规坡屋面。 */
    const val MAX_ANGLE_DEG: Double = 89.5

    /** 档界一：15 度，归属中坡档（高阶）。 */
    const val BOUND_MEDIUM: Double = 15.0

    /** 档界二：30 度，归属陡坡档（高阶）。 */
    const val BOUND_STEEP: Double = 30.0

    /** 档界三：45 度，归属极陡坡档（高阶）。 */
    const val BOUND_PRECIP: Double = 45.0

    /** 全部工序的固定顺序，任何一档都按此排程。 */
    val FULL_STEPS: List<RidgeStep> = listOf(
        RidgeStep.CENTER_MARK,
        RidgeStep.LAY_UNDERTILE,
        RidgeStep.LAY_CAP_TILE,
        RidgeStep.RIDGE_CAP,
        RidgeStep.GROUT
    )

    /**
     * 各道工序标准节拍（分钟）。
     * 为什么按工序给节拍：排程表先列工序先后，再按垄位乘用工；
     * 工序节拍固定，档级难度只走工时系数，两套口径不混在一起。
     */
    val STEP_STANDARD_MINUTES: Map<RidgeStep, Int> = mapOf(
        RidgeStep.CENTER_MARK to 10,
        RidgeStep.LAY_UNDERTILE to 25,
        RidgeStep.LAY_CAP_TILE to 25,
        RidgeStep.RIDGE_CAP to 15,
        RidgeStep.GROUT to 20
    )
}

/** 档界判定纯函数，Host 与测试共用同一份归属口径。 */
object RidgecapGuard {

    /** 坡角为 NaN 先拦；垄数是整数类型，不存在 NaN，只需在 Host 判负。 */
    fun hasNaN(input: RidgecapStepInput): Boolean =
        input.angleDeg.isNaN()

    /** 坡角合法区间 [0, 上限)。 */
    fun angleInRange(angleDeg: Double): Boolean =
        angleDeg >= 0.0 && angleDeg < RidgecapConst.MAX_ANGLE_DEG

    /**
     * 落档判定。
     * 边界值归属：15.0 → MEDIUM，30.0 → STEEP，45.0 → PRECIPITOUS。
     * 写法上用“小于下界才降档”，因此等于下界时自然落到高阶分支。
     */
    fun gradeOf(angleDeg: Double): RidgeGrade = when {
        angleDeg < RidgecapConst.BOUND_MEDIUM -> RidgeGrade.GENTLE
        angleDeg < RidgecapConst.BOUND_STEEP -> RidgeGrade.MEDIUM
        angleDeg < RidgecapConst.BOUND_PRECIP -> RidgeGrade.STEEP
        else -> RidgeGrade.PRECIPITOUS
    }

    /** 是否恰好命中档界；浮点按三个常量逐一比较，命中即记边界工况。 */
    fun isBoundary(angleDeg: Double): Boolean =
        angleDeg == RidgecapConst.BOUND_MEDIUM ||
            angleDeg == RidgecapConst.BOUND_STEEP ||
            angleDeg == RidgecapConst.BOUND_PRECIP

    /** 陡坡与极陡坡需要加固；缓、中两档按常规坐浆。 */
    fun needsReinforcement(grade: RidgeGrade): Boolean =
        grade == RidgeGrade.STEEP || grade == RidgeGrade.PRECIPITOUS

    /**
     * 估算用工：垄数 × 每垄基础工 × 档级工时系数。
     * 为什么先乘基础工再乘系数：基础工随垄位线性增长，系数只体现难度上浮，
     * 两条口径分开，换档级时不会把垄数基数也放大。
     */
    fun estimateHours(ridgeCount: Int, grade: RidgeGrade): Double =
        ridgeCount.coerceAtLeast(0) * grade.hoursPerRidge * grade.effortCoeff

    /** 五阶标准节拍合计：遍历固定工序表求和，缺工序按 0 计。 */
    fun standardMinutes(): Int =
        RidgecapConst.FULL_STEPS.sumOf { RidgecapConst.STEP_STANDARD_MINUTES[it] ?: 0 }

    /** 是否陡坡及以上：供排程把高危屋面单独抽组，口径与加固判定一致。 */
    fun isSteep(grade: RidgeGrade): Boolean =
        grade == RidgeGrade.STEEP || grade == RidgeGrade.PRECIPITOUS

    /** 各档附加注意事项：低档只列常规项，高档追加防滑与拴牢条目。 */
    fun checklistFor(grade: RidgeGrade): List<String> = when (grade) {
        RidgeGrade.GENTLE -> listOf("底瓦座浆饱满", "檐口瓦头封齐")
        RidgeGrade.MEDIUM -> listOf("底瓦座浆加厚", "垄口随铺随勾")
        RidgeGrade.STEEP -> listOf("筒瓦加防滑座钉", "底瓦逐垄坐浆", "雨后复查溜瓦")
        RidgeGrade.PRECIPITOUS -> listOf("瓦件全数拴牢", "增设防滑网", "每日收工清场", "雨后复查溜瓦")
    }
}
