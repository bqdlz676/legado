package io.legado.app.ui.highlight

/**
 * 一条高亮与标签 / 笔记的绑定记录（不可变快照）。
 *
 * 为什么存在：本状态机只回答「哪条高亮挂了哪些标签、是否挂了笔记」，不碰着色档位、
 * 不碰选区区间；记录钉成不可变数据类，消费方只读不改，避免绑定状态散落在 ViewModel 字段里。
 *
 * @property highlightId 高亮唯一标识；去首尾空白后比较，空白标识不进入合法记录。
 * @property tags 本高亮挂的标签名集合；标签名去首尾空白后比对，集合内不重复。
 * @property noteId 关联笔记标识；null 表示本高亮未挂笔记，标签与笔记可共存也可各自独有。
 */
data class HighlightTagBindRecord(
    val highlightId: String,
    val tags: Set<String>,
    val noteId: String?,
)

/**
 * 跨高亮复用清单条目：同一规范化标签名出现在多个高亮上。
 *
 * @property tag 规范化（去首尾空白）后的标签名。
 * @property highlightIds 挂有该标签的高亮标识列表，按字典序稳定输出，不依赖集合遍历序。
 */
data class TagReuseEntry(
    val tag: String,
    val highlightIds: List<String>,
)

/** 拒绝归类；每个分支对应一类显式边界，禁 null、禁静默降级兜底。 */
enum class TagBindRejectReason {

    /** 标签名为空白（去首尾空白后仍为空），且本次并非纯笔记绑定。 */
    BLANK_TAG,

    /** 同一高亮重复绑同一标签；本机器归一为幂等空转（不重复入集），本分支保留给需要严格判重报错的前端口径。 */
    DUPLICATE_TAG,

    /** 单条高亮挂的标签数超过 [HighlightTagBinding.MAX_TAGS_PER_HIGHLIGHT] 上限。 */
    TAG_LIMIT_EXCEEDED,

    /** 笔记与标签同时为空的空壳记录；高亮标识本身为空也归入本边界。 */
    EMPTY_SHELL,
}

/**
 * 高亮标签与笔记绑定状态机的全部状态；消费方必须穷尽分支，禁止漏分支后回退默认值。
 *
 * 生命周期：空快照 [Bound]（空映射）→ 绑定 / 解绑 / 挂笔记 / 摘笔记 →
 * 终态 [Bound] / [Unbound] / [Conflict] / [Rejected]。
 */
sealed interface HighlightTagBindState {

    /** 已绑定：当前高亮→标签 / 笔记映射快照，按高亮 id 字典序稳定输出。 */
    data class Bound(
        /** 仍持有标签或笔记的记录快照。 */
        val entries: List<HighlightTagBindRecord>,
    ) : HighlightTagBindState

    /** 已解绑：标签集被解空（且无笔记留存）的高亮 id 集，附剩余仍持有绑定的记录快照。 */
    data class Unbound(
        /** 标签与笔记均被解空的高亮标识列表，字典序稳定。 */
        val emptyHighlightIds: List<String>,
        /** 解空之后剩余仍持有绑定的记录快照。 */
        val entries: List<HighlightTagBindRecord>,
    ) : HighlightTagBindState

    /** 冲突：标签跨高亮复用清单；复用不静默允许，附当前未改动的记录快照。 */
    data class Conflict(
        /** 命中跨高亮复用的标签清单，按标签名字典序稳定。 */
        val reused: List<TagReuseEntry>,
        /** 冲突发生前未改动的记录快照；既有绑定保持可用。 */
        val entries: List<HighlightTagBindRecord>,
    ) : HighlightTagBindState

    /** 拒绝：带原因与人读明细，不回退默认值、不补默认标签或笔记。 */
    data class Rejected(
        /** 失败归类；消费方按分支给提示，不做笼统报错。 */
        val reason: TagBindRejectReason,
        /** 人读明细，记录失败时的具体取值。 */
        val message: String,
    ) : HighlightTagBindState
}

/** 绑定状态机事件；纯数据，不持有视图、时钟与平台类型。 */
sealed interface HighlightTagBindEvent {

    /**
     * 给高亮挂标签；noteId 非空时一并挂笔记。
     * 标签去空白后为空且 noteId 也为空 → 空壳拒绝；标签为空但 noteId 非空 → 纯笔记绑定，合法。
     */
    data class BindTag(
        /** 目标高亮标识。 */
        val highlightId: String,
        /** 待挂标签名；允许空白（此时按纯笔记绑定处理）。 */
        val tag: String,
        /** 一并挂的笔记标识；null 表示本次不动笔记。 */
        val noteId: String? = null,
    ) : HighlightTagBindEvent

    /** 从高亮摘除一个标签；标签不在集合内时幂等空转。 */
    data class UnbindTag(
        /** 目标高亮标识。 */
        val highlightId: String,
        /** 待摘除标签名。 */
        val tag: String,
    ) : HighlightTagBindEvent

    /** 给高亮挂 / 换笔记（不动标签集）；无既有记录时落成纯笔记记录。 */
    data class AttachNote(
        /** 目标高亮标识。 */
        val highlightId: String,
        /** 笔记标识；空白视为未提供。 */
        val noteId: String,
    ) : HighlightTagBindEvent

    /** 摘除高亮上的笔记（不动标签集）；摘后标签与笔记皆空则该高亮进入已解绑态。 */
    data class DetachNote(
        /** 目标高亮标识。 */
        val highlightId: String,
    ) : HighlightTagBindEvent
}
