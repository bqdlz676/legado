package io.legado.app.core.host.inchruleblank

/**
 * 空态与越界兜底模型：空刻度、零臂长、负分度、全 NaN、极巨、极微
 * 六种输入各返回确定对象，不返回 null、不抛异常。
 *
 * 口径：每种情形有固定的归一化策略与兜底说明；正常输入原样通过。
 */

/** 兜底情形枚举：code 写死，便于注记层按码回源。 */
enum class InchruleBlankCase(val code: Int, val label: String) {
    /** 正常输入，无需兜底。 */
    NORMAL(0, "正常"),

    /** 空刻度：样本为 null 或空表。 */
    EMPTY_SCALE(1, "空刻度"),

    /** 零臂长：臂长为 null 或 0.0，几何基础缺失。 */
    ZERO_ARM(2, "零臂长"),

    /** 负分度：分度值为负，符号异常。 */
    NEGATIVE_DIVISION(3, "负分度"),

    /** 全 NaN：样本非空但全部为 NaN。 */
    ALL_NAN(4, "全 NaN"),

    /** 极巨：臂长绝对值达到极巨阈值，浮点逼近上溢。 */
    HUGE(5, "极巨"),

    /** 极微：分度绝对值达到极微阈值，浮点逼近下溢。 */
    TINY(6, "极微");

    companion object {
        fun fromCode(code: Int): InchruleBlankCase {
            return values().firstOrNull { it.code == code } ?: NORMAL
        }
    }
}

/** 兜底输入：三个量均可空，null 本身就是一种待兜底情形。
 *  @param armLength 臂长；
 *  @param division 分度值；
 *  @param samples 样本序列；
 *  @param label 注记标签，仅作回显，不参与判定。
 */
data class InchruleBlankInput(
    val armLength: Double?,
    val division: Double?,
    val samples: List<Double>?,
    val label: String?
)

/** 兜底结果：所有字段均有确定取值，调用方判空以外的分支都可直接使用。
 *  @param ok 是否为正常输入；兜底情形为 false，但对象完整；
 *  @param caseCode 情形码，取 [InchruleBlankCase.code]；
 *  @param caseLabel 情形名；
 *  @param normalizedArm 归一化后臂长；
 *  @param normalizedDivision 归一化后分度；
 *  @param sampleCount 样本总数（null 按 0 计）；
 *  @param validSampleCount 有限样本条数；
 *  @param fallbackApplied 本次采用的兜底策略说明；
 *  @param summary 一句话注记摘要。
 */
data class InchruleBlankOutcome(
    val ok: Boolean,
    val caseCode: Int,
    val caseLabel: String,
    val normalizedArm: Double,
    val normalizedDivision: Double,
    val sampleCount: Int,
    val validSampleCount: Int,
    val fallbackApplied: String,
    val summary: String
) {
    companion object {
        /** 构造成功/兜底结果：字段全部显式传入，杜绝缺省 null。 */
        fun build(
            ok: Boolean,
            case: InchruleBlankCase,
            normalizedArm: Double,
            normalizedDivision: Double,
            sampleCount: Int,
            validSampleCount: Int,
            fallbackApplied: String,
            summary: String
        ): InchruleBlankOutcome {
            return InchruleBlankOutcome(
                ok = ok,
                caseCode = case.code,
                caseLabel = case.label,
                normalizedArm = normalizedArm,
                normalizedDivision = normalizedDivision,
                sampleCount = sampleCount,
                validSampleCount = validSampleCount,
                fallbackApplied = fallbackApplied,
                summary = summary
            )
        }
    }

    /** 有效样本率：有限样本 / 样本总数；无样本回落 0.0。 */
    fun validSampleRate(): Double {
        if (sampleCount == 0) return 0.0
        return validSampleCount.toDouble() / sampleCount.toDouble()
    }

    /** 是否采用了兜底策略：非 NORMAL 即兜底。 */
    fun hasFallback(): Boolean = caseCode != InchruleBlankCase.NORMAL.code
}

/** 兜底常量：阈值与哨兵值写死在此处，Host 与测试共用同一口径。 */
object InchruleBlankConstants {
    /** 极巨阈值：臂长绝对值 >= 此值判极巨；取 1e300，低于 Double.MAX_VALUE 留出余量。 */
    const val HUGE_THRESHOLD: Double = 1e300

    /** 极微阈值：分度绝对值 <= 此值判极微；取 1e-300，高于正常下溢区间。 */
    const val TINY_THRESHOLD: Double = 1e-300

    /** 极巨截断哨兵：超巨臂长统一截到此值，避免注记卡片出现上溢噪声。 */
    const val HUGE_SENTINEL: Double = 1e300

    /** 极微抬升哨兵：超微分度统一抬到此值，避免除下溢。 */
    const val TINY_SENTINEL: Double = 1e-300

    /** 空刻度回哨兵：缺失臂长/分度在空刻度情形下按零值注记。 */
    const val ZERO_SENTINEL: Double = 0.0
}
