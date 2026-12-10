package io.legado.app.core.host.dancesleeveform

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * 舞姿形态（水袖）模型层。
 * 口径：输入水袖长、身轴倾角、步距，换算展开弧长、轨迹半径、随动延迟。
 * 本层只承载数据与边界常量，不做换算；换算统一收口在 Host，便于逐字对账。
 */

/** 舞姿形态输入：三个量纲均为实数，单位见字段注释。 */
data class DanceSleeveFormInput(
    val sleeveLen: Double,
    val tiltDeg: Double,
    val step: Double
) {
    /** 袖长（厘米）：水袖展开后的可见长度；约定必须为正数。 */
    val sleeveLenLabel: String get() = "袖长厘米"

    /** 身轴倾角（度）：躯干相对直立轴线的偏角，前倾记正、后仰记负；约定 [-90, 90]。 */
    val tiltLabel: String get() = "倾角度"

    /** 步距（厘米）：一脚落地到另一脚落地的横向跨度；约定非负。 */
    val stepLabel: String get() = "步距厘米"
}

/** 舞姿形态输出：几何量 + 错误码。code 为 0 表示有效，其余见 [DanceSleeveFormCode]。 */
data class DanceSleeveFormOutput(
    val arcLength: Double,
    val radius: Double,
    val followDelay: Double,
    val code: Int,
    val message: String
) {
    /** 是否有效：错误码为 0 才允许上游把几何量送入舞阵排序。 */
    val ok: Boolean get() = code == 0

    /** 无效时三个几何量统一回落为 0，避免上游读到 NaN 继续传播。 */
    fun sanitized(): DanceSleeveFormOutput =
        if (ok) this else copy(arcLength = 0.0, radius = 0.0, followDelay = 0.0)
}

/** 错误码集中定义：Host 判定与测试断言共用同一张表，禁止散落魔法数字。 */
object DanceSleeveFormCode {
    /** 有效。 */
    const val OK = 0

    /** 袖长缺失（NaN）、非正或超出袖长上限。 */
    const val ERR_SLEEVE = 1

    /** 倾角为 NaN，或落在 [-90, 90] 区间之外。 */
    const val ERR_TILT = 2

    /** 步距为 NaN、负值或超出步距上限。 */
    const val ERR_STEP = 3

    /** 任一输入为极巨值，参与三角运算有溢出风险，按越界处理而不是硬算。 */
    const val ERR_EXTREME = 4
}

/** 几何边界与默认回落值：所有阈值在此单点维护，改口径只动这一处。 */
object DanceSleeveFormBounds {
    /** 袖长下限（不含）：袖长必须大于 0。 */
    const val SLEEVE_MIN = 0.0

    /** 袖长上限（含）：超过视为极巨，不参与扇形弧长计算。 */
    const val SLEEVE_MAX = 5000.0

    /** 倾角下界（含，度）。 */
    const val TILT_MIN = -90.0

    /** 倾角上界（含，度）。 */
    const val TILT_MAX = 90.0

    /** 步距下限（含，厘米）。 */
    const val STEP_MIN = 0.0

    /** 步距上限（含，厘米）。 */
    const val STEP_MAX = 5000.0

    /** 极巨阈值：绝对值超过该值一律判 ERR_EXTREME，防止 sin/cos 输入放大成 Inf。 */
    const val EXTREME = 1.0E9

    /** 兜底袖长（厘米）：无效输入回落时使用，取古典水袖常见中长。 */
    const val FALLBACK_SLEEVE = 120.0

    /** 兜底倾角（度）：直立。 */
    const val FALLBACK_TILT = 0.0

    /** 兜底步距（厘米）。 */
    const val FALLBACK_STEP = 30.0

    /** 角度转弧度：常量抽出，避免各处重复写 PI / 180。 */
    const val DEG_TO_RAD = PI / 180.0

    /** 偏差小变势上界（综合幅度）：低于此值归小变势。 */
    const val DELTA_BAND_SMALL = 40.0

    /** 偏差中变势上界（综合幅度）：介于小变势上界与此值之间归中变势，超出归大变势。 */
    const val DELTA_BAND_MID = 100.0
}

/** 古典袖姿预设：垂袖 / 扬袖 / 甩袖，各给典型袖长、倾角与步距，供编舞起手式取用。 */
enum class DanceSleevePreset(
    val presetName: String,
    val sleeveLen: Double,
    val tiltDeg: Double,
    val step: Double
) {
    /** 垂袖：直立松袖，步距收小。 */
    HANG("垂袖", 100.0, 0.0, 20.0),

    /** 扬袖：躯干前倾扬臂，袖长略增。 */
    RAISE("扬袖", 120.0, 35.0, 25.0),

    /** 甩袖：大倾角大步距，袖梢甩开最远。 */
    FLING("甩袖", 150.0, 60.0, 40.0);

    /** 按名反查预设；未知名回落垂袖，保证调用方拿不到 null。 */
    companion object {
        fun byName(name: String?): DanceSleevePreset =
            entries.firstOrNull { it.name == name } ?: HANG
    }
}

/** 两条舞姿的偏差描述：三项几何量差值与综合偏差幅度。 */
data class DanceSleeveFormDelta(
    val arcDiff: Double,
    val radiusDiff: Double,
    val delayDiff: Double,
    val magnitude: Double
)

/** 内部纯函数工具：判定与换算共用，保持 Host 可读。 */
internal object DanceSleeveFormMath {

    /** 是否为缺失值：NaN 视为缺失，走错误码而不是抛异常。 */
    fun isNaN(x: Double): Boolean = x.isNaN()

    /** 是否为有限值：Inf 与 NaN 都不算有限。 */
    fun isFinite(x: Double): Boolean = x.isFinite()

    /** 绝对值越巨判定：超过 [DanceSleeveFormBounds.EXTREME] 即视为不可算。 */
    fun isExtreme(x: Double): Boolean = abs(x) > DanceSleeveFormBounds.EXTREME

    /** 倾角弧度化：Host 算弧长与投影前先过这一步。 */
    fun toRad(tiltDeg: Double): Double = tiltDeg * DanceSleeveFormBounds.DEG_TO_RAD

    /** 扇形弧长：以袖长为半径、倾角绝对值为圆心角；倾角 0 时袖身垂落，弧长为 0。 */
    fun arcOf(sleeveLen: Double, tiltDeg: Double): Double =
        sleeveLen * abs(toRad(tiltDeg))

    /** 水平轨迹半径：袖长水平投影 + 半步内收余量；cos 在 [-90,90] 内非负。 */
    fun radiusOf(sleeveLen: Double, tiltDeg: Double, step: Double): Double =
        sleeveLen * cos(toRad(tiltDeg)) + step / 2.0

    /**
     * 随动延迟（单位：拍）。
     * 为什么这样算：水袖滞后躯干，滞后量随袖长、倾角增大，随步距前移被抵消；
     * 分母加 1.0 防止步距为 0 时除零；基础项 0.15 拍保证直立也有可闻的袖梢摆动。
     */
    fun delayOf(sleeveLen: Double, tiltDeg: Double, step: Double): Double {
        val sinTerm = sin(abs(toRad(tiltDeg)))
        return 0.15 + sleeveLen * sinTerm / (step + 1.0)
    }

    /**
     * 两条舞姿偏差：逐项取差，综合幅度用三项绝对值之和度量。
     * 适用条件：两条均为有效结果；无效结果的几何量已清零，差值仅作参考。
     */
    fun deltaOf(a: DanceSleeveFormOutput, b: DanceSleeveFormOutput): DanceSleeveFormDelta {
        val arc = a.arcLength - b.arcLength
        val radius = a.radius - b.radius
        val delay = a.followDelay - b.followDelay
        return DanceSleeveFormDelta(
            arcDiff = arc,
            radiusDiff = radius,
            delayDiff = delay,
            magnitude = abs(arc) + abs(radius) + abs(delay)
        )
    }
}
