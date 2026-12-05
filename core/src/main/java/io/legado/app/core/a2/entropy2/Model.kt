package io.legado.app.core.a2.entropy2

/**
 * entropy2 三态标记（包内自声明，不跨包引用）。
 *
 * 为什么用枚举而不是字符串散点：推定 / 钳制 / 非法三类边界必须在编译期被穷尽检查，
 * 上层按态分支时不会漏掉「空质量、质量和不归一、负概率、零概率对照」这类兜底路径。
 */
enum class EntropyMark2 {
    /** 正常计算，无兜底痕迹。 */
    PLAIN,

    /** 推定态：质量表为空，熵按 0 占位，口径为推定而非实测。 */
    ASSUMED,

    /** 钳制态：质量和偏离 1 内部归一；或对照分布零概率处出现正质量，散度按无穷兜底。 */
    CLAMPED,

    /** 非法输入态：负概率、长度不齐、行列 ragged；结果不进正式统计口径。 */
    INVALID,
}

/**
 * 熵计算回执。
 *
 * @param entropy 熵值；单位随 [base]（base=2 为 bit）；非法 / 空表回 0.0
 * @param base 对数底；非法底夹回 2.0
 * @param massCount 参与计算的质量个数
 * @param zeroCount 零概率项个数（按 0·log0=0 跳过）
 * @param mark 三态标记
 * @param note 口径说明，逐条可读
 */
data class EntropyResult2(
    val entropy: Double,
    val base: Double,
    val massCount: Int,
    val zeroCount: Int,
    val mark: EntropyMark2,
    val note: String,
)

/**
 * 互信息回执。
 *
 * @param mutualInformation I(X;Y)=H(X)+H(Y)-H(X,Y)
 * @param hX 边缘熵 H(X)
 * @param hY 边缘熵 H(Y)
 * @param hXY 联合熵 H(X,Y)
 * @param mark 三态标记
 */
data class MiResult2(
    val mutualInformation: Double,
    val hX: Double,
    val hY: Double,
    val hXY: Double,
    val mark: EntropyMark2,
)

/**
 * KL 散度回执。
 *
 * @param divergence D(P‖Q)；Q 零概率而 P 正时回 [Double.POSITIVE_INFINITY]
 * @param alignCount 对齐的质量个数
 * @param zeroInP P 中零概率项个数
 * @param zeroInQ Q 中零概率项个数
 * @param mark 三态标记
 * @param note 口径说明，逐条可读
 */
data class KlResult2(
    val divergence: Double,
    val alignCount: Int,
    val zeroInP: Int,
    val zeroInQ: Int,
    val mark: EntropyMark2,
    val note: String,
)
