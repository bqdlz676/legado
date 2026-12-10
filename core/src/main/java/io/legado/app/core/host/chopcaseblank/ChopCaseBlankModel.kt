package io.legado.app.core.host.chopcaseblank

import kotlin.math.min

/**
 * 六种兜底注记模型。
 *
 * 口径：坏数据不允许落空——空筷身、零头径、负尾径、参数全 NaN、
 * 极巨（超上限）、极微（低于下限）六种入参各返回确定对象。
 * 硬约束：禁止 null、禁止抛异常；归一化后的值必须落在工艺区间内。
 */

/** 兜底案例标识。NORMAL 表示参数本身合格，未走兜底。 */
enum class BlankCase {
    /** 筷身空缺：筷长为 NaN 或非正数。 */
    EMPTY_BODY,

    /** 头径为零。 */
    ZERO_HEAD,

    /** 尾径为负。 */
    NEG_TAIL,

    /** 三个参数全部为 NaN。 */
    ALL_NAN,

    /** 任一参数超过工艺上限。 */
    HUGE,

    /** 任一参数低于工艺下限（正数但过小）。 */
    TINY,

    /** 参数合格。 */
    NORMAL
}

/** 原始入参。 */
data class ChopCaseBlankInput(
    val lengthMm: Double,
    val headMm: Double,
    val tailMm: Double
)

/** 兜底结果。raw 字段保留原始值供审计，归一化字段落在区间内。 */
data class ChopCaseBlankResult(
    val caseKey: BlankCase,
    val rawLengthMm: Double,
    val rawHeadMm: Double,
    val rawTailMm: Double,
    val lengthMm: Double,
    val headMm: Double,
    val tailMm: Double,
    val fallbackUsed: Boolean,
    /** 是否有字段被压到工艺上限。 */
    val clampedUpper: Boolean,
    /** 是否有字段被托到工艺下限。 */
    val clampedLower: Boolean,
    val message: String
)

/** 工艺区间与默认值。默认值取成人常用规格，兜底时按此填位。 */
object ChopCaseBlankSpec {
    const val LENGTH_MIN = 180.0
    const val LENGTH_MAX = 300.0
    const val LENGTH_DEFAULT = 220.0

    const val HEAD_MIN = 3.0
    const val HEAD_MAX = 8.0
    const val HEAD_DEFAULT = 5.0

    const val TAIL_MIN = 1.0
    const val TAIL_MAX = 4.0
    const val TAIL_DEFAULT = 2.5
}

object ChopCaseBlankModel {

    /**
     * 案例识别。
     *
     * 判定顺序是有意排定的：先认全 NaN（否则 NaN 与任何数比较都为 false，
     * 会漏进后续分支）；再认筷身空缺、零头、负尾；最后按区间认极巨、极微。
     * 顺序调换会让同一坏数据落到不同案例，注记口径就不稳。
     */
    fun classify(input: ChopCaseBlankInput): BlankCase {
        if (input.lengthMm.isNaN() && input.headMm.isNaN() && input.tailMm.isNaN()) {
            return BlankCase.ALL_NAN
        }
        if (input.lengthMm.isNaN() || input.lengthMm <= 0.0) {
            return BlankCase.EMPTY_BODY
        }
        if (input.headMm == 0.0) {
            return BlankCase.ZERO_HEAD
        }
        if (input.tailMm < 0.0) {
            return BlankCase.NEG_TAIL
        }
        val tooBig = input.lengthMm > ChopCaseBlankSpec.LENGTH_MAX ||
            input.headMm > ChopCaseBlankSpec.HEAD_MAX ||
            input.tailMm > ChopCaseBlankSpec.TAIL_MAX
        if (tooBig) {
            return BlankCase.HUGE
        }
        val tooSmall = input.lengthMm < ChopCaseBlankSpec.LENGTH_MIN ||
            input.headMm < ChopCaseBlankSpec.HEAD_MIN ||
            input.tailMm < ChopCaseBlankSpec.TAIL_MIN
        if (tooSmall) {
            return BlankCase.TINY
        }
        return BlankCase.NORMAL
    }

    /** 单字段归一化结果：归一值、是否压上限、是否托下限。 */
    private data class FieldNorm(val value: Double, val upper: Boolean, val lower: Boolean)

    /**
     * 单字段收口：NaN 填默认值；超上限压到上限；低于下限托到下限；负值按下限处理。
     * 为什么极巨压上限、极微托下限：兜底只负责「落在可用区间」，
     * 不替原始工艺做美化；越界方向与边界对齐，便于回溯坏值偏向哪一端。
     */
    private fun normalizeField(
        raw: Double,
        min: Double,
        max: Double,
        default: Double,
        treatNegativeAsLower: Boolean
    ): FieldNorm {
        if (raw.isNaN()) {
            return FieldNorm(default, false, false)
        }
        if (raw > max) {
            return FieldNorm(max, true, false)
        }
        if (raw < min || (treatNegativeAsLower && raw < 0.0)) {
            return FieldNorm(min, false, true)
        }
        return FieldNorm(raw, false, false)
    }

    /**
     * 归一化整组参数，输出确定三元组与审计标记。
     * 零头径按默认头径填；负尾径托到尾径下限；全 NaN 整套填默认规格。
     */
    fun normalize(input: ChopCaseBlankInput, case: BlankCase): ChopCaseBlankResult {
        val length = normalizeField(
            input.lengthMm,
            ChopCaseBlankSpec.LENGTH_MIN,
            ChopCaseBlankSpec.LENGTH_MAX,
            ChopCaseBlankSpec.LENGTH_DEFAULT,
            true
        )
        val headRaw = if (case == BlankCase.ZERO_HEAD) ChopCaseBlankSpec.HEAD_DEFAULT else input.headMm
        val head = normalizeField(
            headRaw,
            ChopCaseBlankSpec.HEAD_MIN,
            ChopCaseBlankSpec.HEAD_MAX,
            ChopCaseBlankSpec.HEAD_DEFAULT,
            true
        )
        val tailRaw = if (case == BlankCase.NEG_TAIL) ChopCaseBlankSpec.TAIL_MIN else input.tailMm
        val tail = normalizeField(
            tailRaw,
            ChopCaseBlankSpec.TAIL_MIN,
            ChopCaseBlankSpec.TAIL_MAX,
            ChopCaseBlankSpec.TAIL_DEFAULT,
            true
        )

        return ChopCaseBlankResult(
            caseKey = case,
            rawLengthMm = input.lengthMm,
            rawHeadMm = input.headMm,
            rawTailMm = input.tailMm,
            lengthMm = length.value,
            headMm = head.value,
            tailMm = tail.value,
            fallbackUsed = case != BlankCase.NORMAL,
            clampedUpper = length.upper || head.upper || tail.upper,
            clampedLower = length.lower || head.lower || tail.lower,
            message = messageFor(case)
        )
    }

    /** 复核归一化结果是否全部落在区间内；兜底自检用，恒应为 true。 */
    fun inRange(result: ChopCaseBlankResult): Boolean {
        val lengthOk = result.lengthMm >= ChopCaseBlankSpec.LENGTH_MIN &&
            result.lengthMm <= ChopCaseBlankSpec.LENGTH_MAX
        val headOk = result.headMm >= ChopCaseBlankSpec.HEAD_MIN &&
            result.headMm <= ChopCaseBlankSpec.HEAD_MAX
        val tailOk = result.tailMm >= ChopCaseBlankSpec.TAIL_MIN &&
            result.tailMm <= ChopCaseBlankSpec.TAIL_MAX
        return lengthOk && headOk && tailOk
    }

    /** 原始入参是否含 NaN；用于审计坏数据来源是缺字段还是越界。 */
    fun hasNaN(input: ChopCaseBlankInput): Boolean {
        return input.lengthMm.isNaN() || input.headMm.isNaN() || input.tailMm.isNaN()
    }

    /** 各案例的兜底方式标签，供汇总分组展示。 */
    fun fallbackMethod(case: BlankCase): String {
        return when (case) {
            BlankCase.EMPTY_BODY -> "默认筷长"
            BlankCase.ZERO_HEAD -> "默认头径"
            BlankCase.NEG_TAIL -> "托尾径下限"
            BlankCase.ALL_NAN -> "整套默认规格"
            BlankCase.HUGE -> "压上限"
            BlankCase.TINY -> "托下限"
            BlankCase.NORMAL -> "无需兜底"
        }
    }

    /**
     * 归一结果相对区间的余量：到最近边界的距离最小值。
     * 适用条件：看兜底值离边界多近，余量过小提示规格仍偏险。
     */
    fun marginToBound(result: ChopCaseBlankResult): Double {
        val lengthMargin = min(
            result.lengthMm - ChopCaseBlankSpec.LENGTH_MIN,
            ChopCaseBlankSpec.LENGTH_MAX - result.lengthMm
        )
        val headMargin = min(
            result.headMm - ChopCaseBlankSpec.HEAD_MIN,
            ChopCaseBlankSpec.HEAD_MAX - result.headMm
        )
        val tailMargin = min(
            result.tailMm - ChopCaseBlankSpec.TAIL_MIN,
            ChopCaseBlankSpec.TAIL_MAX - result.tailMm
        )
        return min(min(lengthMargin, headMargin), tailMargin).coerceAtLeast(0.0)
    }

    /** 案例文案集中在此，避免各处散落。 */
    fun messageFor(case: BlankCase): String {
        return when (case) {
            BlankCase.EMPTY_BODY -> "筷身空缺，按默认筷长兜底"
            BlankCase.ZERO_HEAD -> "头径为零，按默认头径兜底"
            BlankCase.NEG_TAIL -> "尾径为负，托到尾径下限"
            BlankCase.ALL_NAN -> "参数全非数值，按整套默认规格兜底"
            BlankCase.HUGE -> "参数超上限，压到上限"
            BlankCase.TINY -> "参数低于下限，托到下限"
            BlankCase.NORMAL -> "参数合格"
        }
    }
}
