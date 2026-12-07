package io.legado.app.core.host.bellclockblank

/**
 * 六种兜底模型：空漏壶、零流孔、负水位、全 NaN、极巨、极微各返确定对象。
 * 口径原则：禁止 null 透出、禁止抛异常；非法输入在 Host 内归一为安全缺省值。
 */

/** 六类兜底输入；外加 NORMAL 表示校验通过的正常器物。 */
enum class BlankKind {
    /** 空漏壶：三项几何量全部缺省（null）。 */
    EMPTY_VESSEL,

    /** 零流孔：流孔径为 0，泄流公式会除零，必须兜底。 */
    ZERO_ORIFICE,

    /** 负水位：水位高小于 0，物理上不成立。 */
    NEGATIVE_HEIGHT,

    /** 参数全 NaN：三项均为非数值，不能参与任何比较与算术。 */
    ALL_NAN,

    /** 极巨：任一项超过上限，数值可能溢出后续运算。 */
    OVERSIZE,

    /** 极微：任一项低于下限，读数分辨力不足。 */
    TINY,

    /** 正常输入：未触发任何兜底条件。 */
    NORMAL
}

/** 诊断级别：NORMAL 可直接用，WATCH 需复核，DEGRADED 只能按缺省值注记。 */
enum class BlankLevel {
    NORMAL,
    WATCH,
    DEGRADED
}

/** 兜底输入：几何量允许为 null 表示缺省；note 为调用方附记，不参与判定。 */
data class BlankInput(
    val diameter: Double?,
    val height: Double?,
    val orifice: Double?,
    val note: String
)

/** 兜底报告：所有数值字段为有限安全值，字符串字段非空，绝不返回 null。 */
data class BlankReport(
    val kind: BlankKind,
    val level: BlankLevel,
    /** 结论码，与 kind 同名入档，便于日志对照。 */
    val code: String,
    val safeDiameter: Double,
    val safeHeight: Double,
    val safeOrifice: Double,
    val message: String,
    val advice: String
)

/** 兜底阈值与缺省值集中登记；调整口径只改此处。 */
object BlankBoundary {
    /** 极巨上限：超过此值按越界处理，安全值回收到上限。 */
    const val MAX_VALUE: Double = 1e6

    /** 极微下限：低于此值按分辨力不足处理，安全值回收到下限。 */
    const val MIN_VALUE: Double = 1e-3

    /** 缺省壶径；空漏壶与非法值统一回退到此值。 */
    const val DEFAULT_DIAMETER: Double = 1.0

    /** 缺省水位高。 */
    const val DEFAULT_HEIGHT: Double = 1.0

    /** 缺省流孔径。 */
    const val DEFAULT_ORIFICE: Double = 0.1
}

/** 阈值快照：把兜底边界与缺省值打包入档，便于复核本次判定用的口径。 */
data class BlankThresholdSnapshot(
    val maxValue: Double,
    val minValue: Double,
    val defaultDiameter: Double,
    val defaultHeight: Double,
    val defaultOrifice: Double
)

/** 建议文案登记：六类兜底各固定一条处置建议，文案集中管理便于统一修订。 */
object BlankAdviceBook {

    /** 按类别取处置建议；NORMAL 给可直接用的提示。 */
    fun adviceFor(kind: BlankKind): String = when (kind) {
        BlankKind.EMPTY_VESSEL -> "补录壶径、水位与流孔后再做形制计算"
        BlankKind.ZERO_ORIFICE -> "核查孔口是否堵塞或读数漏填"
        BlankKind.NEGATIVE_HEIGHT -> "复核水位基准面与读数符号"
        BlankKind.ALL_NAN -> "丢弃本次读数，重新采集几何量"
        BlankKind.OVERSIZE -> "核对单位是否混用，必要时换用更小量纲"
        BlankKind.TINY -> "检查读数分辨力，确认是否为微量级器物"
        BlankKind.NORMAL -> "可直接进入形制计算"
    }

    /** 按类别取注记文案；与建议分开，注记描述现象，建议描述动作。 */
    fun messageFor(kind: BlankKind): String = when (kind) {
        BlankKind.EMPTY_VESSEL -> "漏壶未登记任何几何量，按缺省器物注记"
        BlankKind.ZERO_ORIFICE -> "流孔径为零，泄流速率与时长公式不成立"
        BlankKind.NEGATIVE_HEIGHT -> "水位高为负值，超出器物物理范围"
        BlankKind.ALL_NAN -> "三项参数均为非数值，无法参与算术"
        BlankKind.OVERSIZE -> "参数超过极巨上限，已按上限回收"
        BlankKind.TINY -> "参数低于极微下限，已按下限托底"
        BlankKind.NORMAL -> "几何量在常用区间内"
    }
}

/** 判定与归一工具：所有分支都产出有限值，NaN 在入口即被识别。 */
object BlankGuard {

    /** 三项是否全部缺省（null）：空漏壶的判据。 */
    fun allAbsent(input: BlankInput): Boolean =
        input.diameter == null && input.height == null && input.orifice == null

    /** 三项非空但全部为 NaN：全 NaN 的判据。 */
    fun allNan(input: BlankInput): Boolean = listOfNotNull(
        input.diameter, input.height, input.orifice
    ).isNotEmpty() && listOfNotNull(
        input.diameter, input.height, input.orifice
    ).all { it.isNaN() }

    /** 任一项非有限（NaN/无穷）：非全 NaN 的单项坏值也归退化处理，避免漏网到正常档。 */
    fun anyNonFinite(input: BlankInput): Boolean = listOfNotNull(
        input.diameter, input.height, input.orifice
    ).any { !it.isFinite() }

    /** 任一项超过上限：极巨判据；null 不参与极值比较。 */
    fun anyOversize(input: BlankInput): Boolean = listOfNotNull(
        input.diameter, input.height, input.orifice
    ).any { it > BlankBoundary.MAX_VALUE }

    /** 任一项为正但低于下限：极微判据；负值已由负水位分支先行接管。 */
    fun anyTiny(input: BlankInput): Boolean = listOfNotNull(
        input.diameter, input.height, input.orifice
    ).any { it.isFinite() && it > 0.0 && it < BlankBoundary.MIN_VALUE }

    /** 安全归一：null 回缺省，NaN 回缺省，负值回 0，极巨回上限，极微回下限。 */
    fun sanitize(value: Double?, default: Double): Double = when {
        value == null -> default
        value.isNaN() -> default
        !value.isFinite() -> default
        value < 0.0 -> 0.0
        value > BlankBoundary.MAX_VALUE -> BlankBoundary.MAX_VALUE
        value < BlankBoundary.MIN_VALUE -> BlankBoundary.MIN_VALUE
        else -> value
    }

    /** 统计非空字段数：用于区分全缺省与部分缺省两种入参形态。 */
    fun presentCount(input: BlankInput): Int = listOfNotNull(
        input.diameter, input.height, input.orifice
    ).size
}

/** 字段在场标记：逐项标明几何量是否给出，供上游展示补录缺口。 */
data class BlankPresence(
    val diameterPresent: Boolean,
    val heightPresent: Boolean,
    val orificePresent: Boolean
) {

    /** 在场字段总数：与 BlankGuard.presentCount 口径一致。 */
    fun count(): Int =
        (if (diameterPresent) 1 else 0) +
            (if (heightPresent) 1 else 0) +
            (if (orificePresent) 1 else 0)
}

/** 类别中文名登记：注记展示用，与 BlankKind 一一对应。 */
object BlankKindLabel {

    /** 取类别中文名；未知情形回退类别原名，保证文案不空。 */
    fun label(kind: BlankKind): String = when (kind) {
        BlankKind.EMPTY_VESSEL -> "空漏壶"
        BlankKind.ZERO_ORIFICE -> "零流孔"
        BlankKind.NEGATIVE_HEIGHT -> "负水位"
        BlankKind.ALL_NAN -> "全 NaN"
        BlankKind.OVERSIZE -> "极巨"
        BlankKind.TINY -> "极微"
        BlankKind.NORMAL -> "正常"
    }
}
