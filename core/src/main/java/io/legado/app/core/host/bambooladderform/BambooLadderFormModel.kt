package io.legado.app.core.host.bambooladderform

/**
 * 竹梯梯身形制模型（bambooladderform）。
 *
 * 口径：本包只做梯作工艺注记，绕开竹编、竹刻、鸟笼、竹筷、蒸笼诸包，
 * 也不涉及营造、廊庑四包。输入梯长（竖直登高投影）、边梃径、步距，
 * 推导踏步数、横档需量、梯面斜长与用料绑扎量；越界一律返回错误码，
 * 不抛异常、不除零。
 */

/**
 * 工艺常量与取值边界。
 * 边界取自传统竹梯下料的经验区间：梯长过短无处立足，过长梃身易弯；
 * 梃径过细承不住人，过粗绑扎不紧且费竹；步距过密踏感零碎，过疏抬腿吃力。
 */
object FormCraft {

    /** 梯长下限（毫米）：低于此值只能作矮凳，不称梯。 */
    const val RISE_MIN_MM: Double = 300.0

    /** 梯长上限（毫米）：手工竹梃不宜超六米，否则中段挠度失控。 */
    const val RISE_MAX_MM: Double = 6000.0

    /** 边梃径下限（毫米）：两根主梃直径的下限。 */
    const val DIAM_MIN_MM: Double = 10.0

    /** 边梃径上限（毫米）：老竹粗梃的上限，再粗已属木作范畴。 */
    const val DIAM_MAX_MM: Double = 80.0

    /** 步距下限（毫米）：相邻踏棍中心竖直间距的下限。 */
    const val SPACING_MIN_MM: Double = 150.0

    /** 步距上限（毫米）：成人抬腿舒适间距的上限。 */
    const val SPACING_MAX_MM: Double = 400.0

    /** 端档数：无论踏步多少，首末各加一档横木收束梃身，防止梃头劈裂。 */
    const val END_CROSSBARS: Int = 2

    /** 踏棍跨梃内距（毫米）：两梃之间可落脚的净宽，按单人梯取定值。 */
    const val RUNG_SPAN_MM: Double = 400.0

    /** 踏棍两端出头（毫米）：每端探出梃身，供绑扎缠篾受力。 */
    const val RUNG_HEAD_MM: Double = 20.0

    /** 每根踏棍绑扎点数：左右梃交接处各一点，共两点。 */
    const val LASH_POINTS_PER_RUNG: Int = 2

    /** 舒适步距中线（毫米）：落在此附近标注踏感均匀，偏近两端另作提醒。 */
    const val SPACING_COMFORT_MM: Double = 250.0

    /** 舒适步距容差（毫米）：与中线相差不超过此值即记舒适。 */
    const val SPACING_TOLERANCE_MM: Double = 50.0

    /** 梃身端头加长（毫米）：每根梃上下各留端头，便于截头绑扎。 */
    const val STILE_END_ALLOWANCE_MM: Double = 60.0

    /** 竹材估算密度系数（千克每米梃长，按常规老竹折算的经验值）。 */
    const val BAMBOO_WEIGHT_PER_MM: Double = 0.00012
}

/** 错误码字典：与校验顺序一一对应，调用方按码分流，不靠异常传话。 */
object FormErrorCode {

    /** 成形成功，无错。 */
    const val OK: Int = 0

    /** 梯长非正。 */
    const val RISE_NOT_POSITIVE: Int = 1

    /** 边梃径非正。 */
    const val DIAM_NOT_POSITIVE: Int = 2

    /** 步距非正：兼作除零防护，步距为零禁止参与除法。 */
    const val SPACING_NOT_POSITIVE: Int = 3

    /** 梯长越界（低于下限或高于上限）。 */
    const val RISE_OUT_OF_RANGE: Int = 4

    /** 边梃径越界。 */
    const val DIAM_OUT_OF_RANGE: Int = 5

    /** 步距越界。 */
    const val SPACING_OUT_OF_RANGE: Int = 6

    /** 参数含 NaN：非数不可参与下料计算。 */
    const val HAS_NAN: Int = 7
}

/**
 * 成形后的梯身规格。
 * 全部字段为值类型，缺失时由宿主填安全默认值，绝不为 null。
 */
data class FormSpec(

    /** 设计登高竖直投影长度（毫米）。 */
    val riseMm: Double,

    /** 主梃直径（毫米）。 */
    val stileDiameterMm: Double,

    /** 相邻踏棍中心间距（毫米）。 */
    val stepSpacingMm: Double,

    /** 踏步（踏棍）根数。 */
    val rungCount: Int,

    /** 横档需量：踏棍档加两端端档。 */
    val crossbarCount: Int,

    /** 梯面斜长：首末踏棍中心距加两端出头余量（毫米）。 */
    val faceSlopeMm: Double,

    /** 踏棍用料总长（毫米）：每棍跨距加两头出头，乘踏棍数。 */
    val rungStockLengthMm: Double,

    /** 绑扎点总数：每棍两点，左右梃交接处各一。 */
    val lashingPoints: Int,

    /** 两根梃身备料总长（毫米）：斜长加端头余量，乘两根。 */
    val stileStockLengthMm: Double,

    /** 估算整梯用料重量（千克）：梃棍总长乘经验密度系数。 */
    val estimatedWeightKg: Double,

    /** 错误码：0 表示成形成功。 */
    val errorCode: Int,

    /** 工艺注记：成形说明或越界原因。 */
    val note: String,
)

/**
 * 宿主状态机。
 * Idle：尚未收到参数；Computed：规格已成形；Failed：校验未过，带错误码与说明。
 * 状态本身不持有可变计数，累计量另由 FormStats 承担。
 */
sealed class FormState {

    /** 未开工：宿主刚实例化，无任何入参记录。 */
    object Idle : FormState()

    /** 成形：规格可直接交付下料。 */
    data class Computed(val spec: FormSpec) : FormState()

    /** 失败：参数越界或非法，message 面向工艺员可读，不抛异常。 */
    data class Failed(val code: Int, val message: String) : FormState()
}
