package io.legado.app.core.host.winnowerform

/**
 * 箕身形制注记：数据模型与工艺常量。
 * 口径：簸箕编作工艺推算，只做形制估算，不接界面、不接平台依赖。
 */
object WinnowerFormConst {

    // 箕口宽有效区间（cm）：低于 10cm 盛不住一把粮，高于 120cm 单人端不动；适用手工簸箕。
    const val MOUTH_MIN = 10.0
    const val MOUTH_MAX = 120.0

    // 箕深有效区间（cm）：过浅粮粒易滑出，过深底层粮扬不透。
    const val DEPTH_MIN = 5.0
    const val DEPTH_MAX = 60.0

    // 帮高有效区间（cm）：帮矮挡不住抛起的粮，帮高徒增自重且挡手腕。
    const val HEIGHT_MIN = 2.0
    const val HEIGHT_MAX = 30.0

    // 篾条默认剔宽（cm）：本地荆篾常见 0.8cm，用于反推底篾条数。
    const val STRIP_WIDTH = 0.8

    // 横帮道间距（cm）：帮壁上每 1.2cm 编一道横篾加固防裂。
    const val SIDE_GAP = 1.2

    // 容量换算系数：1 升 = 1000 cm³，把立方厘米折算成日常量粮的升。
    const val CM3_PER_LITER = 1000.0

    // 扬簸幅度基准系数：由帮高/口宽比值折算抛程（cm），再夹到合理区间。
    const val TOSS_BASE = 40.0
    const val TOSS_MIN = 2.0
    const val TOSS_MAX = 30.0

    // 提手参考长度（cm）：按手掌握距取 18cm，超出则手腕吊得酸，太短扣不住箕耳。
    const val HANDLE_LEN = 18.0

    // 箕面参考倾角（度）：簸动时箕口上扬的静态仰角，配合帮高估算挡粮高度。
    const val TILT_DEGREE = 12.0

    // 编织密度系数：底篾之间预留的缝宽（cm），用于估算透气漏尘的缝面占比。
    const val GAP_WIDTH = 0.15

    // 稻谷参考容重（kg/升）：风扬后净谷堆密度约 0.75，用于把容量折算成端重。
    const val GRAIN_BULK_DENSITY = 0.75

    // 档位容量边界（升）：2 升以下小箕，2–8 升中箕，8 升以上大箕。
    const val BAND_SMALL_LITER = 2.0
    const val BAND_MID_LITER = 8.0
}

// 错误码口径：0 为合格；其余按参数位分开，便于上层一眼定位是哪一道尺寸越界。
const val FORM_OK = 0
const val FORM_ERR_MOUTH = 101
const val FORM_ERR_DEPTH = 102
const val FORM_ERR_HEIGHT = 103
const val FORM_ERR_NONFINITE = 104

/** 形制输入：箕口宽、箕深、帮高，单位均为 cm；调用方须保证数值有限。 */
data class WinnowerFormInput(
    val mouthWidth: Double,
    val depth: Double,
    val sideHeight: Double
)

/**
 * 形制推算结果。
 * 非法入参时三项产物一律置 0，只靠 code 与 note 说明原因，避免上层拿到半截脏值。
 */
data class WinnowerFormResult(
    val capacityLiter: Double,
    val stripUsageCm: Double,
    val tossAmplitude: Double,
    val code: Int,
    val note: String
)

/**
 * 形制明细：把总用量拆开成底篾条数、帮篾道数、底框周长等中间量，
 * 供下料单逐项核对；主结果给汇总，明细给拆解，两层不混在一个对象里。
 */
data class WinnowerFormDetail(
    val volumeCm3: Double,
    val baseStripCount: Int,
    val sidePasses: Int,
    val perimeterCm: Double,
    val handleLength: Double,
    val tiltDegree: Double,
    val gapRatio: Double
)

/** 箕型档位：按承粮容量分小/中/大三档，供选配与批量归类。 */
enum class SizeBand(val label: String) {
    SMALL("小箕"),
    MID("中箕"),
    LARGE("大箕")
}

/** 两箕对比结果：容量谁大、篾料谁省，布尔位直读，不返回排序后的名次对象。 */
data class FormCompare(
    val firstHoldsMore: Boolean,
    val firstUsesLessStrip: Boolean,
    val capacityDelta: Double,
    val stripDelta: Double
)
