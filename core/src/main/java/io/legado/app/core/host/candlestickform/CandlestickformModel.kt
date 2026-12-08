package io.legado.app.core.host.candlestickform

/**
 * 烛台形制推算的输入与结果模型。
 *
 * 为什么模型单独成文件：Host 只做校验与调度，Stats 只做批量汇总，
 * 几何口径、错误码、工艺上限集中在本文件；以后换称重模型时，
 * 外层调用方不必跟着改签名。
 *
 * 适用条件：本模型面向桌面台式铜锡烛台的工艺注记，不是结构力学精算；
 * 输入均为毫米长度量，质量用相对比例即可，不需要绝对克重。
 */

/** 错误码口径：0 表示推算有效；其余为越界或非法，Host 一律回写码值、不抛异常。 */
object FormCode {
    /** 推算有效，结果字段可用。 */
    const val OK = 0

    /** 座盘径非正、非有限或低于容差。 */
    const val ERR_BASE = 1

    /** 立杆高非正、非有限或低于容差。 */
    const val ERR_SHAFT = 2

    /** 烛插座径非正、非有限或套接余量不足。 */
    const val ERR_SOCKET = 3

    /** 任一尺寸超出工艺上限，属极巨件，不再推算。 */
    const val ERR_OVERSIZE = 4

    /** 入参含 NaN 或无穷大，无法参与算术。 */
    const val ERR_NAN = 5
}

/**
 * 工艺上下限与容差（单位：毫米）。
 * 上限来自传统台式烛台常见料幅；超过上限按极巨件兜底，避免几何推算放大失真。
 * EPS 用来把“贴零”的脏数据判成非正，而不是拿去做除法。
 */
object FormLimit {
    /** 座盘径上限：超过此值已属落地大型烛台，不在本注记口径内。 */
    const val BASE_MAX = 500.0

    /** 立杆高上限：超过此值头重脚轻风险超出简化模型覆盖范围。 */
    const val SHAFT_MAX = 800.0

    /** 烛插座径上限：插座只是承蜡小口，过大说明形制录入有误。 */
    const val SOCKET_MAX = 120.0

    /** 数值容差：绝对值小于此值按零处理，防止除零。 */
    const val EPS = 1.0e-6

    /** 插座与蜡烛之间的单边装配间隙，毫米；蜡烛直径必须小于插座内径减两侧间隙。 */
    const val SOCKET_CLEARANCE = 1.5

    /** 经验厚径比：座盘厚度取座盘径的 8%，用于估底盘重心高度。 */
    const val BASE_THICK_RATIO = 0.08

    /** 蜡烛直径相对底盘径的稳定比例上限：蜡烛宽不过底盘约三分之一强，避免头重脚轻。 */
    const val CANDLE_STABLE_RATIO = 0.35

    /** 弱底盘判定角（度）：稳定角低于此值判底盘弱；Host 画像与 Stats 计数共用同一阈值。 */
    const val WEAK_BASE_ANGLE_DEG = 20.0
}

/**
 * 质量模型的经验系数。
 * 为什么质量只取相对比例：本注记不称绝对克重，重心与稳定角只对质量分布敏感，
 * 省略密度与绝对厚度不影响排序与档位判断；系数写在这里便于统一回源。
 */
object FormMassRatio {
    /** 立杆质量系数：细杆横截面积随底盘径略收窄，质量 = 杆高 × 底盘径 × 该系数。 */
    const val SHAFT_FACTOR = 0.05

    /** 插座质量系数：顶部小盘质量随孔径平方乘该系数。 */
    const val SOCKET_FACTOR = 0.5
}

/**
 * 一次形制推算的确定结果。
 *
 * 为什么非法入参也返回本对象：调用方（排序、汇总、界面注记）统一按对象取值，
 * 不靠 try/catch 分支；无效记录用 code 与 valid 标明，字段给安全默认 0.0。
 * 质量与几何中间量一并留痕，台账可回查重心是怎么算出来的。
 */
data class FormResult(
    /** 错误码，取值见 FormCode。 */
    val code: Int,
    /** 人读说明，写清本次判定理由，便于工艺台账追溯。 */
    val message: String,
    /** 原始座盘径（毫米），未通过校验时回写原值或 0.0。 */
    val baseD: Double,
    /** 原始立杆高（毫米）。 */
    val shaftH: Double,
    /** 原始烛插座径（毫米）。 */
    val socketD: Double,
    /** 估算重心高度（毫米，自座盘底面起算）；无效时为 0.0。 */
    val cgHeight: Double,
    /** 稳定角（度，自竖直方向起算的最大可倾角度）；无效时为 0.0。 */
    val stabilityAngleDeg: Double,
    /** 可承蜡烛直径上限（毫米）；无效时为 0.0。 */
    val candleDiamMax: Double,
    /** 座盘厚度（毫米），由厚径比估算；无效时为 0.0。 */
    val baseThickness: Double,
    /** 底盘等效相对质量；无效时为 0.0。 */
    val massBase: Double,
    /** 立杆等效相对质量；无效时为 0.0。 */
    val massShaft: Double,
    /** 插座等效相对质量；无效时为 0.0。 */
    val massSocket: Double,
    /** 三件等效质量之和；无效时为 0.0。 */
    val massTotal: Double
) {
    /** 有效判定：只有错误码为 OK 的记录才允许进入排序与批量汇总。 */
    val valid: Boolean
        get() = code == FormCode.OK

    /** 底盘半径（毫米），由座盘径折半；供稳定角与轮廓对照使用。 */
    val baseRadius: Double
        get() = baseD / 2.0
}

/**
 * 单件质量分解条目。
 * 为什么用条目表而不是三个散字段：台账展示与后续扩展（再加一件配重）都按表走，
 * 不必为每加一件改一次结果结构。
 */
data class FormBreakdown(
    /** 部件名：底盘 / 立杆 / 插座。 */
    val part: String,
    /** 该部件等效相对质量。 */
    val mass: Double,
    /** 该部件质量占三件总质量的比例；总质量贴零时为 0.0。 */
    val share: Double
)

/** 综合形制判定结果：供台账快速标注一件烛台的稳定画像。 */
enum class FormVerdict {
    /** 底盘稳、重心低，形制稳妥。 */
    STABLE,

    /** 重心偏高，顶部偏重，陈列需留意倾覆。 */
    TOP_HEAVY,

    /** 底盘偏窄，支撑面不足。 */
    WEAK_BASE
}
