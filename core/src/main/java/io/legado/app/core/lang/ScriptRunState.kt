package io.legado.app.core.lang

/**
 * 混排脚本切段的 run 模型、脚本归属枚举、三态 sealed 结论与事件轨迹（纯数据、纯 JVM、
 * 零平台依赖、不读时钟 / 网络 / 资源文件，不 import `android.*` / `androidx.*` /
 * `io.legado.app.ui.*`）。
 *
 * 为什么单列本件：[ScriptRunSplitter] 只负责按码点扫描与相邻合并；run 结构、五类脚本归属、
 * 三态结论与事件属于对外契约，先在本件钉死，接线层（排版字距 / 字体回退 / TTS 等）只认这组
 * sealed 分支，不许另造一套 run 别名。本件不判语言（归 [LanguageFallbackResolver]）、
 * 不判书写方向（归 [TextDirectionResolver]）、不做换行重排与标点挤压。
 *
 * 〔归属口径〕按 Unicode 轻量区间把码点归入汉字 / 拉丁 / 数字 / 标点 / 其他五类；数字与拉丁
 * 字母分属两类不合并，标点单独成类，emoji 与符号归其他。代理对（surrogate pair）整体计一个
 * 码点，run 下标按 UTF-16 码元定位，不把一对代理拆到两个 run。
 *
 * 〔边界口径〕三态互斥，结论一律带原因或 run 表；禁 `null`、禁空白态、禁静默吞异常。
 */

/**
 * 脚本归属枚举：一段相邻码点共属的轻量脚本类别；只标注归属，不细分语种与字体。
 */
enum class ScriptRun {

    /** 汉字：CJK 统一表意文字、扩展 A、兼容表意文字主用面。 */
    HAN,

    /** 拉丁字母：基本拉丁、Latin-1 补充、拉丁扩展 A / B。 */
    LATIN,

    /** 数字：十进制数字类码点；本件主用面为 ASCII `0–9`。 */
    DIGIT,

    /** 标点：连接、破折、开闭括号、首尾引号及其他标点类码点。 */
    PUNCT,

    /** 其余：emoji、货币 / 数学等符号、标记、空白及未归类码点。 */
    OTHER,
}

/**
 * 拒绝原因枚举：与 [ScriptRunState.Rejected] 分支一一对应，便于上层按原因留痕与分流。
 */
enum class ScriptRejectReason {

    /** 空文本：输入串长度为 0，无可切段内容。 */
    EMPTY,

    /** 超上限：码点数超过 [ScriptRunSplitter.MAX_TEXT_CODEPOINTS]，不截断继续切段。 */
    OVERLONG,

    /** 码元越界：内部不变量校验发现 run 下标落在文本区间外或衔接断裂（防御性分支）。 */
    OUT_OF_RANGE,
}

/**
 * 连续 run 模型：同一脚本归属的一段相邻码点（不可变纯数据；切段函数只读入参，不就地改字段）。
 *
 * @property start 首码元在原文中的 UTF-16 下标（含）。
 * @property endExclusive 末码元后一位的 UTF-16 下标（不含）；代理对整体落在 `[start, endExclusive)` 内。
 * @property script 本段脚本归属。
 * @property codePointCount 本段码点数；代理对计 1，不计 UTF-16 码元数。
 */
data class ScriptRunSegment(
    val start: Int,
    val endExclusive: Int,
    val script: ScriptRun,
    val codePointCount: Int,
)

/**
 * 状态机事件轨迹：每个收口 run 记一条，拒绝记一条；结论分支内带完整事件表，便于上层留痕、
 * 回放与定位是哪一段异脚本触发了切分。
 */
sealed interface ScriptRunEvent {

    /** 一个 run 收口：[script] 段落 `[start, endExclusive)`，含 [codePointCount] 码点。 */
    data class RunClosed(
        val script: ScriptRun,
        val start: Int,
        val endExclusive: Int,
        val codePointCount: Int,
    ) : ScriptRunEvent

    /** 文本被拒绝；[reason] 为枚举原因，[detail] 为可回读的人话说明。 */
    data class Rejected(
        val reason: ScriptRejectReason,
        val detail: String,
    ) : ScriptRunEvent
}

/**
 * 切段结论三态封闭集：已切段（多 run）/ 单段（整段同脚本）/ 拒绝。
 *
 * 消费方按 `when` 穷尽三支；新增分支必须先扩本 sealed，禁止在分支外补 `else` 静默兜底。
 */
sealed interface ScriptRunState {

    /**
     * 已切段：相邻异脚本切出 ≥2 个 run。
     *
     * @property runs 按原文序排列的连续 run；首尾衔接无缝、覆盖全文本，不依赖哈希序。
     * @property runCount run 总数，恒等于 [runs] 大小。
     * @property maxRunCodePoints 最长 run 的码点数。
     * @property events 本次切段的事件轨迹；收口事件按原文序排列。
     */
    data class Split(
        val runs: List<ScriptRunSegment>,
        val runCount: Int,
        val maxRunCodePoints: Int,
        val events: List<ScriptRunEvent>,
    ) : ScriptRunState

    /**
     * 单段：整段文本同属一个脚本，未再切分。
     *
     * @property segment 唯一 run，覆盖全文本。
     * @property events 本次切段的事件轨迹。
     */
    data class SingleScript(
        val segment: ScriptRunSegment,
        val events: List<ScriptRunEvent>,
    ) : ScriptRunState

    /**
     * 拒绝：空文本 / 超上限 / 码元越界；带原始串与枚举原因，不猜测脚本、不落默认 run。
     *
     * @property text 原始输入串（原样带回，不做裁剪清洗）。
     * @property reason 拒绝原因枚举。
     * @property detail 拒绝原因的人话说明，与 [reason] 同一口径。
     * @property events 本次判定的事件轨迹（拒绝事件在末位）。
     */
    data class Rejected(
        val text: String,
        val reason: ScriptRejectReason,
        val detail: String,
        val events: List<ScriptRunEvent>,
    ) : ScriptRunState
}
