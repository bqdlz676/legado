package io.legado.app.core.host.blowpipestep

/**
 * 琉璃料器·吹制分阶包。
 * 口径：按工艺温度把一次吹制流程切为五阶（配料/熔料/挑料/吹制/退火），
 * 另给退火炉温度四档子边界（保温/缓冷Ⅰ/缓冷Ⅱ/出炉）。
 * 本包只做温度落阶判定，不承接窑温曲线控制与窑变注记。
 */

/** 温度输入；单位摄氏度，原始测量值，合法性由 Host 收口。 */
data class StepInput(val tempC: Double)

/**
 * 分阶判定结果。
 * code 非 0 时阶位落兜底序号 0，名称落“未定”，不抛异常、不返 null。
 */
data class StepResult(
    val code: Int,
    val message: String,
    val stageIndex: Int,
    val stageName: String,
    val annealBandIndex: Int,
    val annealBandName: String,
    val boundaryHit: Boolean,
    val valid: Boolean
)

/** 错误码；整数承载便于跨层对账。 */
enum class StepCode(val code: Int) {
    OK(0),
    ERR_NAN(1),
    ERR_INF(2),
    ERR_TOO_LOW(3),
    ERR_TOO_HIGH(4)
}

/** 吹制五阶；index 固定，排序与统计按 index 取数。 */
enum class StepStage(val index: Int, val label: String) {
    BATCH(0, "配料"),
    MELT(1, "熔料"),
    GATHER(2, "挑料"),
    BLOW(3, "吹制"),
    ANNEAL(4, "退火")
}

/** 退火炉四档；与主阶判定相互独立，只按退火炉温度切片。 */
enum class AnnealBand(val index: Int, val label: String) {
    SOAK(0, "保温"),
    SLOW_COOL_1(1, "缓冷Ⅰ"),
    SLOW_COOL_2(2, "缓冷Ⅱ"),
    READY(3, "出炉")
}

/** 各阶工艺要点注记；只作排程提示，不替工艺师下参数结论。 */
object StageAdvisory {
    fun of(stage: StepStage): String = when (stage) {
        StepStage.BATCH -> "核对料方称量与色料配比"
        StepStage.MELT -> "观察料泡匀化与澄清程度"
        StepStage.GATHER -> "控制挑料团大小与外壁均匀"
        StepStage.BLOW -> "控温延展，壁厚随吹制节奏调整"
        StepStage.ANNEAL -> "缓慢降温，消除器型内应力"
    }
}

/** 退火四档作业提示；与 AnnealBand 一一对应。 */
object BandAdvisory {
    fun of(band: AnnealBand): String = when (band) {
        AnnealBand.SOAK -> "保温均热，缩小器型内外温差"
        AnnealBand.SLOW_COOL_1 -> "初段缓冷，降温速率从严"
        AnnealBand.SLOW_COOL_2 -> "后段缓冷，逐步放宽降温速率"
        AnnealBand.READY -> "出炉前核对器表无骤冷裂纹"
    }
}

/** 边界常量集中收口；接线侧不要在外部复刻一份温度口径。 */
object StepBounds {
    /** 可行温度区间 ℃；下限取绝对零度，上限覆盖极端熔制作业。 */
    const val TEMP_MIN: Double = -273.15
    const val TEMP_MAX: Double = 2000.0
    /** 五阶四道主边界：配料/熔料、熔料/挑料、挑料/吹制、吹制/退火。 */
    const val B_BATCH_MELT: Double = 50.0
    const val B_MELT_GATHER: Double = 1000.0
    const val B_GATHER_BLOW: Double = 1200.0
    const val B_BLOW_ANNEAL: Double = 1450.0
    /** 退火四档三道子边界：保温/缓冷Ⅰ、缓冷Ⅰ/缓冷Ⅱ、缓冷Ⅱ/出炉。 */
    const val B_SOAK_COOL1: Double = 500.0
    const val B_COOL1_COOL2: Double = 350.0
    const val B_COOL2_READY: Double = 150.0
    /** 兜底阶位与档名；仅错误路径使用。 */
    const val FALLBACK_STAGE_INDEX: Int = 0
    const val FALLBACK_BAND_INDEX: Int = 3
    const val FALLBACK_NAME: String = "未定"
}
