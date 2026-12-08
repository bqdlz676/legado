package io.legado.app.core.host.hoopbindstep

/**
 * 箍桶五道工序阶。
 * 为什么用枚举而不是整数常量：落阶判定要同时带序号与工序名，枚举可直接遍历出全阶顺序，
 * 测试也能按枚举逐条断言，避免整数与文案两处维护。
 */
enum class HoopStage(val order: Int, val label: String) {
    /** 第一阶：选板，挑纹理顺直、无节疤的木板备料。 */
    SELECT_BOARD(1, "选板"),

    /** 第二阶：刨弧，把木板内面刨成与桶身弧度一致的曲面。 */
    PLANE_ARC(2, "刨弧"),

    /** 第三阶：拼桶，木板围合成桶身并临时束紧。 */
    JOIN_BODY(3, "拼桶"),

    /** 第四阶：上箍，铁箍或竹箍压到对应箍位固定桶身。 */
    PUT_HOOP(4, "上箍"),

    /** 第五阶：试漏，盛水检验拼缝是否渗水。 */
    TEST_LEAK(5, "试漏"),
}

/** 箍桶分阶入参：当前箍位高度与桶身总高，单位厘米；非法形态由 Host 落码。 */
data class HoopStageInput(
    val heightCm: Double,
    val totalHeightCm: Double,
)

/** 落阶产出：命中工序、高度占比、对应箍位序号、错误码与说明；失败时回退确定默认值。 */
data class HoopStageResult(
    val stage: HoopStage,
    val ratio: Double,
    val bandIndex: Int,
    val errorCode: Int,
    val message: String,
)

/**
 * 分阶边界常量：四道边界把桶高方向切成五阶，取值为占总桶高的比例。
 * 为什么边界设在这四个位置：选板对应备料段、刨弧对应曲面加工段、拼桶对应围合段、
 * 上箍对应固定段、试漏对应收口段；比例按工序耗时经验分配，可随工艺调整。
 */
object HoopStageBoundaries {
    /** 第一/二阶边界：0.20，以下为选板。 */
    const val B1 = 0.20

    /** 第二/三阶边界：0.45，以下为刨弧。 */
    const val B2 = 0.45

    /** 第三/四阶边界：0.70，以下为拼桶。 */
    const val B3 = 0.70

    /** 第四/五阶边界：0.90，以下为上箍，及以上为试漏。 */
    const val B4 = 0.90

    /** 四档箍位距桶底的高度比例：口、腰上、腰下、底各一道，与工序段错开布置。 */
    val BAND_FRACTIONS: List<Double> = listOf(0.12, 0.38, 0.64, 0.88)
}

/** 分阶错误码表，集中登记便于测试逐条对照。 */
object HoopStageCode {
    /** 落阶成功。 */
    const val OK = 0

    /** 桶高非有限值（NaN 或无穷）。 */
    const val ERR_HEIGHT_NOT_FINITE = 201

    /** 当前箍位高度非有限值。 */
    const val ERR_POSITION_NOT_FINITE = 202

    /** 桶高小于等于零，无法算比例。 */
    const val ERR_TOTAL_HEIGHT_NON_POSITIVE = 203

    /** 箍位高度为负，桶身内不存在该位置。 */
    const val ERR_POSITION_NEGATIVE = 204

    /** 箍位高出桶身，超出总高。 */
    const val ERR_POSITION_OVER_TOP = 205
}
