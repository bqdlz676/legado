package io.legado.app.core.host.tofublockform

/**
 * tofublockform —— 豆料形制模型。
 * 口径：干豆重、浸泡倍数、含水率三项入参，推算湿豆重、可磨豆浆量、豆渣量。
 * 为什么把模型单独成文件：形制推算属于纯数据契约，宿主只负责校验与套公式，
 * 模型层不引用任何平台类型，便于批次统计在同一套结构上复用。
 */

/** 错误码口径：0 表示成立，其余为越界或非法；全程不抛异常，由调用方按码分流。 */
object TofublockCode {
    /** 成立：三项入参都在工艺允许区间内。 */
    const val OK = 0

    /** 干豆重为负：重量不可能为负，属于称量录入错误。 */
    const val DRY_NEG = 1

    /** 干豆重为 NaN：NaN 参与乘法会把污染带进整批结果，必须先拦。 */
    const val DRY_NAN = 2

    /** 浸泡倍数非正：倍数 ≤ 0 会让湿豆重归零或变负，物理上不成立。 */
    const val RATIO_NONPOS = 3

    /** 浸泡倍数越界：落在常见吸胀区间 [RATIO_MIN, RATIO_MAX] 之外。 */
    const val RATIO_OUT = 4

    /** 含水率为 NaN：与区间错误分开报，便于排障时区分输入损坏与填错。 */
    const val MOISTURE_NAN = 5

    /** 含水率越界：水分占比必须落在 [0,1] 闭区间。 */
    const val MOISTURE_RANGE = 6
}

/** 工艺常数：写死在模型层，全仓口径一致；调整工艺只需改这里，不动宿主逻辑。 */
object TofublockConst {
    /** 浸泡倍数下限：干豆至少吸到等重，低于 1 视为没泡开。 */
    const val RATIO_MIN = 1.0

    /** 浸泡倍数上限：黄豆泡到四倍已极饱满，再高视为称量错误。 */
    const val RATIO_MAX = 4.0

    /** 每公斤湿豆可磨豆浆倍数：豆水混合后浆量约为湿豆的 3.2 倍。 */
    const val MILK_PER_WET = 3.2

    /** 豆渣占湿豆比例：滤渣后豆渣约占湿豆 26%，其余固形物进入豆浆。 */
    const val OKARA_RATIO = 0.26

    /** 含水率下限：0 表示绝干豆，仅作边界参考，实际鲜豆含水率高于此值。 */
    const val MOISTURE_MIN = 0.0

    /** 含水率上限：1 表示全是水，超过即不可能。 */
    const val MOISTURE_MAX = 1.0
}

/**
 * 形制输入：干豆重（公斤）、浸泡倍数（湿豆/干豆）、含水率（0~1）。
 * 适用条件：三项都按公斤与比率录入；散装称重误差在宿主层不做二次折算。
 */
data class TofublockInput(
    val dryBeanKg: Double,
    val soakRatio: Double,
    val moistureRate: Double,
)

/**
 * 形制输出：各项推算量 + 错误码 + 说明。
 * 非法时三项推算量一律回退为 0.0，绝不让 NaN 或负值流入下游排序与统计。
 */
data class TofublockResult(
    val dryBeanKg: Double,
    val wetBeanKg: Double,
    val soyMilkKg: Double,
    val okaraKg: Double,
    val errorCode: Int,
    val message: String,
) {
    /** 是否可用：错误码为 0 才算形制成立，下游只吃可用记录。 */
    val isValid: Boolean
        get() = errorCode == TofublockCode.OK

    /** 出浆折干率：每公斤干豆折出多少公斤豆浆，用于跨批次比较磨浆松紧。 */
    val milkPerDry: Double
        get() = if (wetBeanKg > 0.0) soyMilkKg / wetBeanKg else 0.0
}

/** 豆料等级：按含水率把泡好的豆料分三档，供排产时优先安排饱满豆。 */
object TofublockGrade {
    /** 饱满：含水率高，吸胀充分，磨浆出浆率稳。 */
    const val FULL = 1

    /** 正常：含水率居中，工艺表现平稳。 */
    const val NORMAL = 2

    /** 偏干：含水率偏低，可能没泡透，需延长浸泡或补泡。 */
    const val DRY = 3

    /** 饱满档含水率下限：达到此值视为吸胀充分。 */
    const val FULL_MIN = 0.55

    /** 偏干档含水率上限：低于此值视为没泡透。 */
    const val DRY_MAX = 0.40
}

/** 等级判定结果：编号、中文名、判定理由，理由写清落档依据便于复核。 */
data class TofublockGradeResult(
    val gradeCode: Int,
    val gradeName: String,
    val reason: String,
)

/**
 * 错误码到中文说明的对照：宿主报错与统计分组共用同一套文案，避免两处口径漂移。
 */
object TofublockMessage {
    /** 按码取说明；未知码兜底为“未知错误”，不返回 null。 */
    fun describe(code: Int): String = when (code) {
        TofublockCode.OK -> "形制成立"
        TofublockCode.DRY_NEG -> "干豆重为负"
        TofublockCode.DRY_NAN -> "干豆重为 NaN"
        TofublockCode.RATIO_NONPOS -> "浸泡倍数非正"
        TofublockCode.RATIO_OUT -> "浸泡倍数越界"
        TofublockCode.MOISTURE_NAN -> "含水率为 NaN"
        TofublockCode.MOISTURE_RANGE -> "含水率不在 [0,1]"
        else -> "未知错误码"
    }
}

/** 等级编号到中文名对照：与错误码文案分开，避免排障口径与等级口径混用。 */
object TofublockGradeName {
    /** 按编号取等级名；未知编号兜底为“未定档”，不返回 null。 */
    fun of(code: Int): String = when (code) {
        TofublockGrade.FULL -> "饱满"
        TofublockGrade.NORMAL -> "正常"
        TofublockGrade.DRY -> "偏干"
        else -> "未定档"
    }
}
