package io.legado.app.core.lang

/**
 * 段落文本方向判定的封闭结论类型、段模型与事件轨迹（纯数据、纯 JVM、零平台依赖，
 * 不读时钟 / 网络 / 资源文件，不 import `android.*` / `androidx.*` / `io.legado.app.ui.*`）。
 *
 * 为什么单列本件：[TextDirectionResolver] 只负责按首个强方向字符裁决；方向枚举、段模型、
 * 三态结论与事件属于对外契约，先在本件钉死。接线层（排版 / 排版缓存 / TTS 等）只认这组
 * sealed 分支，不许另造一套方向别名。本件不做换行重排、不查字体链、不解析 BCP-47 语言标签。
 *
 * 〔判定口径〕段内首个强方向字符（希伯来 / 阿拉伯字母判 RTL，拉丁 / 中日韩字母判 LTR）
 * 定段方向；数字、标点、空白及其余符号为中性字符，不改变方向；整段全中性时继承上一段方向，
 * 无上一段则落缺省 LTR 并显式标 `inherited = false`。空段、纯空白段、超长段落 [Rejected]，
 * 不猜方向、不静默降级。
 *
 * 〔边界口径〕三态互斥，结论一律带原因或依据字符位置；禁 `null`、禁空白态、禁静默吞异常。
 */

/**
 * 段落基线书写方向。
 *
 * [NEUTRAL] 只表示「段内尚未出现强方向字符」，供全中性段在裁决前传递上下文；
 * 对外有效方向由结论分支的 `direction` / `effectiveDirection` 给出。
 */
enum class TextDirection {

    /** 横排左起（拉丁、中日韩等 LTR 脚本常规）。 */
    LTR,

    /** 横排右起（希伯来、阿拉伯等 RTL 脚本）。 */
    RTL,

    /** 中性未定：段内无强方向字符，方向待继承或落缺省。 */
    NEUTRAL,
}

/**
 * 拒绝原因枚举：与 [TextDirectionState.Rejected] 分支一一对应，便于上层按原因留痕与分流。
 */
enum class RejectReason {

    /** 空段：原始串长度为 0。 */
    EMPTY,

    /** 纯空白段：去空白后为空（空格、制表符、换行等）。 */
    BLANK,

    /** 超长段：码元数超过 [TextDirectionResolver.MAX_PARAGRAPH_LENGTH]，不截断继续判定。 */
    OVERLONG,
}

/**
 * 段模型：原文、段首强方向字符位置、强方向字符计数。
 *
 * @property text 原始段落串（原样带回，不做裁剪 / 清洗 / 规范化）。
 * @property firstStrongIndex 段内首个强方向字符在 [text] 中的下标；无强字符时为 `null`。
 * @property strongCount 段内强方向字符总数（中性字符不计入）。
 */
data class ParagraphModel(
    val text: String,
    val firstStrongIndex: Int?,
    val strongCount: Int,
)

/**
 * 状态机事件轨迹：命中强字符、全中性继承、拒绝各记一条；结论分支内带完整事件表，
 * 便于上层留痕、回放与定位是哪个字符 / 哪段上下文决定了方向。
 */
sealed interface DirectionEvent {

    /** 段内出现强方向字符 [direction]，依据字符位于下标 [basisIndex]。 */
    data class StrongBasis(
        val direction: TextDirection,
        val basisIndex: Int,
    ) : DirectionEvent

    /** 整段全中性：上文方向 [previous]（无上一段为 `null`），落有效方向 [effective]；
     *  [inherited] 标有效方向是否来自上文，缺省兜底时为 `false`。 */
    data class Inherited(
        val previous: TextDirection?,
        val effective: TextDirection,
        val inherited: Boolean,
    ) : DirectionEvent

    /** 段被拒绝；[reason] 为枚举原因，[detail] 为可回读的人话说明。 */
    data class Rejected(
        val reason: RejectReason,
        val detail: String,
    ) : DirectionEvent
}

/**
 * 判定结论三态封闭集：已定 / 中性未定（继承）/ 拒绝。
 *
 * 消费方按 `when` 穷尽三支；新增分支必须先扩本 sealed，禁止在分支外补 `else` 静默兜底。
 */
sealed interface TextDirectionState {

    /**
     * 已定：段内存在强方向字符，方向由段首强字符 [basisIndex] 决定。
     *
     * @property model 段模型（原文、首强位置、强字符计数）。
     * @property direction 判定落定的基线方向，恒为 [TextDirection.LTR] 或 [TextDirection.RTL]。
     * @property basisIndex 依据强字符在原文中的下标；与 [ParagraphModel.firstStrongIndex] 一致。
     * @property inherited 已定段方向不来自上文，恒为 `false`；留此字段供三态字段对齐。
     * @property events 本次判定的事件轨迹（强字符事件在末位）。
     */
    data class Determined(
        val model: ParagraphModel,
        val direction: TextDirection,
        val basisIndex: Int,
        val inherited: Boolean,
        val events: List<DirectionEvent>,
    ) : TextDirectionState

    /**
     * 中性未定：整段全中性（数字 / 标点 / 空白等），无强字符可定方向。
     *
     * @property model 段模型；[ParagraphModel.firstStrongIndex] 为 `null`、`strongCount` 为 0。
     * @property effectiveDirection 实际采用方向：有上文取上文，无上一段落缺省 LTR。
     * @property previousDirection 上一段有效方向；无上一段或上文被拒绝未建立方向时为 `null`。
     * @property inherited `true` 表示有效方向继承自上文；`false` 表示无上一段、落缺省 LTR。
     * @property events 本次判定的事件轨迹（继承事件在末位）。
     */
    data class NeutralUndetermined(
        val model: ParagraphModel,
        val effectiveDirection: TextDirection,
        val previousDirection: TextDirection?,
        val inherited: Boolean,
        val events: List<DirectionEvent>,
    ) : TextDirectionState

    /**
     * 拒绝：空段 / 纯空白段 / 超长段；带原始串与枚举原因，不猜测方向、不落缺省。
     *
     * @property text 原始输入串（原样带回，不做裁剪清洗）。
     * @property reason 拒绝原因枚举。
     * @property detail 拒绝原因的人话说明，与 [reason] 同一口径。
     * @property events 本次判定的事件轨迹（拒绝事件在末位）。
     */
    data class Rejected(
        val text: String,
        val reason: RejectReason,
        val detail: String,
        val events: List<DirectionEvent>,
    ) : TextDirectionState
}
