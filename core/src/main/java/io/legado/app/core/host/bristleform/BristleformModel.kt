package io.legado.app.core.host.bristleform

/**
 * 笔锋形态层模型：输入笔锋长、锋径、含墨量，裁决出墨斜率、可写字数与锋尖衰减。
 * 本层只做纯数值推演，不碰平台、不碰 IO，越界交由 Host 归错误码，不在模型内抛异常。
 */

/** 笔锋形态输入；三项均以双精度承载，非有限值与越界值在 Host 阶段统一裁决。 */
data class BristleformInput(
    val tipLengthMm: Double,
    val tipDiameterMm: Double,
    val inkCapacityMg: Double
)

/** 锋长档位：按参考锋长把笔锋归入短锋、中锋、长锋，供文案与统计分层使用。 */
enum class BristleformLengthClass(val label: String, val low: Double, val high: Double) {
    SHORT("短锋", 0.0, 15.0),
    MEDIUM("中锋", 15.0, 35.0),
    LONG("长锋", 35.0, Double.MAX_VALUE);

    /** 档位判定左闭右开；上一档的上界即下一档的下界，等值归属在调用点写死。 */
    fun covers(value: Double): Boolean = value >= low && value < high
}

/** 锋径档位：细、中、粗三档，粗细决定储墨通道宽度，间接影响出墨斜率。 */
enum class BristleformDiameterClass(val label: String, val low: Double, val high: Double) {
    FINE("细锋", 0.0, 1.2),
    NORMAL("中锋", 1.2, 3.0),
    COARSE("粗锋", 3.0, Double.MAX_VALUE);

    /** 同样左闭右开，边界值归入较粗一档，避免两档争抢同一条边界。 */
    fun covers(value: Double): Boolean = value >= low && value < high
}

/** 锋尖衰减档位：按衰减系数把笔毫状态归入坚挺、均衡、易散三档。 */
enum class BristleformWearStage(val label: String, val low: Double, val high: Double) {
    FIRM("坚挺", 0.0, 0.34),
    BALANCED("均衡", 0.34, 0.67),
    WISPY("易散", 0.67, 1.01);

    /** 衰减系数被夹在 0..1 之间，高档上界放宽到 1.01 以容下浮点残余。 */
    fun covers(value: Double): Boolean = value >= low && value < high
}

/** 出墨速率档位：按斜率把落墨节奏归入缓墨、匀墨、涌墨三档，供节奏提示取用。 */
enum class BristleformSlopeBand(val label: String, val low: Double, val high: Double) {
    SLOW("缓墨", 0.0, 0.2),
    STEADY("匀墨", 0.2, 0.8),
    RUSH("涌墨", 0.8, Double.MAX_VALUE);

    /** 斜率档位同样左闭右开，边界值归入更高一档，避免两档并列。 */
    fun covers(value: Double): Boolean = value >= low && value < high
}

/** 裁决结果：数值字段在错误路径回落定标零值，文案字段永远给确定短句，不出现 null。 */
data class BristleformResult(
    val inkFlowSlope: Double,
    val writableChars: Int,
    val tipDecay: Double,
    val residualInkMg: Double,
    val lengthLabel: String,
    val diameterLabel: String,
    val wearLabel: String,
    val slopeBandLabel: String,
    val errorCode: Int,
    val message: String
)

/** 错误码定标：集中常量便于测试做等值断言，也避免算式里散落魔法数。 */
object BristleformCode {
    /** 正常出墨。 */
    const val OK = 0

    /** 笔锋长度越界：短于最短锋或长于最长锋。 */
    const val ERR_LENGTH = 1

    /** 锋径越界：细于毫针或粗于笔柄。 */
    const val ERR_DIAMETER = 2

    /** 含墨量越界：低于最低含墨或高于储墨上限。 */
    const val ERR_INK = 3

    /** 入参非有限值：NaN 或正负无穷，统一归这一类，不在算式里继续传播。 */
    const val ERR_NONFINITE = 4
}

/** 参考定标：以常规兼毫为基准，后续系数都相对它换算；换笔型只调这一组常量。 */
object BristleformRef {
    /** 参考锋长 mm：兼毫常规出锋长度。 */
    const val REF_LENGTH_MM = 25.0

    /** 参考锋径 mm：常规笔肚直径。 */
    const val REF_DIAMETER_MM = 2.0

    /** 每字标准耗墨 mg：按一笔一字的含墨余量反推的定标值。 */
    const val REF_CHAR_INK_MG = 0.15

    /** 锋长合法下界 mm，短于此视为秃笔残毫。 */
    const val MIN_LENGTH = 2.0

    /** 锋长合法上界 mm，长于此已属长锋特例，不在本层通用口径内。 */
    const val MAX_LENGTH = 80.0

    /** 锋径合法下界 mm，细于此无法储墨。 */
    const val MIN_DIAMETER = 0.1

    /** 锋径合法上界 mm，粗于此已是排笔，不按单锋处理。 */
    const val MAX_DIAMETER = 10.0

    /** 含墨合法下界 mg，低于此量无法落一字。 */
    const val MIN_INK = 0.1

    /** 含墨合法上界 mg，高于此量笔肚挂不住墨。 */
    const val MAX_INK = 200.0
}
