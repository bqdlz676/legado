package io.legado.app.core.a2.bracket2

/**
 * 括号 / 引号种类（包内自声明，不跨包引用）。
 *
 * 为什么按字形分组而不是按半全角分组：配对规则只关心「开形 ↔ 闭形」是否同类，
 * 半全角只是字形差异；混排时同类开合能配，异类开合要记 mismatch。
 */
enum class BracketKind2 {
    /** 半角圆括号 () */
    ROUND,

    /** 半角方括号 [] */
    SQUARE,

    /** 半角花括号 {} */
    CURLY,

    /** 全角圆括号 （） */
    FULL_ROUND,

    /** 全角方括号 ［］ */
    FULL_SQUARE,

    /** 全角方头括号 【】 */
    BOX,

    /** 书名号 《》 */
    BOOK,

    /** 单书名号 〈〉 */
    ANGLE,

    /** 半角直双引号 " */
    DOUBLE_QUOTE,

    /** 半角直单引号 ' */
    SINGLE_QUOTE,

    /** 直角引号 「」 */
    CORNER,

    /** 白直角引号 『』 */
    WHITE_CORNER,
}

/**
 * 配对三态标记（包内自声明）。
 *
 * - [PLAIN] 正常：括号引号全部规范成对，无需启发式。
 * - [ASSUMED] 推定：半角直引号靠「先开后闭」交替启发式定向，语境可被上层复核。
 * - [CLAMPED] 钳制：出现游离闭形或异类闭合，已丢弃 / 跳过以保住其余配对。
 * - [INVALID] 非法：空串或纯空白，配对不可用。
 */
enum class BracketMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 一对成功配对的括号 / 引号。
 *
 * @param kind 括号种类
 * @param openIndex 开形在原文中的字符下标（含）
 * @param closeIndex 闭形在原文中的字符下标（含）
 * @param depth 闭合时所在嵌套层级；最外层为 1
 * @param crossesLines 配对是否跨越换行（跨行续接）
 */
data class BracketPair2(
    val kind: BracketKind2,
    val openIndex: Int,
    val closeIndex: Int,
    val depth: Int,
    val crossesLines: Boolean,
)

/**
 * 未闭合的开形。
 *
 * @param kind 括号种类
 * @param openIndex 开形下标
 * @param partial 从开形到文末的残段，供上层标注悬空位置
 */
data class Unclosed2(
    val kind: BracketKind2,
    val openIndex: Int,
    val partial: String,
)

/**
 * 异类 / 游离闭形：闭形到来时栈顶同类不符，或栈已空。
 *
 * @param index 闭形下标
 * @param expected 栈顶期待的种类；栈空时为 null
 * @param actual 实际闭形字符
 */
data class Mismatch2(
    val index: Int,
    val expected: BracketKind2?,
    val actual: Char,
)

/**
 * 括号配对回执。
 *
 * @param pairs 成功配对清单，按闭形出现序保序
 * @param unclosed 文末仍未闭合的开形，按开形出现序保序
 * @param mismatches 异类 / 游离闭形清单
 * @param maxDepth 出现过的最大嵌套深度；无括号时为 0
 * @param balance 开形数 − 闭形数的净值
 * @param mark 三态标记
 * @param invalid 是否非法输入（空串 / 纯空白）
 */
data class BracketReport2(
    val pairs: List<BracketPair2>,
    val unclosed: List<Unclosed2>,
    val mismatches: List<Mismatch2>,
    val maxDepth: Int,
    val balance: Int,
    val mark: BracketMark2,
    val invalid: Boolean,
)
