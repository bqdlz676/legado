package io.legado.app.core.a2.encl2

/**
 * 括号种类（包内自声明，不跨包引用）。
 *
 * 为什么半 / 全角并入同一种类：配对规则只关心开形 ↔ 闭形是否同族；
 * 半角 `()` 与全角 `（）` 互为混写，同族即可配，宽形差异另由回执 widthMixed 留痕。
 */
enum class EnclKind2 {
    /** 圆括号 () （） */
    ROUND,

    /** 方括号 [] ［］ */
    SQUARE,

    /** 方头括号 【】 */
    BOX,

    /** 花括号 {} */
    CURLY,

    /** 书名号 《》 */
    BOOK,

    /** 尖括号 <> */
    ANGLE,
}

/**
 * 括号配对三态标记（包内自声明）。
 *
 * - [PLAIN] 正常：括号全部规范成对，未触发钳制。
 * - [ASSUMED] 推定：预留态；本内核不依赖交替启发式，回执不会落到此态。
 * - [CLAMPED] 钳制：出现游离 / 异类闭合，或开形超出深度上限被截留。
 * - [INVALID] 非法：空串或纯空白，配对不可用。
 */
enum class EnclMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 一对成功配对的括号。
 *
 * @param kind 括号种类
 * @param openIndex 开形在原文中的字符下标（含）
 * @param closeIndex 闭形在原文中的字符下标（含）
 * @param depth 闭合时所在嵌套层级；最外层为 1
 * @param crossesLines 配对是否跨越换行（跨行容错）
 * @param widthMixed 开 / 闭是否半全角混写
 */
data class EnclPair2(
    val kind: EnclKind2,
    val openIndex: Int,
    val closeIndex: Int,
    val depth: Int,
    val crossesLines: Boolean,
    val widthMixed: Boolean,
)

/**
 * 文末仍未闭合的开形。
 *
 * @param kind 括号种类
 * @param openIndex 开形下标
 * @param partial 从开形到文末的残段，供上层标注悬空位置
 */
data class UnclosedEncl2(
    val kind: EnclKind2,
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
data class EnclMismatch2(
    val index: Int,
    val expected: EnclKind2?,
    val actual: Char,
)

/**
 * 超出深度上限被截留的开形：不再压栈，避免深嵌套撑爆配对栈。
 *
 * @param index 超限行开形下标
 * @param kind 括号种类
 * @param depthCap 本次配对采用的深度上限
 */
data class Overflow2(
    val index: Int,
    val kind: EnclKind2,
    val depthCap: Int,
)

/**
 * 括号配对回执。
 *
 * @param pairs 成功配对清单，按闭形出现序保序
 * @param unclosed 文末仍未闭合的开形，按开形出现序保序
 * @param mismatches 异类 / 游离闭形清单
 * @param overflows 超深度上限被截留的开形清单
 * @param maxDepth 出现过的最大嵌套深度；无括号时为 0
 * @param balance 开形数 − 闭形数的净值
 * @param mark 三态标记
 * @param invalid 是否非法输入（空串 / 纯空白）
 */
data class EnclReport2(
    val pairs: List<EnclPair2>,
    val unclosed: List<UnclosedEncl2>,
    val mismatches: List<EnclMismatch2>,
    val overflows: List<Overflow2>,
    val maxDepth: Int,
    val balance: Int,
    val mark: EnclMark2,
    val invalid: Boolean,
)
