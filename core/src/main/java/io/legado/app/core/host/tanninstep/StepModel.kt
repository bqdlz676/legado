package io.legado.app.core.host.tanninstep

// 鞣制分阶模块（tanninstep）：把一批皮张按鞣剂浓度落到五道工序阶，
// 并给出每阶工时进度的史注口径估算。只做注记分层，不接真实车间排产。
// 分层：Model 承载阶目目录、入参与结果；Host 做落阶判定；Stats 做分布汇总。

/** 工序阶目：顺序即工艺先后，工时为作坊经验时长（小时）。 */
enum class StepStage(
    val code: String,
    val title: String,
    val durationHours: Double,
    val tierLabel: String
) {
    SOAKING("S1", "浸水", 12.0, "淡液"),
    DEHAIRING("S2", "脱毛", 6.0, "薄液"),
    LIMING("S3", "浸灰", 24.0, "灰液"),
    TANNING("S4", "鞣制", 48.0, "酽液"),
    FINISHING("S5", "整饰", 8.0, "封涂")
}

/** 落阶与进度校验错误码；越界带码留档，不抛异常。 */
enum class StepCode {
    OK,                    // 浓度与工时均可用于落阶
    CONCENTRATION_NAN,     // 浓度非有限数，无法比较边界
    HOURS_NAN,             // 工时非有限数，进度无法计算
    CONCENTRATION_NEGATIVE,// 浓度为负，化学上不成立
    HOURS_NEGATIVE         // 工时为负，时序上不成立
}

/** 原始入参：鞣剂浓度 g/L，已耗工时 h。 */
data class StepInput(
    val concentrationGL: Double,
    val elapsedHours: Double
)

/** 落阶结果：边界区间、归属规则、进度与余量全部落确定值；非法样本数值归零。 */
data class StepModel(
    val input: StepInput,
    val code: StepCode,
    val stage: StepStage,
    val lowerBoundGL: Double,
    val upperBoundGL: Double,
    val boundaryRule: String,
    val progress: Double,
    val remainingHours: Double,
    val note: String
) {
    /** 落阶是否有效：只有 OK 码下进度与阶目才允许下游引用。 */
    val usable: Boolean get() = code == StepCode.OK

    companion object {
        /** 非法样本工厂：阶目退回首阶占位，数值归零，规则文案保留备查。 */
        fun invalid(input: StepInput, code: StepCode, note: String): StepModel = StepModel(
            input,
            code,
            StepStage.SOAKING,
            0.0,
            0.0,
            StepConstants.BOUNDARY_RULE,
            0.0,
            0.0,
            note
        )

        /** 合法样本工厂：打包阶目、区间与进度。 */
        fun valid(
            input: StepInput,
            stage: StepStage,
            lower: Double,
            upper: Double,
            progress: Double,
            remaining: Double,
            note: String
        ): StepModel = StepModel(
            input,
            StepCode.OK,
            stage,
            lower,
            upper,
            StepConstants.BOUNDARY_RULE,
            progress,
            remaining,
            note
        )
    }
}

/** 分阶常数：四条浓度边界把浓度轴切成五阶；边界归属规则在此写死。 */
object StepConstants {
    // 四档浓度边界 g/L：2.0 / 8.0 / 20.0 / 60.0，对应作坊淡、薄、灰、酽的经验分界。
    const val BOUNDARY_1: Double = 2.0
    const val BOUNDARY_2: Double = 8.0
    const val BOUNDARY_3: Double = 20.0
    const val BOUNDARY_4: Double = 60.0

    // 边界归属规则（写死）：恰在边界值归高阶。
    // 理由：浓度达到临界值即视为上一档工艺强度，临界样本从严归档，
    // 避免把刚够上档的皮张误记为低档而低估鞣制程度；
    // 实现上用“达到边界即进入下一阶”的左闭区间比较。
    const val BOUNDARY_RULE: String = "边界值归高阶：浓度等于边界时计入上一阶"

    // 浓度合法区间：低于 0 不成立；高于 200 g/L 视为笔误浓液。
    const val CONC_MIN: Double = 0.0
    const val CONC_MAX: Double = 200.0
}

/** 纯函数落阶与进度工具；Host 与 Stats 共用同一口径。 */
object StepMath {

    /**
     * 按浓度返回阶目序号 0–4。
     * 比较口径：c < B1 归 0；B1 <= c < B2 归 1；依此类推；c >= B4 归 4。
     * 等号落在高阶一侧，与 StepConstants 写死的规则一致。
     */
    fun stageIndex(concentrationGL: Double): Int = when {
        concentrationGL < StepConstants.BOUNDARY_1 -> 0
        concentrationGL < StepConstants.BOUNDARY_2 -> 1
        concentrationGL < StepConstants.BOUNDARY_3 -> 2
        concentrationGL < StepConstants.BOUNDARY_4 -> 3
        else -> 4
    }

    /** 序号转回阶目；越界序号兜底末阶，保证不返回空引用。 */
    fun stageOf(index: Int): StepStage = when (index) {
        0 -> StepStage.SOAKING
        1 -> StepStage.DEHAIRING
        2 -> StepStage.LIMING
        3 -> StepStage.TANNING
        else -> StepStage.FINISHING
    }

    /** 阶目对应的浓度下界：首阶下界记 0，其余取前一条边界。 */
    fun lowerBoundOf(index: Int): Double = when (index) {
        0 -> 0.0
        1 -> StepConstants.BOUNDARY_1
        2 -> StepConstants.BOUNDARY_2
        3 -> StepConstants.BOUNDARY_3
        else -> StepConstants.BOUNDARY_4
    }

    /** 阶目对应的浓度上界：末阶上界记 CONC_MAX，其余取当前边界。 */
    fun upperBoundOf(index: Int): Double = when (index) {
        0 -> StepConstants.BOUNDARY_1
        1 -> StepConstants.BOUNDARY_2
        2 -> StepConstants.BOUNDARY_3
        3 -> StepConstants.BOUNDARY_4
        else -> StepConstants.CONC_MAX
    }

    /** 进度 = 已耗工时 / 阶目时长；夹在 0–1；时长恒正，不存在除零。 */
    fun progress(elapsedHours: Double, durationHours: Double): Double {
        if (!elapsedHours.isFinite() || !durationHours.isFinite()) return 0.0
        if (durationHours <= 0.0) return 0.0
        val raw = elapsedHours / durationHours
        if (raw < 0.0) return 0.0
        if (raw > 1.0) return 1.0
        return raw
    }

    /** 剩余工时 = 阶目时长 − 已耗工时；已超时回落 0，不记负余量。 */
    fun remaining(elapsedHours: Double, durationHours: Double): Double {
        if (!elapsedHours.isFinite() || !durationHours.isFinite()) return 0.0
        val raw = durationHours - elapsedHours
        return if (raw < 0.0) 0.0 else raw
    }

    /** 是否恰好压在某条边界上：用于统计临界样本，归属仍按高阶规则。 */
    fun onBoundary(concentrationGL: Double): Boolean =
        concentrationGL == StepConstants.BOUNDARY_1 ||
            concentrationGL == StepConstants.BOUNDARY_2 ||
            concentrationGL == StepConstants.BOUNDARY_3 ||
            concentrationGL == StepConstants.BOUNDARY_4
}
