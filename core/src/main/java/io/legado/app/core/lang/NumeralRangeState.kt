package io.legado.app.core.lang

/**
 * 数字区间表达式（「3-5」「3~5」「三到五」「3至5」）解析状态机的模型、连接符封闭集、
 * 拒绝原因、事件轨迹与 sealed 结论（纯数据、纯 JVM、零平台依赖；不读时钟 / 网络 /
 * 资源文件，不 import `android.*` / `androidx.*` / `io.legado.app.ui.*`）。
 *
 * 为什么单列本件：[NumeralRangeParser] 只负责切分连接符与端点取值；区间结果、连接符种类、
 * 端点角色、降序标记、拒绝原因、事件与结论属于对外契约，先在本件钉死，接线层（章回范围、
 * 条目序号区间、页码跨度等）只认这组 sealed 分支，不许另造一套状态别名。
 *
 * 〔分工口径〕本件只描述「数字 + 单一连接符 + 数字」三段式区间的结构判定模型：起点端点、
 * 终点端点、是否降序需反转、原始片段逐条落定；中文数字归一表不重写——单值归一归
 * [NumeralNormalizer]，本件只按其单值口径取端点值；字符偏移区间、进度闭区间等算术区间
 * 归 `core/compute/NumericAggregates.kt`，不在本件域内。
 */

/**
 * 区间连接符封闭集：连字符 / 波浪号（半角全角同种同值）/ 中文「到」/ 中文「至」；
 * 封闭集之外的字符一律不算连接符，落 [NumeralRangeRejectReason.NO_CONNECTOR]。
 */
enum class NumeralRangeConnector {

    /** 连字符：半角 `-`（U+002D）。 */
    HYPHEN,

    /** 波浪号：半角 `~`（U+007E）与全角 `～`（U+FF5E）。 */
    TILDE,

    /** 中文「到」：书面区间连接词（如「三到五」）。 */
    CHINESE_TO,

    /** 中文「至」：书面区间连接词（如「3至5」）。 */
    CHINESE_ZHI,
}

/**
 * 端点角色：左端为区间起点，右端为区间终点；事件轨迹按此角色留痕，不参与数值比较。
 */
enum class NumeralRangeEndpointRole {

    /** 起点端点：连接符左侧片段。 */
    START,

    /** 终点端点：连接符右侧片段。 */
    END,
}

/**
 * 拒绝原因枚举：与 [NumeralRangeState.Rejected] 分支一一对应，便于上层按原因留痕分流；
 * 拒绝一律携带 [detail] 人话说明，禁静默落默认值、禁 `null` 兜底。
 */
enum class NumeralRangeRejectReason {

    /** 片段为空：入参空串，无可解析对象，显式拒绝不补默认结论。 */
    EMPTY_FRAGMENT,

    /** 片段超长：字符数超过 [NumeralRangeParser.MAX_FRAGMENT_LENGTH]，不截断继续解析。 */
    FRAGMENT_OVERLONG,

    /** 无连接符：整段未命中封闭集内任何连接符，不猜连接位置。 */
    NO_CONNECTOR,

    /** 连接符重复出现：命中两处及以上连接符，三段式不成立，显式拒绝。 */
    CONNECTOR_REPEATED,

    /** 端点非数字：任一端点归一后仍含非数字字符，或无法取值，不落默认读法。 */
    ENDPOINT_NOT_NUMERAL,

    /** 端点为负：端点以负号起头；本件只表非负序号 / 页码跨度，负值交上层另判。 */
    ENDPOINT_NEGATIVE,

    /** 端点超上限：端点值超过 [NumeralRangeParser.MAX_ENDPOINT_VALUE]，不硬凑生造大数。 */
    ENDPOINT_EXCEEDED,

    /** 端点相等：起点值与终点值相同，退化为单点，不构成跨度区间，显式拒绝。 */
    ENDPOINTS_EQUAL,
}

/**
 * 区间端点记录：原片段 [original]、取值 [value]、是否纯阿拉伯数字 [arabicOnly]
 * （混用阿拉伯与中文写法时为 `false`，供上层按口径分流留痕）。
 *
 * @property original 端点原始片段（连接符两侧裁剪空白后的子串，原样带回不清洗）。
 * @property value 归一后的非负整数值；落 [NumeralRangeState.Parsed] 时必在合法阈值内。
 * @property arabicOnly `true` 为纯阿拉伯数字；`false` 为含中文数字或阿中混用。
 */
data class NumeralRangeEndpoint(
    val original: String,
    val value: Int,
    val arabicOnly: Boolean,
)

/**
 * 状态机事件轨迹：命中连接符 / 记录端点 / 拒绝各记一条；事件按原文扫描序排列，
 * 不依赖哈希序，供上层留痕、回放与定位是哪一处触发了判定。
 */
sealed interface NumeralRangeEvent {

    /** 命中单一连接符：[connector] 为连接符种类，[index] 为其在原始片段中的码点下标。 */
    data class ConnectorMatched(
        val connector: NumeralRangeConnector,
        val index: Int,
    ) : NumeralRangeEvent

    /** 端点取值落定：[role] 为起点 / 终点，[endpoint] 为端点记录。 */
    data class EndpointRecorded(
        val role: NumeralRangeEndpointRole,
        val endpoint: NumeralRangeEndpoint,
    ) : NumeralRangeEvent

    /** 片段被拒绝：[reason] 为枚举原因，[detail] 为可回读的人话说明。 */
    data class Rejected(
        val reason: NumeralRangeRejectReason,
        val detail: String,
    ) : NumeralRangeEvent
}

/**
 * 区间解析结论两态封闭集：已解析 / 拒绝。
 *
 * 消费方按 `when` 穷尽两支；新增分支必须先扩本 sealed，禁止在分支外补 `else` 静默兜底。
 */
sealed interface NumeralRangeState {

    /**
     * 已解析：[start] 为起点端点、[end] 为终点端点（两侧原样保留，不擅自交换）；
     * [connector] 为命中的连接符种类；[needsReversal] 为降序标记——起点值大于终点值时
     * 为 `true`，仅留痕待上层决定是否反转，本件不交换两端；[original] 为原始输入串；
     * [events] 为事件轨迹。
     */
    data class Parsed(
        val start: NumeralRangeEndpoint,
        val end: NumeralRangeEndpoint,
        val connector: NumeralRangeConnector,
        val needsReversal: Boolean,
        val original: String,
        val events: List<NumeralRangeEvent>,
    ) : NumeralRangeState

    /**
     * 拒绝：空片段 / 片段超长 / 无连接符 / 连接符重复 / 端点非数字 / 端点为负 /
     * 端点超上限 / 端点相等；[text] 为原始输入串（原样带回，不裁剪清洗），
     * [reason] 为枚举原因，[detail] 为人话说明，[events] 末位为拒绝事件。
     */
    data class Rejected(
        val text: String,
        val reason: NumeralRangeRejectReason,
        val detail: String,
        val events: List<NumeralRangeEvent>,
    ) : NumeralRangeState
}
