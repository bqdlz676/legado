package io.legado.app.core.a2.quoted2

/**
 * 引号种类（包内自声明，不跨包引用）。
 *
 * 为什么按「定向字形 + 直引号」分组：配对规则只关心开形 ↔ 闭形是否同类；
 * 直引号没有固定方向，要靠先开后闭交替启发式推定，单列一类便于回执留痕。
 */
enum class QuoteKind2 {
    /** 中文弯双引号 “ ” */
    DOUBLE_CURLY,

    /** 中文弯单引号 ‘ ’ */
    SINGLE_CURLY,

    /** 直角引号 「 」 */
    CORNER,

    /** 白直角引号 『 』 */
    WHITE_CORNER,

    /** 半角直双引号 "（交替定向后转全角弯双引号） */
    STRAIGHT_DOUBLE,

    /** 半角直单引号 '（交替定向后转全角弯单引号） */
    STRAIGHT_SINGLE,
}

/**
 * 引号三态标记（包内自声明）。
 *
 * - [PLAIN] 正常：引号全部规范成对，无需启发式。
 * - [ASSUMED] 推定：直引号靠「先开后闭」交替启发式定向并转全角，语境可被上层复核。
 * - [CLAMPED] 钳制：出现游离闭形或异类闭合，已跳过以保住其余配对。
 * - [INVALID] 非法：空串或纯空白，配对不可用。
 */
enum class QuoteMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 一对成功配对的引号。
 *
 * @param kind 引号种类
 * @param openIndex 开形在原文中的字符下标（含）
 * @param closeIndex 闭形在原文中的字符下标（含）
 * @param depth 闭合时所在嵌套层级；最外层为 1
 * @param converted 直引号是否已转写为全角弯引号
 * @param crossesLines 配对是否跨越换行（跨行续接）
 */
data class QuotePair2(
    val kind: QuoteKind2,
    val openIndex: Int,
    val closeIndex: Int,
    val depth: Int,
    val converted: Boolean,
    val crossesLines: Boolean,
)

/**
 * 文末仍未闭合的开形。
 *
 * @param kind 引号种类
 * @param openIndex 开形下标
 * @param partial 从开形到文末的残段，供上层标注悬空位置
 */
data class UnmatchedOpen2(
    val kind: QuoteKind2,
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
data class Misordered2(
    val index: Int,
    val expected: QuoteKind2?,
    val actual: Char,
)

/**
 * 引号配对回执。
 *
 * @param pairs 成功配对清单，按闭形出现序保序
 * @param unmatchedOpens 文末仍未闭合的开形，按开形出现序保序
 * @param misordered 异类 / 游离闭形清单
 * @param normalized 直引号转全角后的成品串；其余字符原样保留
 * @param maxDepth 出现过的最大嵌套深度；无引号时为 0
 * @param openCount 扫描到的开形总数
 * @param closeCount 扫描到的闭形总数
 * @param mark 三态标记
 * @param invalid 是否非法输入（空串 / 纯空白）
 */
data class QuoteReport2(
    val pairs: List<QuotePair2>,
    val unmatchedOpens: List<UnmatchedOpen2>,
    val misordered: List<Misordered2>,
    val normalized: String,
    val maxDepth: Int,
    val openCount: Int,
    val closeCount: Int,
    val mark: QuoteMark2,
    val invalid: Boolean,
)
