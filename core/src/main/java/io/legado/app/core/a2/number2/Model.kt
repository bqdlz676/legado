package io.legado.app.core.a2.number2

/**
 * 三态标记（包内自声明，不跨包引用）。
 *
 * - [PLAIN] 正常：数字与量词解析明确。
 * - [ASSUMED] 推定：序号缺「第」字或量词为宽松匹配，按上下文推定。
 * - [CLAMPED] 钳制：区间下界大于上界，区间被标记反转待上层纠偏。
 * - [INVALID] 非法：含不可解析字符、数字溢出或空输入。
 */
enum class Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 数字书写体例。
 *
 * 为什么分体例：大写（壹贰叁）用于契约 / 账册口径，小写（一二三四）用于正文章节，
 * 阿拉伯数字用于现代文本；上层展示与校验要按体例分别处理。
 */
enum class NumeralCase2 {
    /** 大写金额数字：壹贰叁肆伍陆柒捌玖拾佰仟。 */
    UPPER,

    /** 中文小写数字：零一二三四五六七八九十百千万两。 */
    LOWER,

    /** 繁体万 / 亿：萬、億。 */
    TRADITIONAL,

    /** 阿拉伯数字 0-9。 */
    DIGIT,

    /** 体例无法识别。 */
    UNKNOWN,
}

/**
 * 单个数字解析回执。
 *
 * @param raw 输入原文
 * @param value 解析数值；null 记非法，不参与排序与区间计算
 * @param numeralCase 书写体例
 * @param unit 尾部量词（章 / 回 / 节 / 个 / 岁等）；null 记无量词
 * @param mark 三态标记
 */
data class NumberParse2(
    val raw: String,
    val value: Long?,
    val numeralCase: NumeralCase2,
    val unit: String?,
    val mark: Mark2,
)

/**
 * 量词区间解析回执。
 *
 * @param raw 输入原文
 * @param low 下界；null 记非法
 * @param high 上界；null 记非法
 * @param mark 三态标记
 * @param invalid 是否非法（任一端不可解析或区间反转）
 */
data class NumberRange2(
    val raw: String,
    val low: Long?,
    val high: Long?,
    val mark: Mark2,
    val invalid: Boolean,
)
