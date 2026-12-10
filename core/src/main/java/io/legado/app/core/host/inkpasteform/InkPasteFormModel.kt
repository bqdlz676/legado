package io.legado.app.core.host.inkpasteform

/**
 * 印泥盒身形制注记——模型层。
 * 为什么模型单列：Host 只做越界判定与几何计算，Stats 只做累计，数据形状先在这里钉死，
 * 后续换公式不改调用方。适用条件：仅描述单只圆柱形印泥盒的口径、内深、盖径与容泥量。
 */

/** 盒径（内口径，毫米）合法下限：小于此径连一方小印面都蘸不满，按残件处理。 */
const val MIN_DIAMETER_MM = 20.0
/** 盒径合法上限：超此径不便单手持盒钤盖，工艺注记判越界。 */
const val MAX_DIAMETER_MM = 160.0
/** 盒深（内深，毫米）合法下限：太浅存不住护发油，印泥表层易干结。 */
const val MIN_DEPTH_MM = 8.0
/** 盒深合法上限：太深则下层硃料被压实、翻不上来，杵搅不动。 */
const val MAX_DEPTH_MM = 60.0
/** 盖径合法下限，与盒径同口径起步，保证盖沿至少有一圈压边。 */
const val MIN_LID_DIAMETER_MM = 20.0
/** 盖径合法上限：盖沿外伸过多，取放时易磕碰崩口。 */
const val MAX_LID_DIAMETER_MM = 200.0
/** 单次钤印蘸泥量（立方毫米）：按中小号印面蘸泥一次的经验值取定，供可钤次数估算。 */
const val PER_STAMP_MM3 = 60.0
/** 毫升与立方毫米换算常数：1 mL = 1000 mm³。 */
const val MM3_PER_ML = 1000.0

/**
 * 形制判定错误码。
 * 为什么用整数码而不是抛异常：注记流程要对越界盒样逐条留档，抛异常会打断批量遍历；
 * 上层按码分流即可，非法样也能落一条确定记录。
 */
object FormCode {
    /** 全部参数合法，派生量可直接采用。 */
    const val OK = 0
    /** 盒径不在 [MIN, MAX] 内。 */
    const val ERR_DIAMETER = 1
    /** 盒深不在 [MIN, MAX] 内。 */
    const val ERR_DEPTH = 2
    /** 盖径不在 [MIN, MAX] 内。 */
    const val ERR_LID = 3
    /** 盖径小于盒径，盖沿密封面宽为负，扣不住盒身。 */
    const val ERR_LID_NARROW = 4
    /** 任一参数为 NaN 或无穷大，无法参与几何运算。 */
    const val ERR_NAN = 5
}

/**
 * 单只印泥盒的形制结果。
 * 越界时输入原样保留便于追溯，派生量给安全缺省值；本类型恒可构造，不存在空引用。
 *
 * @property diameterMm 输入盒径（内口径，毫米）
 * @property depthMm 输入盒深（内深，毫米）
 * @property lidDiameterMm 输入盖径（毫米）
 * @property volumeMm3 内腔容泥体积（立方毫米），越界时记 0
 * @property capacityMl 内腔容泥体积（毫升），由 volumeMm3 换算
 * @property rimWidthMm 盖沿密封面宽（毫米），即盖径与盒径半径之差
 * @property stamps 单盒按经验蘸泥量折算的可钤印次数，向下取整
 * @property code 判定错误码，见 [FormCode]
 * @property note 人话判语，说明越界原因或合格结论
 */
data class InkPasteFormModel(
    val diameterMm: Double,
    val depthMm: Double,
    val lidDiameterMm: Double,
    val volumeMm3: Double,
    val capacityMl: Double,
    val rimWidthMm: Double,
    val stamps: Long,
    val code: Int,
    val note: String,
)

/** 盒壁参考厚度（毫米）：估算盒身用料时，口径之外另留一圈壁厚。 */
const val WALL_THICKNESS_MM = 3.0
/** 盖口参考间隙（毫米）：间隙过大盖沿松旷，过小扣合紧涩，取经验中值。 */
const val LID_CLEARANCE_MM = 0.5

/**
 * 两只盒子的形制对比结果。
 *
 * @property capacityDeltaMl 容量差（左减右），毫升
 * @property rimDeltaMm 密封面宽差（左减右），毫米
 * @property stampsDelta 可钤次数差（左减右）
 * @property larger 容量较大的一方编号提示，"left"/"right"/"tie"
 * @property note 对比人话判语
 */
data class FormCompareModel(
    val capacityDeltaMl: Double,
    val rimDeltaMm: Double,
    val stampsDelta: Long,
    val larger: String,
    val note: String,
)
