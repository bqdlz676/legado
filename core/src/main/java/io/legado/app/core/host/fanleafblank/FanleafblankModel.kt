package io.legado.app.core.host.fanleafblank

// 六种兜底注记：空扇骨、零骨长、负开度、参数全 NaN、极巨、极微六类
// 异常输入各返一个确定对象，禁 null、禁抛异常，数值回零并带原因码。
// 适用条件：只做兜底登记，不做几何折算；上层凭原因码分流到补录工序。

/** 骨数合法下限：与形制口径一致，低于此数且非零归入极微。 */
const val BLANK_MIN_BONES = 2

/** 骨数合法上限：高于此数归入极巨。 */
const val BLANK_MAX_BONES = 64

/** 骨长合法下限（毫米）：介于零与下限之间归入极微。 */
const val BLANK_MIN_LENGTH_MM = 10.0

/** 骨长合法上限（毫米）：高于此数归入极巨。 */
const val BLANK_MAX_LENGTH_MM = 1000.0

/** 开度角合法上限（度）：高于半圆归入极巨。 */
const val BLANK_MAX_ANGLE_DEG = 180.0

/** 原因码 0：输入成立，未触发兜底。 */
const val BLANK_OK = 0

/** 原因码 1：空扇骨，骨数为 0。 */
const val BLANK_EMPTY_BONES = 1

/** 原因码 2：零骨长，骨长恰为 0。 */
const val BLANK_ZERO_LENGTH = 2

/** 原因码 3：负开度，开度角小于 0。 */
const val BLANK_NEG_ANGLE = 3

/** 原因码 4：参数全 NaN，骨长与开度角均非有限。 */
const val BLANK_ALL_NAN = 4

/** 原因码 5：极巨，任一分量超上限。 */
const val BLANK_OVERSIZE = 5

/** 原因码 6：极微，任一分量低于下限但不属于上述五类。 */
const val BLANK_UNDERSIZE = 6

/** 补录优先级首位：空扇骨缺主料，须先补骨数才能继续。 */
const val BLANK_PRIORITY_EMPTY = 1

/** 补录优先级次位：零骨长缺尺寸，须回量骨长。 */
const val BLANK_PRIORITY_ZERO_LENGTH = 2

/** 补录优先级三位：负开度属方向录反，须回改角度符号。 */
const val BLANK_PRIORITY_NEG_ANGLE = 3

/** 补录优先级四位：全 NaN 属录入丢失，须重填整组参数。 */
const val BLANK_PRIORITY_ALL_NAN = 4

/** 补录优先级五位：极巨属超规格，须确认是否特大件。 */
const val BLANK_PRIORITY_OVERSIZE = 5

/** 补录优先级末位：极微属料小，须确认是否试样边角料。 */
const val BLANK_PRIORITY_UNDERSIZE = 6

/** 兜底类别：键名稳定落账，中文释义与补录建议随类别带走。 */
enum class BlankCase(
    val code: Int,
    val key: String,
    val label: String,
    val suggestion: String,
    val priority: Int,
) {
    NONE(BLANK_OK, "none", "输入成立", "无需补录", 0),
    EMPTY_BONES(BLANK_EMPTY_BONES, "empty_bones", "空扇骨", "补录骨数后再排料", BLANK_PRIORITY_EMPTY),
    ZERO_LENGTH(BLANK_ZERO_LENGTH, "zero_length", "零骨长", "回量骨长并补录", BLANK_PRIORITY_ZERO_LENGTH),
    NEG_ANGLE(BLANK_NEG_ANGLE, "neg_angle", "负开度", "核对角度方向，改正符号", BLANK_PRIORITY_NEG_ANGLE),
    ALL_NAN(BLANK_ALL_NAN, "all_nan", "参数全 NaN", "整组参数重填", BLANK_PRIORITY_ALL_NAN),
    OVERSIZE(BLANK_OVERSIZE, "oversize", "极巨", "确认是否特大件并放宽口径", BLANK_PRIORITY_OVERSIZE),
    UNDERSIZE(BLANK_UNDERSIZE, "undersize", "极微", "确认是否试样边角料", BLANK_PRIORITY_UNDERSIZE);

    companion object {
        /** 按原因码取回类别；识别不出回 NONE，保证不返 null。 */
        fun of(code: Int): BlankCase = values().firstOrNull { it.code == code } ?: NONE

        /** 按键名取回类别；识别不出回 NONE，落账字符串反查不返 null。 */
        fun ofKey(key: String): BlankCase = values().firstOrNull { it.key == key } ?: NONE
    }
}

/** 兜底输入：骨数、骨长、开度角三项，缺省由调用方按实填。 */
data class FanleafblankInput(
    val boneCount: Int,
    val boneLengthMm: Double,
    val openingAngleDeg: Double,
)

/**
 * 兜底结果：三件折算数值固定回零；原因码、键名、释义与补录建议随对象带回。
 * matched 为真表示命中某一类兜底；对象本身永不为 null。
 */
data class FanleafblankResult(
    val reasonCode: Int,
    val caseKey: String,
    val reasonLabel: String,
    val suggestion: String,
    val priority: Int,
    val fallbackArcMm: Double,
    val fallbackAreaSqMm: Double,
    val fallbackThicknessMm: Double,
    val matched: Boolean,
) {
    /** 命中的兜底类别：按原因码反查，取不到回 NONE。 */
    val case: BlankCase
        get() = BlankCase.of(reasonCode)

    /** 是否需要补录：未命中兜底即无需进补录队列。 */
    val needsRepair: Boolean
        get() = matched
}

/** 补录条目：一类兜底聚成一条，带条数与优先级，供补录队列排序。 */
data class BlankRepairNote(
    val code: Int,
    val key: String,
    val label: String,
    val suggestion: String,
    val priority: Int,
    val count: Int,
) {
    /** 队列内排序键：优先级小的先补，同优先级按码升序保证稳定。 */
    val sortKey: Pair<Int, Int>
        get() = priority to code
}

/** 清洗后的输入视图：把有限性与正负标记分开，判定层只看视图。 */
data class SanitizedInput(
    val boneCount: Int,
    val length: Double,
    val angle: Double,
    val lengthFinite: Boolean,
    val angleFinite: Boolean,
) {
    /** 任一非有限值（NaN 或 ±Infinity）：骨长与开度角只要有一项不有限即成立，归入全 NaN 类的依据。 */
    val anyNonFinite: Boolean
        get() = !lengthFinite || !angleFinite
}

/** 原因码到中文释义对照：分册登记时直读，不在各处散写文案。 */
fun fanleafblankReason(code: Int): String = BlankCase.of(code).label

/** 原因码到补录建议对照：补录队列分派工序时直读。 */
fun fanleafblankSuggestion(code: Int): String = BlankCase.of(code).suggestion

/** 原因码到优先级对照：队列排序时取用，数值越小越先补。 */
fun fanleafblankPriority(code: Int): Int = BlankCase.of(code).priority
