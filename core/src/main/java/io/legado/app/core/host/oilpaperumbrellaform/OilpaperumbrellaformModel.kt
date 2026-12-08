package io.legado.app.core.host.oilpaperumbrellaform

import kotlin.math.PI
import kotlin.math.isNaN
import kotlin.math.sqrt

/**
 * 油纸伞伞面形制注记模型。
 * 口径：伞面按正圆投影估算遮覆面积；收拢后以伞骨内接正多边形周长作为收拢周长。
 * 本模型只做工艺量算，不接平台依赖，不抛异常，越界一律以错误码返回确定对象。
 */

/** 错误码表：0 为成功，其余分别标记各输入项越界或非数值。 */
object FormErrorCode {
    const val OK = 0
    const val RIBS_INVALID = 1
    const val RADIUS_INVALID = 2
    const val ROD_INVALID = 3
    const val NAN_INPUT = 4
}

/**
 * 工艺常量区间，单位为米。
 * 为什么给硬区间：传统油纸伞的骨数、半径、杆长都有匠作常规范畴，
 * 超出区间的参数无法对应真实伞作，量算结果无工艺意义，按越界处理。
 */
object FormSpec {
    const val RIBS_MIN = 4
    const val RIBS_MAX = 32
    const val RADIUS_MIN = 0.10
    const val RADIUS_MAX = 0.80
    const val ROD_MIN = 0.30
    const val ROD_MAX = 1.50
    const val SHEET_AREA = 0.05

    /** 搭边余量系数：糊纸需压住伞骨边缘，纸面有效遮覆按面积打九二折。 */
    const val MARGIN_RATIO = 0.08

    /** 小伞半径上限（米）：小于此值归小伞档。 */
    const val RADIUS_SMALL_MAX = 0.25

    /** 中伞半径上限（米）：到此值为止归中伞档，超出归大伞档。 */
    const val RADIUS_MEDIUM_MAX = 0.50

    /** 单张毛边纸反推等效圆半径，供备料时对照伞面大小。 */
    fun sheetEquivalentRadius(): Double = sqrt(SHEET_AREA / PI)

    /** 骨数是否落在合法区间，单独抽出供宿主与测试复用。 */
    fun ribsInRange(ribs: Int): Boolean = ribs in RIBS_MIN..RIBS_MAX

    /** 半径是否落在合法区间。 */
    fun radiusInRange(radius: Double): Boolean =
        !radius.isNaN() && radius >= RADIUS_MIN && radius <= RADIUS_MAX

    /** 杆长是否落在合法区间。 */
    fun rodInRange(rodLength: Double): Boolean =
        !rodLength.isNaN() && rodLength >= ROD_MIN && rodLength <= ROD_MAX
}

/** 形制输入：伞骨数、伞面半径、伞杆长。 */
data class FormInput(
    val ribs: Int,
    val radius: Double,
    val rodLength: Double,
)

/**
 * 形制结果。
 * 越界时仍返回确定对象：数值项给安全缺省（0 或缺省下限），code 标明原因，
 * 上层据此决定是重试还是走兜底，不允许拿到 null 再判空。
 */
data class FormResult(
    val code: Int,
    val area: Double,
    val paperCount: Int,
    val foldedPerimeter: Double,
    val ribSpacing: Double,
    val message: String,
) {
    /** 成功判据：错误码为 0。 */
    val ok: Boolean
        get() = code == FormErrorCode.OK
}

/**
 * 形制派生草案：在结果之外补充有效遮覆面积与骨间距，供备料与排产对照。
 * 全部由已校验的输入推算，不引入新的外部参数。
 */
data class FormDraft(
    val area: Double,
    val effectiveArea: Double,
    val papers: Int,
    val perimeter: Double,
    val ribSpacing: Double,
)

/** 伞面尺寸档：按半径分小/中/大三档，供排产分组与备料对照。 */
enum class FormSize(val label: String) {
    SMALL("小伞"),
    MEDIUM("中伞"),
    LARGE("大伞"),
}

/** 形制统计快照条目：记录一次量算的关键产出，供累计统计使用。 */
data class FormSample(
    val ribs: Int,
    val radius: Double,
    val area: Double,
    val paperCount: Int,
    val ok: Boolean,
)

/** 工艺量算口径说明：写进结果注记，便于复盘时核对本单采用的是哪套近似。 */
object FormBasis {
    const val AREA_NOTE = "伞面面积按正圆投影 PI*r^2 估算，浅锥面曲率偏差忽略"
    const val PAPER_NOTE = "用纸数按单张纸面积 0.05 平方米向上取整，至少 1 张"
    const val FOLD_NOTE = "收拢周长按伞骨内接正多边形 ribs*2*r*sin(PI/ribs) 估算"
    const val MARGIN_NOTE = "有效遮覆面积 = 伞面面积 * (1 - 搭边余量系数)"
    const val SPACING_NOTE = "骨间距 = 2*PI*radius/ribs，伞缘相邻两骨的弧向间隔"
}
