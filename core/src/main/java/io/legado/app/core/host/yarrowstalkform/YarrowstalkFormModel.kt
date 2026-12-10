package io.legado.app.core.host.yarrowstalkform

/**
 * 蓍策成卦（form）统计口径的数据模型。
 * 只做古籍文本统计：记录每变的得策、老阴老阳计数与爻位分布，不作任何占断吉凶判断。
 * 适用条件：输入为原始蓍策根数与逐变记录；所有越界情况由错误码表达，模型本身不抛异常。
 */

/** 错误码枚举：越界与非法入参一律落到对应码，调用方按码分流，不靠 try/catch 兜底。 */
enum class FormErrorCode {
    /** 校验通过，结果可用。 */
    OK,

    /** 蓍策根数非正：传统大衍用四十九策，根数必须大于零，否则后续揲策无从算起。 */
    STALK_NON_POSITIVE,

    /** 归奇序列为空：没有任何一变记录，无法成爻，按空态错误返回。 */
    RECORD_EMPTY,

    /** 分二左右之和与当前可用策数对不上：分二必须把现策全分两堆，左右之和不等即记录失真。 */
    DIVIDE_MISMATCH,

    /** 挂一策数越界：挂一从分二之中取一策悬挂，取值只允许 0 或 1。 */
    HANG_OUT_OF_RANGE,

    /** 归奇余数越界：第一变归奇只许 5 或 9，第二、三变只许 4 或 8，超出即记录失真。 */
    REMAINDER_OUT_OF_RANGE,

    /** 蓍策提前耗尽：累计归奇超过初始根数，说明记录与根数不自洽。 */
    STALK_DEPLETED
}

/** 爻象四类：按三变后余策除以四的得数定名，仅作文本统计标签。 */
enum class YaoKind {
    /** 老阳，得数九，统计口径内只标符号不做变动解读。 */
    OLD_YANG,

    /** 少阳，得数七。 */
    YOUNG_YANG,

    /** 老阴，得数六。 */
    OLD_YIN,

    /** 少阴，得数八。 */
    YOUNG_YIN,

    /** 得数不在六七八九之内，归未知，避免硬套占断。 */
    UNKNOWN
}

/** 一变的原始记录：分二左右两堆、挂一策数、归奇余数。 */
data class ChangeRecord(
    /** 分二左堆策数，非负。 */
    val left: Int,

    /** 分二右堆策数，非负。 */
    val right: Int,

    /** 挂一策数，约定取值 0 或 1。 */
    val hung: Int,

    /** 本变归奇余数，取值随变次按古籍口径约束。 */
    val remainder: Int
)

/** 一爻的统计结果：三变成一爻，记爻位、最终得数与爻象标签。 */
data class FormYao(
    /** 爻位序，初爻为一，向上递增。 */
    val position: Int,

    /** 三变后余策除以四的得数，只允许六七八九进入正常归类。 */
    val resultingCount: Int,

    /** 爻象标签，得数越界时为 UNKNOWN。 */
    val kind: YaoKind
)

/** 入参：初始蓍策根数与逐变记录序列。 */
data class FormInput(
    /** 初始蓍策根数，传统口径四十九，校验要求大于零。 */
    val totalStalks: Int,

    /** 逐变记录，按变次先后排列，每三变凑成一爻。 */
    val records: List<ChangeRecord>
)

/** 成卦过程常量：古籍口径固定值，集中放置便于核对，不允许运行时改动。 */
object FormConvention {
    /** 大衍用策之数，传统口径四十九。 */
    const val TRADITIONAL_TOTAL = 49

    /** 初变允许的归奇余数：五或九。 */
    val FIRST_CHANGE_REMAINDERS = listOf(5, 9)

    /** 二变三变允许的归奇余数：四或八。 */
    val LATER_CHANGE_REMAINDERS = listOf(4, 8)

    /** 一爻所需变次：三变成一爻。 */
    const val CHANGES_PER_YAO = 3
}

/** 爻象名到中文标签的对照：报告层展示用，标签本身不含占断含义。 */
val YaoKind.label: String
    get() = when (this) {
        YaoKind.OLD_YANG -> "老阳"
        YaoKind.YOUNG_YANG -> "少阳"
        YaoKind.OLD_YIN -> "老阴"
        YaoKind.YOUNG_YIN -> "少阴"
        YaoKind.UNKNOWN -> "未知"
    }

/** 一组三变的归奇明细：用于追溯某一爻由哪三变归奇合成。 */
data class YaoGroup(
    /** 爻位序，从一起。 */
    val position: Int,

    /** 本组三变的归奇余数。 */
    val remainders: List<Int>,

    /** 三变后余策除以四的得数。 */
    val resultingCount: Int,

    /** 爻象标签。 */
    val kind: YaoKind
)

/** 出参：错误码加各项统计结果；错误时列表为空或零值，绝不返回 null。 */
data class FormOutcome(
    /** 校验错误码，OK 表示结果可用。 */
    val errorCode: FormErrorCode,

    /** 每变的归奇余数序列，按变次排列。 */
    val perChangeRemainders: List<Int>,

    /** 老阳爻数统计。 */
    val oldYangCount: Int,

    /** 老阴爻数统计。 */
    val oldYinCount: Int,

    /** 爻位到爻象标签序号的分布表，便于按位汇总。 */
    val yaoDistribution: Map<Int, Int>,

    /** 逐爻明细列表，三变一组切分。 */
    val yaoList: List<FormYao>
)
