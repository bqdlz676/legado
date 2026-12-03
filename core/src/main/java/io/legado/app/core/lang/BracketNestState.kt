package io.legado.app.core.lang

/**
 * 括号层级配对与嵌套深度校验状态机的模型、事件轨迹与 sealed 结论
 * （纯数据、纯 JVM、零平台依赖；不读时钟 / 网络 / 资源文件，不 import `android.*` /
 * `androidx.*` / `io.legado.app.ui.*`）。
 *
 * 为什么单列本件：[BracketNestChecker] 只负责逐码点扫描与栈判定；括号种类、开闭角色、
 * 定位标记、各类计数、事件与结论属于对外契约，先在本件钉死，接线层（排版前校勘、TTS、
 * 引文抽取等）只认这组 sealed 分支，不许另造一套状态别名。
 *
 * 〔分工口径〕本件只描述「逐字符扫描判定圆 / 方 / 花 / 书名号四类括号的配对关系、最大
 * 嵌套深度、未闭合与多余闭括号定位」的模型；不做标点宽归一（归 [PunctWidthNormalizer]）、
 * 不做繁简异体归一（归 [TextNormalizer] / [VariantGlyphNormalizer]）、不做竖排占位
 * 压缩（归 `core/compute/VerticalPunctuationCompress.kt`）。
 */

/**
 * 括号种类封闭集：圆 / 方 / 花 / 书名号四类；全角与半角同种归一到同一枚举值。
 */
enum class BracketNestKind {

    /** 圆括号：半角 `(` `)` 与全角 `（` `）`。 */
    ROUND,

    /** 方括号：半角 `[` `]`、全角 `【` `】` 与六角括号 `〔` `〕`。 */
    SQUARE,

    /** 花括号：半角 `{` `}` 与全角 `｛` `｝`。 */
    CURLY,

    /** 书名号：双书名号 `《` `》` 与单书名号 `〈` `〉`。 */
    BOOK_TITLE,
}

/**
 * 括号开闭角色：开括号入栈，闭括号与栈顶配对。
 */
enum class BracketNestRole {

    /** 开括号：入栈一层，深度 +1。 */
    OPEN,

    /** 闭括号：与栈顶同种开括号配对出栈；栈空或跨种错配记入多余闭合列表。 */
    CLOSE,
}

/**
 * 拒绝原因枚举：与 [BracketNestState.Rejected] 分支一一对应，便于上层按原因留痕分流。
 */
enum class BracketNestRejectReason {

    /** 文本为空：空串无括号可校，显式拒绝，不静默落零深度结论。 */
    EMPTY,

    /** 文本超硬上限：码元数超过 [BracketNestChecker.MAX_INPUT_LENGTH]，不截断继续扫描。 */
    OVERLONG,

    /** 深度超上限：嵌套层数超过 [BracketNestChecker.MAX_DEPTH]，立即停止并回报已达深度。 */
    DEPTH_EXCEEDED,

    /** 未配对数超上限：未闭合与多余闭合合计超过 [BracketNestChecker.MAX_UNPAIRED]，视为结构性残缺。 */
    UNPAIRED_EXCEEDED,
}

/**
 * 一处括号定位标记：[index] 为码点下标（非 UTF-16 码元下标），emoji 等补充平面字符
 * 不挤压后续下标；[text] 为该括号原字符（单码点字符串，便于回读核对）。
 */
data class BracketNestMark(
    val kind: BracketNestKind,
    val role: BracketNestRole,
    val index: Int,
    val text: String,
)

/**
 * 单类括号计数：开括号数 [openCount]、闭括号数 [closeCount]、成功配对数 [matchedCount]；
 * 跨种错配与栈空闭括号不计入 [matchedCount]。
 */
data class BracketNestKindCount(
    val openCount: Int,
    val closeCount: Int,
    val matchedCount: Int,
)

/**
 * 状态机事件轨迹：入栈 / 配对出栈 / 跨种错配 / 多余闭括号 / 拒绝各记一条；事件按原文
 * 扫描序排列，不依赖哈希序，供上层留痕、回放与定位是哪一处触发了判定。
 */
sealed interface BracketNestEvent {

    /** 一处开括号入栈：[mark] 为定位标记，[depthAfterPush] 为入栈后当前深度。 */
    data class Opened(
        val mark: BracketNestMark,
        val depthAfterPush: Int,
    ) : BracketNestEvent

    /** 一处闭括号与栈顶同种开括号配对出栈：[mark] 为闭括号标记，[matchedIndex] 为被配对开括号下标。 */
    data class Closed(
        val mark: BracketNestMark,
        val matchedIndex: Int,
    ) : BracketNestEvent

    /** 跨种错配：[mark] 为闭括号标记，[expectedKind] 为栈顶开括号种类；开括号留栈待收尾计入未闭合。 */
    data class Mismatched(
        val mark: BracketNestMark,
        val expectedKind: BracketNestKind,
    ) : BracketNestEvent

    /** 栈空遇闭括号：无开括号可配，[mark] 为多余闭括号定位标记。 */
    data class ExtraClosed(
        val mark: BracketNestMark,
    ) : BracketNestEvent

    /** 文本被拒绝：[reason] 为枚举原因，[detail] 为可回读的人话说明。 */
    data class Rejected(
        val reason: BracketNestRejectReason,
        val detail: String,
    ) : BracketNestEvent
}

/**
 * 校验结论两态封闭集：已校验 / 拒绝。
 *
 * 消费方按 `when` 穷尽两支；新增分支必须先扩本 sealed，禁止在分支外补 `else` 静默兜底。
 */
sealed interface BracketNestState {

    /**
     * 已校验：[maxDepth] 为扫描期达到的最大嵌套深度（无括号为 0）；[counts] 为四类括号
     * 各自开闭与配对计数；[unclosed] 为收尾仍留栈的未闭合开括号（按入栈序）；
     * [extraClosed] 为栈空闭括号与跨种错配闭括号（按扫描序）；[events] 为事件轨迹。
     */
    data class Validated(
        val maxDepth: Int,
        val counts: Map<BracketNestKind, BracketNestKindCount>,
        val unclosed: List<BracketNestMark>,
        val extraClosed: List<BracketNestMark>,
        val events: List<BracketNestEvent>,
    ) : BracketNestState

    /**
     * 拒绝：空文本 / 超硬上限 / 深度超上限 / 未配对数超上限；[text] 为原始输入串（原样
     * 带回，不裁剪清洗），[reason] 为枚举原因，[detail] 为人话说明，[events] 末位为拒绝事件。
     */
    data class Rejected(
        val text: String,
        val reason: BracketNestRejectReason,
        val detail: String,
        val events: List<BracketNestEvent>,
    ) : BracketNestState
}
