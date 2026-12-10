package io.legado.app.core.host.memorialarchform

/**
 * 牌坊形制注记模型：只承载开间数、檐高、柱径三项输入折算后的几何结果。
 * 适用条件：输入已由 Host 层完成越界校验，本模型不再做二次判空；
 * 口径定位为建筑形制注记，不引用外部规范条文，数值仅供版式与排序参考。
 */
data class ArchFormModel(
    val bays: Int,                // 开间数：牌坊正面并列的间数，1/3/5/7/9 为标准值
    val eaveHeight: Double,       // 檐高：檐口到台明的垂直高度，单位米
    val columnDiameter: Double,   // 柱径：立柱横截面直径，单位米
    val overallWidth: Double,    // 通面阔：正面各间面阔之和，由间数折算
    val heightWidthRatio: Double, // 高宽比：檐高 / 通面阔，比值越大越显高耸
    val columnSlenderness: Double // 柱长细比：檐高近似柱长 / 柱径，过大则显纤弱
)

/** 批量折算的原始入参：与 Host 主入口三项一一对应，便于列表逐条送入。 */
data class FormInput(
    val bays: Int,
    val eaveHeight: Double,
    val columnDiameter: Double
)

/** 形制折算常量集中于此：日后只改基准值，不改动 Host 算法分支。 */
object ArchFormConstants {
    // 单间基准面阔：形制注记用折算基准，非实测尺寸；取常见石牌坊间阔区间中值。
    const val BASE_BAY_WIDTH = 3.20
    // 标准开间上下限：九间为传统牌坊最高等级，超过即判越界，不再上探。
    const val MIN_BAYS = 1
    const val MAX_BAYS = 9
    // 檐高合法区间：低于下限视为尺寸缺失，高于上限视为数据异常。
    const val MIN_HEIGHT = 0.20
    const val MAX_HEIGHT = 30.0
    // 柱径合法区间：过细不成立柱，过粗超出石构常规。
    const val MIN_DIAMETER = 0.05
    const val MAX_DIAMETER = 2.0
    // 柱长细比常理上限：超过该值说明细高失衡，折算结果回 Err 而非产出怪模型。
    const val MAX_SLENDERNESS = 60.0
    // 高宽比判级阈值：小于扁阔上限为扁阔，介于上限与高耸下限之间为端庄，余为高耸。
    const val RATIO_BROAD_MAX = 0.5
    const val RATIO_TALL_MIN = 1.0
    // 长细比判级阈值：小于粗壮上限为粗壮，介于上限与适中上限之间为适中，余为纤弱。
    const val SLENDER_STOUT_MAX = 20.0
    const val SLENDER_MODERATE_MAX = 40.0
}

/** 错误码：用枚举承载越界原因，Host 层按码返回确定对象，不抛异常。 */
enum class ArchFormErrorCode {
    INVALID_BAYS,     // 开间数非正整数或超出 1..9 区间
    INVALID_HEIGHT,   // 檐高低于下限或超出上限
    INVALID_DIAMETER, // 柱径低于下限或超出上限
    NAN_INPUT,        // 檐高或柱径任一项为 NaN
    OUT_OF_RANGE      // 折算结果超出几何常理区间
}

/** 高宽比判级：按立面观感分为扁阔、端庄、高耸三档，阈值集中在常量对象。 */
enum class HeightVerdict(val label: String) {
    BROAD("扁阔"),    // 高宽比偏小，立面横向展开
    BALANCED("端庄"), // 高宽比居中，立面匀整
    TALL("高耸")      // 高宽比偏大，立面向上挺拔
}

/** 柱长细比判级：按细高程度分为粗壮、适中、纤弱三档。 */
enum class SlendernessVerdict(val label: String) {
    STOUT("粗壮"),    // 长细比偏小，立柱厚实
    MODERATE("适中"), // 长细比居中，比例匀称
    SLENDER("纤弱")   // 长细比偏大，立柱细高
}

/** 形制判级报告：在数值模型之外携带两段判级与单间面阔，供注记与概览展示。 */
data class ArchFormReport(
    val model: ArchFormModel,
    val heightVerdict: HeightVerdict,
    val slendernessVerdict: SlendernessVerdict,
    val bayWidth: Double
)
