package io.legado.app.core.lang

/**
 * 书名 / 作者拆分的结果模型、分隔符枚举、置信度档、拒绝原因枚举与事件轨迹（纯数据、纯 JVM、
 * 零平台依赖、不读时钟 / 网络 / 资源文件，不 import `android.*` / `androidx.*` /
 * `io.legado.app.ui.*`）。
 *
 * 为什么单列本件：[BookMetaSplitter] 只负责按优先序扫描分隔符与段两侧空白归一；拆分结果
 * 两段、命中分隔符、置信度档、三态封闭结论与事件属于对外契约，先在本件钉死，接线层（书架卡片、
 * 搜索结果、导入解析等）只认这组 sealed 分支，不许另造一套书名 / 作者别名。本件不做书源规则解析、
 * 不做繁简 / 全半角归一、不做脚本切段。
 *
 * 〔结论口径〕三态互斥：已拆分（携带两段 + 分隔符 + 置信度）/ 仅书名（无分隔符命中）/ 拒绝
 * （原文空、原文超上限、书名段空、作者段空）；拒绝一律带枚举原因与人话详情，禁 `null`、禁空白态、
 * 禁静默降级。
 */

/**
 * 命中的分隔符类型枚举；枚举名即事件 [BookMetaEvent.SeparatorMatched] 的回源键，
 * 别处不许另造分隔符别名。[NONE] 仅用于仅书名态的语义占位。
 */
enum class BookMetaSeparator {

    /** 书名号包裹：串首《…》或〈…〉包裹书名，号后剩余段为作者（显式书名标记，优先序最高）。 */
    TITLE_QUOTES,

    /** 破折号：单 / 双 em dash、en dash、半角连字符等横杠串作为两段分界。 */
    DASH,

    /** 间隔号：中文间隔号 `·` 或片假名中间点 `・` 作为两段分界。 */
    INTERPUNCT,

    /** 括号补充：串尾成对圆括号内为作者，括号外剩余为书名。 */
    PAREN_SUPPLEMENT,

    /** 冒号：全角 `：` 或半角 `:` 作为两段分界（歧义最大，置信度最低）。 */
    COLON,

    /** 未命中任何分隔符；仅书名态使用，不参与匹配优先序。 */
    NONE,
}

/**
 * 置信度档枚举：按分隔符类型先验可靠性分三档；档表集中在本件，新增档必须先扩本枚举。
 */
enum class MetaConfidence {

    /** 高：书名号显式包裹书名，两段归属最不易误判。 */
    HIGH,

    /** 中：破折号 / 间隔号 / 括号补充，署名语境常见但存在书名内含同形符号的风险。 */
    MEDIUM,

    /** 低：冒号在正文与标题中复用率高，两段归属需上层结合语境复核。 */
    LOW,
}

/**
 * 拒绝原因枚举：与 [BookMetaState.Rejected] 分支一一对应，便于上层按原因留痕与分流。
 */
enum class BookMetaRejectReason {

    /** 原文为空串或仅含空白：无可拆分内容。 */
    EMPTY,

    /** 超上限：原文码点数或某一段码点数超过集中阈值，不截断继续拆分。 */
    OVERLONG,

    /** 书名段为空：分隔符命中后归一书名牌仍无正文。 */
    EMPTY_TITLE,

    /** 作者段为空：分隔符命中后归一作者段仍无正文。 */
    EMPTY_AUTHOR,
}

/**
 * 状态机事件轨迹：命中分隔符记一条、段归一记一条；未命中与拒绝各记一条。结论分支内带完整
 * 事件表，便于上层留痕、回放与定位是哪一类分隔符触发了拆分。
 */
sealed interface BookMetaEvent {

    /** 某类分隔符在原文 [index] 处命中；[separator] 为命中类型，下标为分隔符首码元位置。 */
    data class SeparatorMatched(
        val separator: BookMetaSeparator,
        val index: Int,
    ) : BookMetaEvent

    /** 两段完成两侧空白归一；[bookTitle] / [author] 为归一后的成品段。 */
    data class SegmentsTrimmed(
        val bookTitle: String,
        val author: String,
    ) : BookMetaEvent

    /** 无任何分隔符命中；[text] 为归一前的原始串。 */
    data class NoSeparatorHit(
        val text: String,
    ) : BookMetaEvent

    /** 被拒绝；[reason] 为枚举原因，[detail] 为可回读的人话说明。 */
    data class Rejected(
        val reason: BookMetaRejectReason,
        val detail: String,
    ) : BookMetaEvent
}

/**
 * 拆分结论三态封闭集：已拆分 / 仅书名 / 拒绝。
 *
 * 消费方按 `when` 穷尽三支；新增分支必须先扩本 sealed，禁止在分支外补 `else` 静默兜底。
 */
sealed interface BookMetaState {

    /**
     * 已拆分：命中分隔符并得到两段非空成品。
     *
     * @property bookTitle 归一后的书名段；仅两侧空白归一，段内空白原样保留。
     * @property author 归一后的作者段；口径同 [bookTitle]。
     * @property separator 命中的分隔符类型；禁止为 [BookMetaSeparator.NONE]。
     * @property confidence 与 [separator] 对应的置信度档。
     * @property events 本次拆分的事件轨迹；命中事件在前，归一事件在末位，按扫描序排列。
     */
    data class Split(
        val bookTitle: String,
        val author: String,
        val separator: BookMetaSeparator,
        val confidence: MetaConfidence,
        val events: List<BookMetaEvent>,
    ) : BookMetaState

    /**
     * 仅书名：无任何分隔符命中，整串归一后整体作为书名；不臆造作者段。
     *
     * @property bookTitle 归一后的唯一书名段。
     * @property events 本次判定的事件轨迹；未命中事件在末位。
     */
    data class TitleOnly(
        val bookTitle: String,
        val events: List<BookMetaEvent>,
    ) : BookMetaState

    /**
     * 拒绝：空原文 / 超上限 / 书名段空 / 作者段空；带原始串与枚举原因，不猜测署名、不落默认段。
     *
     * @property text 原始输入串（原样带回，不做裁剪清洗）。
     * @property reason 拒绝原因枚举。
     * @property detail 拒绝原因的人话说明，与 [reason] 同一口径。
     * @property events 本次判定的事件轨迹（拒绝事件在末位）。
     */
    data class Rejected(
        val text: String,
        val reason: BookMetaRejectReason,
        val detail: String,
        val events: List<BookMetaEvent>,
    ) : BookMetaState
}
