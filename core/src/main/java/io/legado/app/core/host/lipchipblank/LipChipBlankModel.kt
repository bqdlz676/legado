package io.legado.app.core.host.lipchipblank

/**
 * 笔洗形制六种兜底注记：每种异常入参都返回确定对象，禁止 null、禁止抛异常。
 * 六类异常：空洗身、零口径、负洗深、参数全 NaN、极巨（超上限）、极微（低于下限）。
 * 兜底对象的派生量统一回退零值，原始异常尺寸留痕在对应字段，便于批次复核。
 */

/** 兜底场景枚举，与六类异常一一对应。 */
enum class BlankCase {
    /** 空洗身：未录入任何形制参数。 */
    EMPTY_BODY,

    /** 零口径：洗口直径为零。 */
    ZERO_MOUTH,

    /** 负洗深：深度为负。 */
    NEGATIVE_DEPTH,

    /** 参数全 NaN：三径均为 NaN。 */
    ALL_NAN,

    /** 极巨：任一尺寸超工艺上限。 */
    OVERSIZE,

    /** 极微：任一尺寸低于工艺下限。 */
    UNDERSIZE
}

/** 兜底错误码；与场景对应，另设 OK 供正常路径复用本模型。 */
enum class BlankErrorCode {
    OK,
    EMPTY_BODY,
    ZERO_MOUTH,
    NEGATIVE_DEPTH,
    ALL_NAN,
    OVERSIZE,
    UNDERSIZE
}

/**
 * 兜底注记确定对象。
 * @param caseCode 命中的兜底场景
 * @param mouth 留痕口径；NaN 入参已清洗为 0.0
 * @param depth 留痕洗深
 * @param belly 留痕腹径
 * @param capacityMl 兜底容水量，恒为 0.0，不参与工艺决策
 * @param rimSlope 兜底坡度，恒为 0.0
 * @param brushCount 兜底可容笔数，恒为 0
 * @param errorCode 兜底错误码
 * @param note 中文说明：本场景为何回退、补录后应重算哪些量
 */
data class LipChipBlank(
    val caseCode: BlankCase,
    val mouth: Double,
    val depth: Double,
    val belly: Double,
    val capacityMl: Double,
    val rimSlope: Double,
    val brushCount: Int,
    val errorCode: BlankErrorCode,
    val note: String
)

/** 兜底参照量程：与形制包口径一致，极巨 / 极微判定对照此表。 */
object BlankSpec {
    const val MOUTH_MAX = 30.0
    const val DEPTH_MAX = 20.0
    const val BELLY_MAX = 40.0
    const val MOUTH_MIN = 0.5
    const val DEPTH_MIN = 0.5
    const val BELLY_MIN = 0.5
}

/** 各兜底场景的留痕默认尺寸；集中登记，工厂方法与通用构造共用同一套默认值。 */
object BlankDefaults {
    fun mouthOf(case: BlankCase): Double = when (case) {
        BlankCase.EMPTY_BODY -> 0.0
        BlankCase.ZERO_MOUTH -> 0.0
        BlankCase.NEGATIVE_DEPTH -> 12.0
        BlankCase.ALL_NAN -> 0.0
        BlankCase.OVERSIZE -> 42.0
        BlankCase.UNDERSIZE -> 0.2
    }

    fun depthOf(case: BlankCase): Double = when (case) {
        BlankCase.EMPTY_BODY -> 0.0
        BlankCase.ZERO_MOUTH -> 8.0
        BlankCase.NEGATIVE_DEPTH -> -6.0
        BlankCase.ALL_NAN -> 0.0
        BlankCase.OVERSIZE -> 25.0
        BlankCase.UNDERSIZE -> 0.1
    }

    fun bellyOf(case: BlankCase): Double = when (case) {
        BlankCase.EMPTY_BODY -> 0.0
        BlankCase.ZERO_MOUTH -> 10.0
        BlankCase.NEGATIVE_DEPTH -> 14.0
        BlankCase.ALL_NAN -> 0.0
        BlankCase.OVERSIZE -> 55.0
        BlankCase.UNDERSIZE -> 0.3
    }
}

/** 场景中文短注记；报告列兜底分布时直接取用，不在文案里另造口径。 */
object BlankDescriptions {
    fun of(case: BlankCase): String = when (case) {
        BlankCase.EMPTY_BODY -> "空洗身：整组形制参数缺失"
        BlankCase.ZERO_MOUTH -> "零口径：洗口直径为零"
        BlankCase.NEGATIVE_DEPTH -> "负洗深：深度方向无意义"
        BlankCase.ALL_NAN -> "全 NaN：三径非有限值"
        BlankCase.OVERSIZE -> "极巨：尺寸超工艺上限"
        BlankCase.UNDERSIZE -> "极微：尺寸低于成型下限"
    }
}
