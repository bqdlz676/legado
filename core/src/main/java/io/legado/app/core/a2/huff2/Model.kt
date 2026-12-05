package io.legado.app.core.a2.huff2

/**
 * huff2 三态标记（包内自声明，不跨包引用）。
 *
 * 为什么用枚举而不是字符串散点：推定 / 钳制 / 非法三类边界必须在编译期被穷尽检查，
 * 上层按态分支时不会漏掉「单符号退化、尾串不完整、未知符号、负频次」这类兜底路径。
 */
enum class HuffMark2 {
    /** 正常建树 / 编解码，无兜底痕迹。 */
    PLAIN,

    /** 推定态：只有一个符号，码表退化到单码 0，无前缀竞争可言。 */
    ASSUMED,

    /** 钳制态：位串尾段未走完一个完整码，已解出部分符号返回，剩余位记为残缺。 */
    CLAMPED,

    /** 非法输入态：空频次表、负频次、未知符号、非法位字符；结果不进正式统计口径。 */
    INVALID,
}

/**
 * 霍夫曼树节点；叶子持符号，内部节点持左右子树。
 *
 * @param freq 子树频次和
 * @param minSymbol 子树内字典序最小符号，用于同频次合并的确定性兜底
 */
sealed class HuffNode2 {
    abstract val freq: Int
    abstract val minSymbol: String

    /** 叶子节点：对应一个待编码符号。 */
    data class Leaf(val symbol: String, override val freq: Int) : HuffNode2() {
        override val minSymbol: String get() = symbol
    }

    /** 内部节点：左右子树合并；左支码 0，右支码 1。 */
    data class Inner(
        override val freq: Int,
        val left: HuffNode2,
        val right: HuffNode2,
        override val minSymbol: String,
    ) : HuffNode2()
}

/**
 * 单符号码表条目。
 *
 * @param symbol 符号
 * @param freq 实测频次
 * @param code 前缀码位串（左 0 右 1）
 * @param mark 三态标记
 */
data class HuffCode2(
    val symbol: String,
    val freq: Int,
    val code: String,
    val mark: HuffMark2,
)

/**
 * 建树回执。
 *
 * @param root 树根；非法建树回 null
 * @param leafCount 叶子（符号）个数
 * @param codeTable 符号 → 前缀码表
 * @param mark 三态标记
 */
data class HuffTree2(
    val root: HuffNode2?,
    val leafCount: Int,
    val codeTable: List<HuffCode2>,
    val mark: HuffMark2,
)

/**
 * 编码回执。
 *
 * @param bits 位串；遇未知符号截断为已编码部分
 * @param encodedCount 成功编码的符号个数
 * @param mark 三态标记
 */
data class HuffEncode2(
    val bits: String,
    val encodedCount: Int,
    val mark: HuffMark2,
)

/**
 * 解码回执。
 *
 * @param symbols 已解出符号序列；尾串残缺时为已完整解出部分
 * @param decodedCount 已解出符号个数
 * @param mark 三态标记
 */
data class HuffDecode2(
    val symbols: List<String>,
    val decodedCount: Int,
    val mark: HuffMark2,
)

/**
 * 前缀无歧义自校验回执。
 *
 * @param prefixFree true 表示任一码都不是另一码的前缀
 * @param violators 冲突条目，逐条可读；空表表示无冲突
 */
data class PrefixCheck2(
    val prefixFree: Boolean,
    val violators: List<String>,
)
