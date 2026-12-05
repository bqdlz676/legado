package io.legado.app.core.a2.zhuyin2

/**
 * 注音映射三态标记。
 *
 * 三态收敛成枚举：映射回执要进统计画像与上层校对链路，字符串标记容易在链路里被
 * 改写或漏判；枚举把「正常 / 推定 / 钳制 / 非法」钉死成类型约束。
 */
enum class ZhuMark2 {

    /** 正常：拼音 ↔ 注音双向表内命中，调号位置按口径落位。 */
    PLAIN,

    /** 推定：声调缺失，按缺失口径挂接，不替上游猜实调值。 */
    ASSUMED,

    /** 钳制：声调数字越出 [0,4]，钳到边界值后继续。 */
    CLAMPED,

    /** 非法：组合不在双向表内（含拼合不上的声母韵母搭配），回执占位。 */
    INVALID,
}

/**
 * 单条映射回执。
 *
 * @param source 输入侧原始 token
 * @param mapped 映射侧结果串（注音符号含调号位置，或拼音含尾调数字）
 * @param pinyin 规范化拼音字母体；非法组合回退为原 token
 * @param zhuyin 规范化注音符号体（不含调号）；非法组合为空串
 * @param tone 声调：-1 缺失，0 轻声，1..4 四声
 * @param mark 三态标记
 * @param note 口径注记
 */
data class ZhuPair2(
    val source: String,
    val mapped: String,
    val pinyin: String,
    val zhuyin: String,
    val tone: Int,
    val mark: ZhuMark2,
    val note: String,
)

/**
 * 整串映射结果。
 *
 * @param pairs 逐条回执，顺序与原串一致
 * @param pairCount 产出回执数（含非法占位）
 * @param invalidCount 判 INVALID 的条数
 * @param assumedCount 判 ASSUMED 的条数
 */
data class ZhuMapResult2(
    val pairs: List<ZhuPair2>,
    val pairCount: Int,
    val invalidCount: Int,
    val assumedCount: Int,
)
