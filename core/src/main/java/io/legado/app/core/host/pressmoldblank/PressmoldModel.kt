package io.legado.app.core.host.pressmoldblank

/**
 * pressmoldblank —— 六种兜底模型。
 * 口径：空豆料、零浸泡倍数、负含水率、参数全 NaN、极巨、极微六类输入，
 * 各返回一个字段齐全的确定对象；禁止 null、禁止抛异常。
 */

/** 六种兜底情形编号：0 为正常，1~6 对应六类坏输入。 */
object PressmoldCase {
    /** 正常：三项都在可用口径内。 */
    const val OK = 0

    /** 空豆料：干豆重缺失（null），整批还没投料。 */
    const val EMPTY_BEAN = 1

    /** 零浸泡倍数：倍数为 0，湿豆重无法成立。 */
    const val ZERO_SOAK = 2

    /** 负含水率：水分占比为负，物理上不可能。 */
    const val NEG_MOISTURE = 3

    /** 参数全 NaN：干豆、倍数、含水率三项全是 NaN，属于录入损坏。 */
    const val ALL_NAN = 4

    /** 极巨：干豆重超过上限，按上限兜底截断。 */
    const val HUGE = 5

    /** 极微：干豆重低于下限，按下限兜底托底。 */
    const val TINY = 6
}

/** 重量上下限：极巨极微的判定与截断都用这一对常数。 */
object PressmoldConst {
    /** 单批干豆重上限（公斤）：超过视为计量录入错误。 */
    const val DRY_MAX = 1000.0

    /** 单批干豆重下限（公斤）：低于此值视为样品级微量。 */
    const val DRY_MIN = 0.001
}

/**
 * 兜底输入：干豆重可空（空豆料用 null 表达），倍数与含水率为双精度。
 * 适用条件：调用方拿不准是否投料时，直接把 dryKg 传 null。
 */
data class PressmoldInput(
    val dryKg: Double?,
    val soakRatio: Double,
    val moistureRate: Double,
)

/**
 * 兜底结果：情形编号、归一后的确定干豆重、是否被兜底口径接住、备注。
 * 任何情形下字段都齐全：归一重量取截断/托底/归零的确定值，绝不留 NaN。
 */
data class PressmoldFallback(
    val caseCode: Int,
    val normalizedDryKg: Double,
    val recovered: Boolean,
    val note: String,
) {
    /** 是否坏输入：编号非 0 即被兜底接住的异常情形。 */
    val isFallback: Boolean get() = caseCode != PressmoldCase.OK
}

/** 兜底严重度：区分“截断托底可继续”与“阻断待补料”两类处置。 */
object PressmoldSeverity {
    /** 截断：超上限/低下限，按常数截断托底后可继续走流程。 */
    const val CLAMP = 1

    /** 阻断：缺料/零倍数/负水分/全 NaN，必须补录后再投产。 */
    const val BLOCK = 2

    /** 正常：无需处置。 */
    const val OK = 0
}

/** 处置策略：每条坏路径对应严重度与一句处置动作，供排产单直接照做。 */
object PressmoldPolicy {
    /** 按情形编号取严重度；未知编号归阻断，保守处理不放行。 */
    fun severityOf(caseCode: Int): Int = when (caseCode) {
        PressmoldCase.HUGE, PressmoldCase.TINY -> PressmoldSeverity.CLAMP
        PressmoldCase.OK -> PressmoldSeverity.OK
        else -> PressmoldSeverity.BLOCK
    }

    /** 按情形编号取处置动作；未知编号提示人工复核。 */
    fun actionOf(caseCode: Int): String = when (caseCode) {
        PressmoldCase.EMPTY_BEAN -> "补录干豆重后再投产"
        PressmoldCase.ZERO_SOAK -> "核对浸泡倍数，补录有效倍数"
        PressmoldCase.NEG_MOISTURE -> "复测含水率，剔除负值录入"
        PressmoldCase.ALL_NAN -> "整条记录重录，三项参数都损坏"
        PressmoldCase.HUGE -> "按上限截断，分批投料复核称量"
        PressmoldCase.TINY -> "按下限托底，确认是否样品级微量"
        PressmoldCase.OK -> "正常投产"
        else -> "人工复核未归类情形"
    }
}

/** 情形编号到中文备注对照：宿主与统计共用，避免两处文案漂移。 */
object PressmoldNote {
    /** 按编号取备注；未知编号兜底为“未归类”，不返回 null。 */
    fun of(code: Int): String = when (code) {
        PressmoldCase.OK -> "参数正常"
        PressmoldCase.EMPTY_BEAN -> "空豆料，干豆重缺失"
        PressmoldCase.ZERO_SOAK -> "浸泡倍数为零"
        PressmoldCase.NEG_MOISTURE -> "含水率为负"
        PressmoldCase.ALL_NAN -> "三项参数全为 NaN"
        PressmoldCase.HUGE -> "干豆重极巨，按上限截断"
        PressmoldCase.TINY -> "干豆重极微，按下限托底"
        else -> "未归类情形"
    }
}
