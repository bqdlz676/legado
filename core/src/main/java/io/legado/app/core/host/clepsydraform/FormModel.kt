package io.legado.app.core.host.clepsydraform

import kotlin.math.PI

/**
 * 漏刻形制模型：只做授时器物注记，不接任何平台时钟与 IO。
 * 口径来源：圆柱漏壶泄流近似托里拆利定律，壶径、水位高、流孔径三项几何输入。
 */

/** 形制校验与计算的错误码；越界一律返回码，不抛异常。 */
enum class FormCode {
    /** 输入完整、计算成立。 */
    OK,

    /** 壶径非正有限值：直径必须大于 0 且不是 NaN/无穷。 */
    ERR_DIAMETER,

    /** 水位高非正有限值：水位必须大于 0，负水位由兜底包另行接管。 */
    ERR_HEIGHT,

    /** 流孔径为 0：孔口面积为零会触发除零，必须走错误码，禁止走到泄流公式。 */
    ERR_ORIFICE_ZERO,

    /** 流孔超界：孔口直径大于壶径，几何上不可能成立。 */
    ERR_ORIFICE_TOO_BIG,

    /** 刻度级数非法：分刻数必须落在 [MIN_DIVISIONS, MAX_DIVISIONS] 整数区间。 */
    ERR_DIVISIONS,

    /** 任一字段为 NaN 或无穷：非有限值不参与任何算术。 */
    ERR_NON_FINITE
}

/** 器物几何与刻度输入；全部为纯数值，缺失由调用方先在兜底包归一。 */
data class FormInput(
    /** 壶内直径，抽象长度单位，须 > 0。 */
    val diameter: Double,

    /** 起始水位高，抽象长度单位，须 > 0。 */
    val height: Double,

    /** 流孔直径，抽象长度单位，须 > 0 且不大于壶径。 */
    val orifice: Double,

    /** 壶身刻度分等份数，须为 1..MAX_DIVISIONS 的整数。 */
    val divisions: Int
)

/** 形制计算结果；错误码非 OK 时，数值字段给保守零值，保证调用方拿到确定对象。 */
data class FormResult(
    /** 本次结论对应的错误码。 */
    val code: FormCode,

    /** 泄流速度（托里拆利速度），抽象长度每抽象秒；不成立时记 0。 */
    val effluxVelocity: Double,

    /** 孔口截面面积，抽象长度平方；不成立时记 0。 */
    val orificeArea: Double,

    /** 壶身截面面积，抽象长度平方；不成立时记 0。 */
    val vesselArea: Double,

    /** 满壶储水量，抽象长度立方；不成立时记 0。 */
    val vesselVolume: Double,

    /** 稳态泄流流量，抽象长度立方每抽象秒；不成立时记 0。 */
    val flowRate: Double,

    /** 按当前水位恒压近似推算的满壶泄空时长，抽象秒；不成立时记 0。 */
    val fullDrainSeconds: Double,

    /** 相邻两道刻度之间的等高间距，抽象长度；不成立时记 0。 */
    val graduationSpacing: Double,

    /** 实际生效的刻度级数；非法时回退为 0。 */
    val divisionCount: Int,

    /** 计算过程中的注记条目，逐条说明口径与适用条件。 */
    val notes: List<String>
)

/** 单道刻度的落点：第 level 道刻度距壶底的高度，以及距起始水位的累计下降量。 */
data class FormGraduation(
    /** 刻度序号，从 1 起算，0 表示壶底基准线。 */
    val level: Int,

    /** 距壶底的累计高度。 */
    val heightFromBottom: Double,

    /** 相对起始水位的累计下降量。 */
    val dropFromStart: Double
)

/** 泄流分段复核点：按泄空时长比例记录剩余水量与剩余水位，供注记分段对照。 */
data class FormCheckpoint(
    /** 泄程比例 0..1，取四等分节点。 */
    val fraction: Double,

    /** 累计泄流时长（抽象秒）。 */
    val elapsedSeconds: Double,

    /** 该节点剩余储水量。 */
    val remainingVolume: Double,

    /** 该节点剩余水位高。 */
    val remainingHeight: Double
)

/** 分段复核比例表：四等分覆盖全泄程，末点为泄空时刻。 */
object FormCheckpointTable {
    val FRACTIONS: List<Double> = listOf(0.25, 0.5, 0.75, 1.0)
}

/** 形制常量集中登记：数值口径只在此处调整，避免散落在公式里。 */
object FormBoundary {
    /** 重力加速度取抽象常数；本包只注记器物，不做真实现场标定。 */
    const val GRAVITY: Double = 9.8

    /** 刻度级数下限：至少分一刻，否则间距公式无意义。 */
    const val MIN_DIVISIONS: Int = 1

    /** 刻度级数上限：过密会使间距低于读数分辨能力，截断在此数。 */
    const val MAX_DIVISIONS: Int = 4096

    /** 孔径与壶径比值的容差：允许工艺误差内贴边，超出判超界。 */
    const val ORIFICE_TOLERANCE: Double = 1.000001
}

/** 有限值判定工具：NaN 与 ±Inf 一律视为非法，先于大小比较拦截。 */
object FormGuard {

    /** 判断一个双精度数是否为有限且可参与算术。 */
    fun isFinite(value: Double): Boolean = value.isFinite()

    /** 判断是否为正有限值：有限且大于 0；适用所有几何长度输入。 */
    fun isPositiveFinite(value: Double): Boolean = value.isFinite() && value > 0.0

    /** 判断是否为非负有限值：时长、误差类输入允许取 0，但不许 NaN/无穷。 */
    fun isNonNegativeFinite(value: Double): Boolean = value.isFinite() && value >= 0.0

    /** 把非法浮点统一收敛为 0，保证结果对象字段不出现 NaN 透出。 */
    fun clampToZero(value: Double): Double = if (value.isFinite()) value else 0.0
}

/** 几何量公式集中处：Host 只负责校验与拼装，公式细节收在本对象内便于复核。 */
object FormGeometry {

    /** 圆截面面积：π/4 × 直径平方；直径已由上层保证为正有限值。 */
    fun circleArea(diameter: Double): Double = PI / 4.0 * diameter * diameter

    /** 圆柱储水量：截面面积 × 水位高；适用于直筒壶，渐缩壶形不在本包口径内。 */
    fun cylinderVolume(vesselArea: Double, height: Double): Double = vesselArea * height

    /** 托里拆利泄流速度：sqrt(2gh)；水位低时速度趋零，与实测偏小的偏差属近似适用范围。 */
    fun effluxVelocity(height: Double, gravity: Double): Double =
        kotlin.math.sqrt(2.0 * gravity * height)

    /** 稳态流量：孔口面积 × 泄流速度；未计入孔口收缩系数，注记为理论上限流量。 */
    fun steadyFlow(orificeArea: Double, velocity: Double): Double = orificeArea * velocity

    /** 泄空时长：储水量 / 稳态流量；流量为 0 时上层已拦截，此处不再除零。 */
    fun drainTime(volume: Double, flow: Double): Double = volume / flow

    /** 等高刻度间距：圆柱壶横截面积恒定，等时下降对应等高间距；分刻数已校验为正整数。 */
    fun spacing(height: Double, divisions: Int): Double = height / divisions
}
