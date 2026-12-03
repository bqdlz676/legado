package io.legado.app.core.quote

/**
 * 引文嵌套引号配对与层级度量的模型与封闭状态族：扫描摘录文本中的引号开闭对，记录每处
 * 引号的家族、层级与配平结论，供卡片层按层级落缩进（缩进格数 / 像素口径归排版层）。
 *
 * 为什么存在：既有 [QuoteExcerptor] 只清洗选区文本，[QuoteCardLayout] 只算字号 / 行距 /
 * 盒模型，均不判断引文内引号是否配平、套到第几层；分享卡 / 批注展示需要在「外层引语 +
 * 内层回想 + 再内层转述」这类套写里标出层级，并对未闭合 / 错配引号给出封闭出口。本件只
 * 固定「分析成什么样」，配对规则归 [QuoteNestingBalancer]。
 *
 * 〔分工划界〕
 * - 本件不判说话人归属、不推角色，对话轮次归属归 `core/compute/DialogueTurnSplitter.kt`；
 *   不重复实现那套归属规则，只做引号配平与层级计数。
 * - 本件不算缩进几格 / 几 dp；段落引文缩进层级策略归 `core/compute/IndentHierarchy.kt`，
 *   接线层取本件 [QuoteMarkSpan.level] 交排版层换算。
 * - 本件不持有平台类型、不读时钟与全局状态，core 零 `android.*` / `androidx.*` /
 *   `io.legado.app.ui.*` import，纯 JVM 可被单测。
 */

/**
 * 嵌套深度上限：引号套写超过此层即封顶计数并置 [NestingResult.Balanced.depthCapped]，
 * 不无限递归加深。
 *
 * 取值依据：对齐 `core/compute/DialogueTurnSplitter.kt:31` `MAX_NESTING_DEPTH = 3` 的
 * 既有嵌套深度先例（白话章回常见「外层引语 + 内层回想 + 再内层转述」三层），跨件不另立
 * 第二档深度上限。
 */
const val MAX_QUOTE_DEPTH: Int = 3

/**
 * 引号家族：开闭方向成对；直双引号 `"` 无方向，按出现次序交替作开 / 闭。
 *
 * @property open 开引号字符；直双引号与闭字符同值
 * @property close 闭引号字符；直双引号与开字符同值
 */
enum class QuoteFamily(
    val open: Char?,
    val close: Char?,
) {

    /** 直角引号：「外层」。 */
    CORNER('「', '」'),

    /** 白直角引号：『内层』。 */
    WHITE_CORNER('『', '』'),

    /** 弯双引号：“外层”。 */
    DOUBLE('“', '”'),

    /** 弯单引号：‘内层’。 */
    SINGLE('‘', '’'),

    /** 直双引号："外层"，无方向，按次序交替。 */
    STRAIGHT_DOUBLE('"', '"'),
    ;

    public companion object {

        /** 按开引号字符反查家族；未命中返回 null。 */
        public fun fromOpen(char: Char): QuoteFamily? = values().firstOrNull { it.open == char }

        /** 按闭引号字符反查家族；未命中返回 null。 */
        public fun fromClose(char: Char): QuoteFamily? = values().firstOrNull { it.close == char }
    }
}

/** 引号记号方向：开引号 / 闭引号。 */
enum class QuoteMarkKind {

    /** 开引号：进入一层引语。 */
    OPEN,

    /** 闭引号：退出一层引语。 */
    CLOSE,
}

/**
 * 单处引号记号快照：字符偏移与 [QuoteExcerpt] 同口径，为 0 起始半开区间内的码元位置。
 *
 * @property start 引号起始字符偏移（含）
 * @property end 引号结束字符偏移（不含）；单引号记号恒为 `start + 1`
 * @property family 引号家族
 * @property kind 开 / 闭方向
 * @property level 所在层级；外层为 1，每深一层加一，超 [MAX_QUOTE_DEPTH] 封顶记录
 */
data class QuoteMarkSpan(
    val start: Int,
    val end: Int,
    val family: QuoteFamily,
    val kind: QuoteMarkKind,
    val level: Int,
)

/**
 * 拒绝原因码：封闭枚举，只收文本级硬拒绝；配平问题走 [NestingResult.Unbalanced]，
 * 不混进拒绝分支。
 */
enum class NestingReason {

    /** 文本为空 / 纯空白：无引号可分析。 */
    EMPTY_TEXT,
}

/**
 * 嵌套引号分析封闭结果族：配平 / 不配平 / 拒绝三态互斥；禁 `null` 字段、禁抛异常、
 * 禁静默降级、禁空白态；同输入两次分析逐字段一致。
 */
sealed interface NestingResult {

    /**
     * 配平：开闭引号一一配对；[spans] 为全部记号（按偏移升序），[maxDepth] 为实测最大
     * 层级，[depthCapped] 表示是否出现超过 [MAX_QUOTE_DEPTH] 的套写（层级已封顶记录）。
     */
    data class Balanced(
        val spans: List<QuoteMarkSpan>,
        val maxDepth: Int,
        val depthCapped: Boolean,
    ) : NestingResult

    /**
     * 不配平：存在未闭合开引号或无匹配闭引号；[spans] 为已识别记号，[openUnclosed] 为
     * 收尾时仍未闭合的开引号数，[closeUnmatched] 为出现时无上层可配的闭引号数，
     * [reason] 为人话留痕。
     */
    data class Unbalanced(
        val spans: List<QuoteMarkSpan>,
        val openUnclosed: Int,
        val closeUnmatched: Int,
        val reason: String,
    ) : NestingResult

    /**
     * 拒绝：文本空 / 纯空白；[reasonCode] 为封闭原因码，[reason] 为人话留痕。
     */
    data class Rejected(
        val reasonCode: NestingReason,
        val reason: String,
    ) : NestingResult
}

/**
 * 状态机输入事件：分析一段摘录文本；事件本身不可变、不携带可变状态，保证同一事件
 * 两次推进结果确定。
 *
 * @property text 待分析摘录文本
 */
data class NestingAnalyzeEvent(
    val text: String,
)
