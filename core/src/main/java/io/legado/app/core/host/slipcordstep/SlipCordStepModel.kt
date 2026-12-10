package io.legado.app.core.host.slipcordstep

/**
 * 编次阶模型：把一批简的数量归入单简、册、卷、帙、箧五个等次。
 *
 * 阶边界写死在枚举里，等值归属一并固化：9 归册、10 归卷、99 归卷、
 * 100 归帙、999 归帙、1000 归箧，不允许调用方临时改切分点。
 */

/** 编次五阶：label 为传统名目，min/max 为该阶闭区间简数。 */
enum class StepTier(
    val label: String,
    val minSlips: Long,
    val maxSlips: Long,
    val description: String
) {
    /** 单简：仅一枚，独立成行。 */
    SINGLE("单简", 1, 1, "一枚独行，未编联"),

    /** 册：二至九枚，编联成册。 */
    CE("册", 2, 9, "数枚编联成册"),

    /** 卷：十至九十九枚，卷束成卷。 */
    JUAN("卷", 10, 99, "多册卷束成卷"),

    /** 帙：一百至九百九十九枚，裹帙收纳。 */
    ZHI("帙", 100, 999, "数卷裹帙收纳"),

    /** 箧：一千枚及以上，入箧庋藏。 */
    QIE("箧", 1000, Long.MAX_VALUE, "整批入箧庋藏");

    /** 闭区间文案：供展示阶边界，上界极大时标“以上”。 */
    val rangeLabel: String
        get() = if (maxSlips == Long.MAX_VALUE) "$minSlips 以上" else "$minSlips–$maxSlips"

    companion object {
        /** 按闭区间反查等次；越界或空区间返回 null，由宿主包错误码。 */
        fun fromCount(count: Long): StepTier? {
            return values().firstOrNull { count >= it.minSlips && count <= it.maxSlips }
        }

        /** 按名目反查等次；别名不匹配返回 null。 */
        fun fromLabel(label: String): StepTier? {
            return values().firstOrNull { it.label == label }
        }
    }
}

/** 阶判错误码：0 成形；其余为不可归阶的输入形态。 */
object StepCode {
    /** 归阶成功。 */
    const val OK = 0

    /** 输入为 NaN 或无穷大，无法取整。 */
    const val NOT_A_NUMBER = 1

    /** 简数为负：出土编次不可能为负。 */
    const val NEGATIVE = 2

    /** 简数为零：无简可编，不构成任何等次。 */
    const val ZERO = 3

    /** 实数不是整数枚：简数必须整枚计。 */
    const val NON_INTEGER = 4

    /** 错误码到人话标签的反查表。 */
    fun labelOf(code: Int): String {
        return when (code) {
            OK -> "归阶成功"
            NOT_A_NUMBER -> "非数"
            NEGATIVE -> "负枚"
            ZERO -> "零枚"
            NON_INTEGER -> "非整枚"
            else -> "未知"
        }
    }
}

/** 归阶结果：tier 为空即越界；边界区间随结果带出，便于回查归属。 */
data class StepResult(
    val tier: StepTier?,
    val slipCount: Long,
    val lowerBound: Long,
    val upperBound: Long,
    val errorCode: Int,
    val message: String
) {
    /** 成形判据：能取到等次才算归阶成功。 */
    val isValid: Boolean
        get() = errorCode == StepCode.OK && tier != null

    /** 等次名目：越界时记“未定”。 */
    val tierLabel: String
        get() = tier?.label ?: "未定"

    /** 区间跨度：上界减下界；箧上界极大时跨度记 -1 表无穷。 */
    val span: Long
        get() = if (tier == StepTier.QIE) -1L else upperBound - lowerBound

    /** 错误码标签：随结果带出，不必上层再查反查表。 */
    val errorLabel: String
        get() = StepCode.labelOf(errorCode)
}
