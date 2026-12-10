package io.legado.app.core.host.rungfitstep

/**
 * 榫踏分阶模型（rungfitstep）。
 *
 * 口径：把一根竹梃的榫踏工序切为五阶——选竹、校直、开榫、穿档、绑扎；
 * 再按边梃径分四档，给出落阶判定与各档工艺余量。边界值归属写死在本文件，
 * 不靠浮点巧合。
 */

/**
 * 工序五阶：顺序即加工流转顺序，索引 0–4 与车间流转牌一一对应。
 * durationMin 为单件该阶经验工时（分钟），tool 为该阶所用工具，排产时直接取用。
 */
enum class Stage(
    val index: Int,
    val label: String,
    val durationMin: Int,
    val tool: String,
) {

    /** 一阶选竹：挑料、去虫眼、去裂篾。 */
    SelectBamboo(0, "选竹", 20, "篾刀"),

    /** 二阶校直：火烤压直，消除梃身弯翘。 */
    Straighten(1, "校直", 15, "火烤压钳"),

    /** 三阶开榫：在梃上凿踏棍榫眼。 */
    Mortise(2, "开榫", 25, "凿眼"),

    /** 四阶穿档：踏棍入榫、校正平直。 */
    ThreadRung(3, "穿档", 15, "穿档槌"),

    /** 五阶绑扎：梃棍交接处缠篾扎紧。 */
    Lash(4, "绑扎", 20, "缠篾");

    /** 下一阶：末阶返回 null，表示工序已走完。 */
    fun next(): Stage? = when (this) {
        SelectBamboo -> Straighten
        Straighten -> Mortise
        Mortise -> ThreadRung
        ThreadRung -> Lash
        Lash -> null
    }
}

/**
 * 梃径四档：由细到粗，对应不同的开孔深度、绑扎道数、限载与材级。
 * 工艺余量随档递增：梃越粗，榫眼越深、缠篾道数越多、允许荷载越高。
 */
enum class Band(
    val label: String,
    val rank: Int,
    val mortiseDepthMm: Double,
    val lashingTurns: Int,
    val maxLoadKg: Double,
    val materialGrade: String,
) {

    /** 细梃：开孔浅、受力弱，只配轻荷载梯。 */
    Slim("细梃", 0, 6.0, 2, 50.0, "次竹"),

    /** 中等：通用梯主材，开孔与绑扎取常规工艺。 */
    Medium("中等", 1, 8.0, 3, 100.0, "中竹"),

    /** 粗壮：开孔加深，踏棍榫头加粗。 */
    Stout("粗壮", 2, 10.0, 4, 150.0, "老竹"),

    /** 老材重梃：承重力梯，绑扎加密。 */
    Heavy("老材重梃", 3, 12.0, 5, 250.0, "老材"),
}

/** 分阶工艺常量：直径区间与档界均为工艺约定值，越界即判料不适配。 */
object StepCraft {

    /** 梃径下限（毫米）。 */
    const val DIAM_MIN_MM: Double = 10.0

    /** 梃径上限（毫米）。 */
    const val DIAM_MAX_MM: Double = 80.0

    /** 细梃/中档界：20.0 归中档（高阶）。 */
    const val EDGE_LOW_MM: Double = 20.0

    /** 中档/粗档界：30.0 归粗档（高阶）。 */
    const val EDGE_MID_MM: Double = 30.0

    /** 粗档/重梃界：40.0 归重梃（高阶）。 */
    const val EDGE_HIGH_MM: Double = 40.0

    /** 工序阶数：五阶，合法索引闭区间 0–4。 */
    const val STAGE_COUNT: Int = 5

    /** 全序列工时（分钟）：五阶经验工时之和，排产整梯工序时取用。 */
    const val FULL_SEQUENCE_MINUTES: Int = 95
}

/** 错误码字典：0 落阶成功，其余对应校验失败项。 */
object StepErrorCode {

    /** 落阶成功。 */
    const val OK: Int = 0

    /** 梃径含 NaN。 */
    const val HAS_NAN: Int = 1

    /** 梃径非正。 */
    const val DIAM_NOT_POSITIVE: Int = 2

    /** 梃径越界。 */
    const val DIAM_OUT_OF_RANGE: Int = 3

    /** 工序索引越界（不在 0–4）。 */
    const val STAGE_INDEX_OUT_OF_RANGE: Int = 4
}

/**
 * 落阶判定结果。
 * bandLowerMm/bandUpperMm 记录本档闭合/开闭区间，供台账核对边界归属；
 * 工艺余量字段直接取自档级枚举，保证同档同工艺。
 */
data class StepSpec(

    /** 待判梃径（毫米）。 */
    val diameterMm: Double,

    /** 落档结果。 */
    val band: Band,

    /** 档级次序：0 细梃 → 3 重梃，便于档间比较。 */
    val bandRank: Int,

    /** 当前所在工序阶。 */
    val stage: Stage,

    /** 本档直径下界（毫米，含）。 */
    val bandLowerMm: Double,

    /** 本档直径上界（毫米，含上一档下界的归属说明）。 */
    val bandUpperMm: Double,

    /** 榫眼深度（毫米），按档取值。 */
    val mortiseDepthMm: Double,

    /** 绑扎道数，按档取值。 */
    val lashingTurns: Int,

    /** 本档允许荷载（千克）。 */
    val maxLoadKg: Double,

    /** 用材等级注记。 */
    val materialGrade: String,

    /** 当前阶经验工时（分钟）。 */
    val stageDurationMin: Int,

    /** 自当前阶到完工的剩余工时（分钟，含当前阶）。 */
    val remainingMinutes: Int,

    /** 当前阶所用工具。 */
    val stageTool: String,

    /** 下一阶工序名；末阶记“完工”。 */
    val nextStageLabel: String,

    /** 边界归属注记：写明恰在边界值时归哪一档及理由。 */
    val boundaryNote: String,

    /** 错误码：0 表示落阶成功。 */
    val errorCode: Int,
)

/** 宿主状态机：未开工 → 已落阶 / 失败。 */
sealed class StepState {

    /** 未开工。 */
    object Idle : StepState()

    /** 已落阶：档与工序均可交付车间。 */
    data class Assigned(val spec: StepSpec) : StepState()

    /** 失败：带错误码与可读说明，不抛异常。 */
    data class Failed(val code: Int, val message: String) : StepState()
}
