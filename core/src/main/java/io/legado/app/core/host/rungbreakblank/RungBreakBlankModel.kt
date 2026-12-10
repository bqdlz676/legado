package io.legado.app.core.host.rungbreakblank

/**
 * 六种兜底模型（rungbreakblank）。
 *
 * 口径：空梯形、零边梃径、负步距、参数全 NaN、极巨（超上限）、极微（低于下限）
 * 六种输入各返回确定对象；禁止 null、禁止抛异常。兜底参数回填安全默认值，
 * 并给出对应处置建议，保证台账拿到的对象自洽可用。
 */

/** 兜底类别：正常件之外的六种失败/空态，各自对应一类入参毛病。 */
enum class FallbackKind(val label: String, val errorCode: Int) {

    /** 正常：参数落在工艺区间。 */
    Normal("正常", 0),

    /** 空梯形：三项参数全为零，等于没下料。 */
    EmptyShape("空梯形", 1),

    /** 零边梃径：梃径为零，无梃可立。 */
    ZeroStile("零边梃径", 2),

    /** 负步距：步距（或梯长）为负，方向反了。 */
    NegativeSpacing("负步距", 3),

    /** 参数全 NaN：非数混入，无法计算。 */
    AllNan("参数全NaN", 4),

    /** 极巨：任一参数超工艺上限。 */
    Oversize("极巨", 5),

    /** 极微：任一正数参数低于工艺下限。 */
    Undersize("极微", 6),
}

/** 兜底工艺常量：边界与 form 包一致；安全默认值取通用梯规格。 */
object BlankCraft {

    /** 梯长下限（毫米）。 */
    const val RISE_MIN_MM: Double = 300.0

    /** 梯长上限（毫米）。 */
    const val RISE_MAX_MM: Double = 6000.0

    /** 梃径下限（毫米）。 */
    const val DIAM_MIN_MM: Double = 10.0

    /** 梃径上限（毫米）。 */
    const val DIAM_MAX_MM: Double = 80.0

    /** 步距下限（毫米）。 */
    const val SPACING_MIN_MM: Double = 150.0

    /** 步距上限（毫米）。 */
    const val SPACING_MAX_MM: Double = 400.0

    /** 兜底默认梯长（毫米）。 */
    const val DEFAULT_RISE_MM: Double = 3000.0

    /** 兜底默认梃径（毫米）。 */
    const val DEFAULT_DIAM_MM: Double = 30.0

    /** 兜底默认步距（毫米）。 */
    const val DEFAULT_SPACING_MM: Double = 250.0
}

/**
 * 兜底判定结果。
 * 入参不可用时，三项参数回填安全默认值；rungCount 按默认规格推算，保证对象自洽。
 * advice 写明该类毛病的处置方向，recoverable 标记改料改参后能否复用。
 */
data class BlankSpec(

    /** 兜底类别。 */
    val kind: FallbackKind,

    /** 梯长（毫米）：兜底时回填默认值。 */
    val riseMm: Double,

    /** 梃径（毫米）：兜底时回填默认值。 */
    val stileDiameterMm: Double,

    /** 步距（毫米）：兜底时回填默认值。 */
    val stepSpacingMm: Double,

    /** 踏步根数：兜底按默认规格推算。 */
    val rungCount: Int,

    /** 错误码：与 FallbackKind.errorCode 一致，0 为正常。 */
    val errorCode: Int,

    /** 触发兜底的毛病参数个数（正常件为 0）。 */
    val issueCount: Int,

    /** 是否可经修改参数或换料后复用。 */
    val recoverable: Boolean,

    /** 是否回填了默认规格（正常件为 false）。 */
    val filledDefault: Boolean,

    /** 原始梯长留档（毫米），便于回溯脏数据来源。 */
    val rawRiseMm: Double,

    /** 原始梃径留档（毫米）。 */
    val rawDiamMm: Double,

    /** 原始步距留档（毫米）。 */
    val rawSpacingMm: Double,

    /** 处置建议：面向工艺员可读，写明下一步动作。 */
    val advice: String,

    /** 兜底注记：写明触发类别与回填口径。 */
    val note: String,
)

/** 宿主状态机：未开工 → 已兜底判定。 */
sealed class BlankState {

    /** 未开工。 */
    object Idle : BlankState()

    /** 已判定：spec 必为非空确定对象。 */
    data class Guarded(val spec: BlankSpec) : BlankState()
}
