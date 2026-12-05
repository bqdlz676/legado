package io.legado.app.core.a2.tone2

/**
 * 声调标注三态标记。
 *
 * 三态收敛成枚举：声调回执要进统计画像与上层校对链路，字符串标记容易在链路里被
 * 改写或漏判；枚举把「正常 / 推定 / 钳制 / 非法」钉死成类型约束。
 */
enum class ToneMark2 {

    /** 正常：声调数字 / 调号解析与变调标注按表内口径命中。 */
    PLAIN,

    /** 推定：输入未带声调，按缺失口径推定，不替上游猜实调值。 */
    ASSUMED,

    /** 钳制：声调数字越出 [0,4]，钳到边界值后继续。 */
    CLAMPED,

    /** 非法：字母体含非拼音字符，回执占位，不渲染调号。 */
    INVALID,
}

/**
 * 单音节声调回执。
 *
 * @param base 去数字 / 去调号后的字母体
 * @param originalTone 原始声调：-1 缺失，0 轻声，1..4 四声
 * @param tone 变调 / 钳制后声调：-1 缺失，0 轻声，1..4
 * @param digitForm 数字标法（尾调数字；轻声补 0，缺失不补）
 * @param diacriticForm 符号标法（元音上的调号；轻声与缺失不标）
 * @param sandhi 是否触发变调标注（上声叠用 / 一 / 不）
 * @param mark 三态标记
 * @param note 口径注记
 */
data class ToneReading2(
    val base: String,
    val originalTone: Int,
    val tone: Int,
    val digitForm: String,
    val diacriticForm: String,
    val sandhi: Boolean,
    val mark: ToneMark2,
    val note: String,
)

/**
 * 整串声调标注结果。
 *
 * @param readings 逐音节回执，顺序与原串一致
 * @param readingCount 产出回执数（含非法占位）
 * @param invalidCount 判 INVALID 的音节数
 * @param assumedCount 判 ASSUMED 的音节数
 * @param sandhiCount 触发变调标注的音节数
 */
data class ToneResult2(
    val readings: List<ToneReading2>,
    val readingCount: Int,
    val invalidCount: Int,
    val assumedCount: Int,
    val sandhiCount: Int,
)
