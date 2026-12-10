package io.legado.app.core.host.zhushaform

/**
 * 采样环原始输入：墨滴落纸后在某一环带上测得的半径与不透明度。
 * 为什么用纯数据类：Model 层只承载事实、不做计算，便于 Host 幂等重算、Stats 快照前后对比。
 * 适用条件：半径与不透明度均由渲染层采样得到，本层只做合法性约束，不反推采样来源。
 */
data class InkRingSample(
    val radius: Double,
    val opacity: Double
)

/**
 * 校验错误码：越界一律走错误码返回，不抛异常。
 * 为什么不用异常：墨爆粒子链路在弱网与坏数据下必须继续出帧，抛异常会中断整条渲染流水线。
 * 每个错误码带一句中文说明，供排障日志直接落盘，不需要再反查枚举定义。
 */
enum class RingIssue(val description: String) {
    OK("采样合法"),
    RADIUS_NEGATIVE("半径为负，纸面不存在负半径"),
    RADIUS_NAN("半径为 NaN，插值或传感器失败残留"),
    RADIUS_INFINITE("半径无穷大，无法构成有限环带"),
    OPACITY_NAN("不透明度为 NaN"),
    OPACITY_OUT_OF_RANGE("不透明度落在 [0,1] 之外"),
    OPACITY_INFINITE("不透明度无穷大")
}

/**
 * 校验结果：原样保留采样，附带错误码与派生标记。
 * 为什么保留原始采样：排障时需要看到坏值本身，而不是被清洗成默认值后无从追溯。
 * 派生标记只做只读判断，不参与打分，避免 Model 层悄悄改写输入。
 */
data class RingValidated(
    val sample: InkRingSample,
    val issue: RingIssue
) {
    val isValid: Boolean get() = issue == RingIssue.OK

    /** 半径为 0：点状落墨，没有环带宽度，Host 按聚拢极限处理。 */
    val isZeroRadius: Boolean get() = isValid && sample.radius == 0.0

    /** 不透明度顶格：接近饱和墨色，渲染层可直接走浓墨粒子模板。 */
    val isSaturated: Boolean get() = isValid && sample.opacity >= RingBounds.OPACITY_MAX

    /** 不透明度见底：近乎清墨，渲染层可走淡金辉光模板。 */
    val isTransparent: Boolean get() = isValid && sample.opacity <= RingBounds.OPACITY_MIN
}

/**
 * 纸面常量与边界：集中存放，避免阈值散落在计算函数里被悄悄改动。
 * 为什么单独成对象：参考半径、外晕系数与透明度底线属于同一套纸面经验参数，改一处即可全链路过继。
 */
object RingBounds {
    const val OPACITY_MIN = 0.0
    const val OPACITY_MAX = 1.0
    const val REF_RADIUS = 3.0
    const val HALO_FACTOR = 0.6
    const val EPSILON = 1e-9
}

/**
 * Model 层校验器：纯函数、无副作用。
 * 同一输入永远得到同一错误码，这是 Host 层幂等重算的前提条件。
 */
object RingValidator {

    /**
     * 校验单个采样环。
     * 为什么先判 NaN 与 Infinite 再判区间：NaN 与任何数值比较都为 false，
     * 若先走区间判断，NaN 会被误判成“在区间内”而放行。
     */
    fun validate(sample: InkRingSample): RingValidated {
        val radiusIssue = when {
            sample.radius.isNaN() -> RingIssue.RADIUS_NAN
            sample.radius.isInfinite() -> RingIssue.RADIUS_INFINITE
            sample.radius < 0.0 -> RingIssue.RADIUS_NEGATIVE
            else -> RingIssue.OK
        }
        if (radiusIssue != RingIssue.OK) {
            return RingValidated(sample, radiusIssue)
        }
        val opacityIssue = when {
            sample.opacity.isNaN() -> RingIssue.OPACITY_NAN
            sample.opacity.isInfinite() -> RingIssue.OPACITY_INFINITE
            sample.opacity < RingBounds.OPACITY_MIN || sample.opacity > RingBounds.OPACITY_MAX ->
                RingIssue.OPACITY_OUT_OF_RANGE
            else -> RingIssue.OK
        }
        return RingValidated(sample, opacityIssue)
    }

    /** 错误码说明直取枚举描述，日志与空态提示共用同一份口径，避免两处文案漂移。 */
    fun describe(issue: RingIssue): String = issue.description

    /** 有限性判断：半径与不透明度共用，NaN 与无穷都视为非有限。 */
    private fun nonFinite(value: Double): Boolean = value.isNaN() || value.isInfinite()

    /** 供 Host 探测采样是否可参与有限计算，不改变校验结论。 */
    fun isComputable(sample: InkRingSample): Boolean {
        return !nonFinite(sample.radius) && !nonFinite(sample.opacity)
    }
}
