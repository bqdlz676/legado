package io.legado.app.core.host.brocadeform

/**
 * 锦幅形制注记（brocadeform）。
 *
 * 本模块绕开织机四包 loomshuttle / heddle / beater / warp，也不触碰提花四包
 * patterncard / cardchain / lacinghook / jacquardbar，只做织锦工艺量的折算注记：
 * 输入门幅、纬密、经线数，折出单幅面积、总投纬数、需经线总长。
 *
 * 折算口径（车间常用近似，不替排产系统做精确用料）：
 * - 单幅面积 = 门幅 × 匹长
 * - 总投纬数 = 纬密 × 匹长
 * - 需经线总长 = 经线数 × 匹长
 * - 反推经密 = 经线数 / 门幅（根/cm），门幅为 0 时记 0，不做除法
 */

/**
 * 错误码约定：一切越界以返回码交回上层，本模块内不抛异常。
 * 为什么用码而不是异常：注记层会被批量脚本反复调用，单条脏数据不该打断整批；
 * 上层按码分别提示，比捕获异常更可控。
 */
object FormCode {
    /** 折算通过 */
    const val OK = 0

    /** 入参含 NaN 或无穷，浮点脏值不参与任何乘法 */
    const val ERR_NAN = 1

    /** 门幅 / 纬密 / 经线数 / 匹长出现负数，物理量不可为负 */
    const val ERR_NEGATIVE = 2

    /** 门幅为 0，幅面退化，面积与经密都不成立 */
    const val ERR_ZERO_WIDTH = 3

    /** 纬密为 0，总投纬数无法成立 */
    const val ERR_ZERO_DENSITY = 4

    /** 匹长为 0，整幅退化成一条线 */
    const val ERR_ZERO_LENGTH = 6

    /** 超过本注记模块上限，判溢出；不做静默默认截断 */
    const val ERR_OVERFLOW = 5
}

/** 门幅上限（cm）：古代锦幅与现代绸幅均在此量级内，超此值交回特殊工艺单 */
const val FORM_MAX_WIDTH_CM = 1000.0

/** 纬密上限（根/cm）：普通提花锦常见上限的留余量口径 */
const val FORM_MAX_DENSITY = 500.0

/** 经线数上限：防止长整型乘法前的数值爆炸 */
const val FORM_MAX_WARP_ENDS = 1_000_000L

/** 匹长上限（cm）：约百米，注记模块不折算整卷料 */
const val FORM_MAX_LENGTH_CM = 10_000.0

/** 密度低档上限：纬密低于此值归低档。 */
const val DENSITY_LOW_MAX = 10.0

/** 密度中档上限：纬密不超过此值归中档，其余高档。 */
const val DENSITY_MID_MAX = 30.0

/**
 * 一条锦幅的折算结果。
 *
 * @param widthCm 门幅（cm）
 * @param density 纬密（根/cm，沿经向每厘米的投纬根数）
 * @param warpEnds 经线数（幅宽方向排布的经纱总根数）
 * @param lengthCm 匹长（cm）；未显式传入时按方幅约定取门幅
 * @param areaCm2 单幅面积 = 门幅 × 匹长
 * @param totalWefts 总投纬数 = 纬密 × 匹长
 * @param warpLengthCm 需经线总长 = 经线数 × 匹长
 * @param warpDensity 反推经密 = 经线数 / 门幅，门幅为 0 时记 0
 */
data class BrocadeFormModel(
    val widthCm: Double,
    val density: Double,
    val warpEnds: Long,
    val lengthCm: Double,
    val areaCm2: Double,
    val totalWefts: Double,
    val warpLengthCm: Double,
    val warpDensity: Double
) {
    /** 每平方厘米面积上的投纬根数，作为密度复核量；面积为 0 时记 0 */
    fun weftsPerArea(): Double =
        if (areaCm2 > 0.0) totalWefts / areaCm2 else 0.0

    /** 单根经线平均覆盖的幅宽（cm/根）；经线数为 0 时记 0 */
    fun widthPerWarp(): Double =
        if (warpEnds > 0) widthCm / warpEnds else 0.0

    /** 经密别名：经线数 / 门幅，供工艺单直接引用，与 warpDensity 同源 */
    fun warpEndsPerCm(): Double = warpDensity

    /** 面积折合平方尺（1 尺按 33.33cm 近似），供古锦注记与古制对照 */
    fun areaChi(): Double = areaCm2 / (33.33 * 33.33)

    /** 投纬折算复核：总投纬数应与面积乘面密度一致；面积为 0 时记 false */
    fun weftCountConsistent(): Boolean =
        if (areaCm2 > 0.0) kotlin.math.abs(weftsPerArea() * areaCm2 - totalWefts) <= 1e-6 else false

    /** 是否为通过折算的有效幅：所有派生量均为有限非负 */
    fun isValid(): Boolean =
        areaCm2.isFinite() && totalWefts.isFinite() && warpLengthCm.isFinite() &&
            areaCm2 >= 0.0 && totalWefts >= 0.0 && warpLengthCm >= 0.0
}

/** 空态模型：任何失败分支都回到这组零值，保证外壳内永不放 null */
val FORM_EMPTY_MODEL = BrocadeFormModel(
    widthCm = 0.0,
    density = 0.0,
    warpEnds = 0L,
    lengthCm = 0.0,
    areaCm2 = 0.0,
    totalWefts = 0.0,
    warpLengthCm = 0.0,
    warpDensity = 0.0
)
