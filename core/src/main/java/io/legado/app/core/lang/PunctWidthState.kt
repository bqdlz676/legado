package io.legado.app.core.lang

/**
 * 标点宽归状态机的规则模型、邻居脚本归属、目标形态、事件轨迹与三态 sealed 结论
 * （纯数据、纯 JVM、零平台依赖；不读时钟 / 网络 / 资源文件，不 import `android.*` /
 * `androidx.*` / `io.legado.app.ui.*`）。
 *
 * 为什么单列本件：[PunctWidthNormalizer] 只负责逐码点扫描与映射判定；规则记录、邻居归属、
 * 目标形态、事件与结论属于对外契约，先在本件钉死，接线层（排版前清洗、TTS 等）只认这组
 * sealed 分支，不许另造一套状态别名。
 *
 * 〔分工口径〕本件只描述「按上下文把标点在全角 / 半角之间归一」的模型：两侧脚本归属、
 * 原标点、目标形态逐条落 [PunctWidthRule]；URL 与尖括号围栏片段跳过不归一，但跳过片段
 * 必须回报跳过数，禁静默跳过。本件不做叠字标点收敛、不做破折号归一（归 [TextNormalizer]），
 * 不做竖排占位压缩（归 `core/compute/VerticalPunctuationCompress.kt`）。
 */

/**
 * 邻居脚本归属：判定标点左右两侧紧邻字符属于哪类脚本；OTHER 含空白、符号、emoji 与
 * 文本边缘缺邻居的情况。
 */
enum class NeighborScript {

    /** 汉字：CJK 统一表意文字、扩展 A、兼容表意文字主用面。 */
    HAN,

    /** 拉丁字母：基本拉丁、Latin-1 补充、拉丁扩展 A / B。 */
    LATIN,

    /** 数字：十进制数字类码点。 */
    DIGIT,

    /** 其余：空白、货币 / 数学符号、emoji 及未归类码点；边缘缺邻居也归此值。 */
    OTHER,
}

/**
 * 目标形态：按上下文判定出的标点该收成全角、半角，还是原样保留。
 */
enum class PunctTarget {

    /** 全角形态：两侧贴汉字，或单侧贴汉字（贴汉字优先）。 */
    FULLWIDTH,

    /** 半角形态：两侧均为拉丁 / 数字，无汉字邻接。 */
    HALFWIDTH,

    /** 保留原样：两侧都是 OTHER / 缺邻，规则不给方向，不猜默认形态。 */
    KEEP,
}

/**
 * 保护片段类型：扫描中整段跳过、不参与宽归的两类片段；跳过计数按片段数回报。
 */
enum class SkipKind {

    /** URL 串：`http://` / `https://` 起，到下一处空白止。 */
    URL,

    /** 尖括号围栏：`<` 起，到同行下一个 `>` 止（标签类片段）。 */
    ANGLE_FENCE,
}

/**
 * 拒绝原因枚举：与 [PunctWidthState.Rejected] 分支一一对应，便于上层按原因留痕与分流。
 */
enum class PunctRejectReason {

    /** 文本超上限：字符数超过 [PunctWidthNormalizer.MAX_INPUT_LENGTH]，不硬洗、不截断正文。 */
    OVERLONG,

    /** 映射表为空：调用方传入的全半角对照表为空，无可执行映射，显式拒绝不静默返回原文。 */
    EMPTY_MAPPING_TABLE,

    /** 未映射全角符号：出现对照表与保留集都收不住的全角标点，不落默认形态，交调用方补表。 */
    UNMAPPED_FULLWIDTH,
}

/**
 * 规则模型：一条宽归判定记录——左邻居 [left]、右邻居 [right]、原标点 [original]、
 * 目标形态 [target] 与目标字符 [replacement]（[PunctTarget.KEEP] 时为 `null`）。
 *
 * @property left 标点左侧紧邻字符的脚本归属。
 * @property right 标点右侧紧邻字符的脚本归属。
 * @property original 判定前的原标点字符。
 * @property target 上下文判定出的目标形态。
 * @property replacement 目标形态对应的字符；原样保留时为 `null`。
 */
data class PunctWidthRule(
    val left: NeighborScript,
    val right: NeighborScript,
    val original: Char,
    val target: PunctTarget,
    val replacement: Char?,
)

/**
 * 状态机事件轨迹：归一替换 / 保护片段跳过 / 拒绝各记一条；事件按原文扫描序排列，
 * 不依赖哈希序，供上层留痕、回放与定位是哪一处触发了判定。
 */
sealed interface PunctWidthEvent {

    /** 一处标点被替换：[rule] 为规则记录，[index] 为原始输入下标，[original] / [revised] 为改前改后片段。 */
    data class Replaced(
        val rule: PunctWidthRule,
        val index: Int,
        val original: String,
        val revised: String,
    ) : PunctWidthEvent

    /** 一段保护片段被跳过：[kind] 为片段类型，[start] / [endExclusive] 为原始下标区间，[detail] 为说明。 */
    data class SkippedSegment(
        val kind: SkipKind,
        val start: Int,
        val endExclusive: Int,
        val detail: String,
    ) : PunctWidthEvent

    /** 文本被拒绝；[reason] 为枚举原因，[detail] 为可回读的人话说明。 */
    data class Rejected(
        val reason: PunctRejectReason,
        val detail: String,
    ) : PunctWidthEvent
}

/**
 * 归一结论三态封闭集：已归一 / 无需归一 / 拒绝。
 *
 * 消费方按 `when` 穷尽三支；新增分支必须先扩本 sealed，禁止在分支外补 `else` 静默兜底。
 */
sealed interface PunctWidthState {

    /**
     * 已归一：[text] 为成品；[replacementCount] 为实际替换次数，恒等于 [rules] 条数；
     * [rules] 为逐条规则表（与 [events] 中替换事件同序）；[skippedSegmentCount] 为保护
     * 片段跳过数，跳过片段不静默、必回报此计数。
     */
    data class Normalized(
        val text: String,
        val replacementCount: Int,
        val rules: List<PunctWidthRule>,
        val skippedSegmentCount: Int,
        val events: List<PunctWidthEvent>,
    ) : PunctWidthState

    /**
     * 无需归一：空文本 / 全空白 / 输入本就符合目标形态且无片段跳过；成品原样带回，
     * 不补默认值、不静默降级。
     */
    data class NoChange(
        val text: String,
        val events: List<PunctWidthEvent>,
    ) : PunctWidthState

    /**
     * 拒绝：文本超上限 / 映射表为空 / 出现未映射的全角符号；[text] 为原始输入串（原样
     * 带回，不裁剪清洗），[reason] 为枚举原因，[detail] 为人话说明，[events] 末位为拒绝事件。
     */
    data class Rejected(
        val text: String,
        val reason: PunctRejectReason,
        val detail: String,
        val events: List<PunctWidthEvent>,
    ) : PunctWidthState
}
