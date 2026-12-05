package io.legado.app.core.a2.ellips2

/**
 * 三态标记（包内自声明，不跨包引用）：与既有 a2 各包口径一致。
 *
 * - [PLAIN] 裁剪正常落刀，无推定、钳制、非法情形。
 * - [ASSUMED] 兜底推定态：词口径下断点不足，回退到字符口径。
 * - [CLAMPED] 越界钳制态：保留预算为 0，或单侧保留数被文本长度夹空。
 * - [INVALID] 非法输入态：空文本、负预算、比例越界。
 */
enum class MarkE2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/** 裁剪口径：按字符 / 按词。 */
enum class EllipsMetric2 { CHAR, WORD }

/** 省略号样式；[symbol] 为实际插入串。 */
enum class EllipsStyle2(val symbol: String) {
    /** 单居中点号「…」。 */
    SINGLE("…"),

    /** 三点间隔号「···」。 */
    DOUBLE("···"),

    /** 双破折号「——」。 */
    DASH("——"),

    /** ASCII 三点「...」。 */
    ASCII("..."),

    /** 括号包裹「【…】」。 */
    BRACKET("【…】"),
}

/** 保留侧：保头保尾 / 只保头 / 只保尾。 */
enum class ClipSide2 { BOTH, HEAD_ONLY, TAIL_ONLY }

/**
 * 省略裁剪回执（不可变）。
 *
 * @param text 原始文本
 * @param head 保留前缀（不含省略号）
 * @param tail 保留后缀（不含省略号）
 * @param ellipsis 实际插入的省略号；未裁剪时为空串
 * @param keptHead 头部保留单位数（字符数或词数）
 * @param keptTail 尾部保留单位数（字符数或词数）
 * @param metric 实际落刀口径
 * @param side 保留侧
 * @param mark 三态标记
 */
data class EllipsResult2(
    val text: String,
    val head: String,
    val tail: String,
    val ellipsis: String,
    val keptHead: Int,
    val keptTail: Int,
    val metric: EllipsMetric2,
    val side: ClipSide2,
    val mark: MarkE2,
)
