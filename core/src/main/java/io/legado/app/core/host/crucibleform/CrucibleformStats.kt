package io.legado.app.core.host.crucibleform

/**
 * 熔铸配比统计画像：跨多轮累计，出参为只读快照。
 * 为什么把统计从 Host 回执里拆出来：单次回执回答“这一炉”，统计画像回答“这一批炉次”，
 * 两层职责分开，Host 保持纯函数，累计器独立可单测。
 */
data class CrucibleformStats(
    /** 累计计算轮次：每调一次 compute 记一轮，含合法与非法。 */
    val rounds: Int,

    /** 合法轮次：错误码为 OK 的回执条数。 */
    val validRounds: Int,

    /** 非法轮次：错误码非 OK 的回执条数。 */
    val invalidRounds: Int,

    /** 合法轮熔铜量累计，单位千克；非法轮零值不计入抬升。 */
    val massSumKg: Double,

    /** 合法轮炉温峰值累计，单位摄氏度。 */
    val tempSumC: Double,

    /** 合法轮变形量累计，无量纲。 */
    val deformSum: Double,

    /** 单轮最高熔铜量，单位千克；无合法轮时为 0.0。 */
    val massMaxKg: Double,

    /** 达到封顶温度的轮次：用于判断鼓风是否长期贴着上限运行。 */
    val cappedTempRounds: Int,

    /** 合法但变形量为零的轮次：多为砧面为零，单列便于排查工装问题。 */
    val zeroDeformRounds: Int,

    /** 错误码分档计数：按坏参类型归类，便于上层定位输入质量问题。 */
    val errorBreakdown: Map<FormErrorCode, Int>,

    /** 温区分档计数：看批次落在哪种锻打温区，辅助安排工序节奏。 */
    val bandBreakdown: Map<FormTempBand, Int>
) {
    companion object {
        /** 空画像：尚未记录任何轮次时的确定初值，字段永不为 null。 */
        val Empty: CrucibleformStats = CrucibleformStats(
            rounds = 0,
            validRounds = 0,
            invalidRounds = 0,
            massSumKg = 0.0,
            tempSumC = 0.0,
            deformSum = 0.0,
            massMaxKg = 0.0,
            cappedTempRounds = 0,
            zeroDeformRounds = 0,
            errorBreakdown = emptyMap(),
            bandBreakdown = emptyMap()
        )

        /** 由累计器内部状态拼装快照；Map 拷贝为不可变，避免外部改动画出累计器。 */
        fun snapshot(
            rounds: Int,
            validRounds: Int,
            invalidRounds: Int,
            massSumKg: Double,
            tempSumC: Double,
            deformSum: Double,
            massMaxKg: Double,
            cappedTempRounds: Int,
            zeroDeformRounds: Int,
            errorBreakdown: Map<FormErrorCode, Int>,
            bandBreakdown: Map<FormTempBand, Int>
        ): CrucibleformStats = CrucibleformStats(
            rounds = rounds,
            validRounds = validRounds,
            invalidRounds = invalidRounds,
            massSumKg = massSumKg,
            tempSumC = tempSumC,
            deformSum = deformSum,
            massMaxKg = massMaxKg,
            cappedTempRounds = cappedTempRounds,
            zeroDeformRounds = zeroDeformRounds,
            errorBreakdown = errorBreakdown.toMap(),
            bandBreakdown = bandBreakdown.toMap()
        )
    }

    /** 平均熔铜量：合法轮为分母；无合法轮时回退 0.0，不做除零。 */
    val avgMassKg: Double
        get() = if (validRounds == 0) 0.0 else massSumKg / validRounds

    /** 平均炉温峰值：口径同平均熔铜量，只摊到合法轮上。 */
    val avgTempC: Double
        get() = if (validRounds == 0) 0.0 else tempSumC / validRounds

    /** 合法占比：非法轮不计入配比结论，上层可据此判断批次输入是否可靠。 */
    val validRatio: Double
        get() = if (rounds == 0) 0.0 else validRounds.toDouble() / rounds
}

/**
 * 累计器：逐轮回执喂入，内部可变状态，对外只出只读快照。
 * 为什么内部用可变 Map：累计是增量过程，每条回执只改一个计数；快照时再拷贝成不可变画像。
 */
class CrucibleformStatsRecorder {

    private var rounds: Int = 0
    private var validRounds: Int = 0
    private var invalidRounds: Int = 0
    private var massSumKg: Double = 0.0
    private var tempSumC: Double = 0.0
    private var deformSum: Double = 0.0
    private var massMaxKg: Double = 0.0
    private var cappedTempRounds: Int = 0
    private var zeroDeformRounds: Int = 0
    private val errorBreakdown: MutableMap<FormErrorCode, Int> = mutableMapOf()
    private val bandBreakdown: MutableMap<FormTempBand, Int> = mutableMapOf()

    /**
     * 记录一轮回执。
     * 为什么封顶轮次单独计数：封顶是“温度到上限”而非错误，仍归合法轮，但需要在画像里单列，
     * 否则平均温度会掩盖鼓风贴着上限运行的情况。
     */
    fun record(result: FormResult) {
        rounds += 1
        val code = result.errorCode
        if (code == FormErrorCode.OK) {
            validRounds += 1
            massSumKg += result.copperMassKg
            tempSumC += result.peakTempC
            deformSum += result.deformationPerBlow
            if (result.copperMassKg > massMaxKg) massMaxKg = result.copperMassKg
            if (result.peakTempC >= FormConstants.DEFAULT.tempCapC) cappedTempRounds += 1
            val band = bandOf(result.peakTempC)
            bandBreakdown[band] = (bandBreakdown[band] ?: 0) + 1
            if (result.deformationPerBlow <= 0.0) zeroDeformRounds += 1
        } else {
            invalidRounds += 1
        }
        val prior = errorBreakdown[code] ?: 0
        errorBreakdown[code] = prior + 1
    }

    /** 温区归类：阈值与 Host 保持一致，统计侧不另立口径，避免同一炉次两边分档打架。 */
    private fun bandOf(tempC: Double): FormTempBand = when {
        tempC < 1120.0 -> FormTempBand.AT_MELT
        tempC < 1250.0 -> FormTempBand.WARM
        else -> FormTempBand.HOT
    }

    /** 出快照：把内部可变状态拷成 [CrucibleformStats]，之后再记录不影响旧快照。 */
    fun snapshot(): CrucibleformStats = CrucibleformStats.snapshot(
        rounds = rounds,
        validRounds = validRounds,
        invalidRounds = invalidRounds,
        massSumKg = massSumKg,
        tempSumC = tempSumC,
        deformSum = deformSum,
        massMaxKg = massMaxKg,
        cappedTempRounds = cappedTempRounds,
        zeroDeformRounds = zeroDeformRounds,
        errorBreakdown = errorBreakdown,
        bandBreakdown = bandBreakdown
    )
}
