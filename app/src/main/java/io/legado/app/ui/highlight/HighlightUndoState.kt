package io.legado.app.ui.highlight

/**
 * 高亮删除撤销 / 重做栈的阈值集中表：栈深上限、批量上限、过期时长三处常量只在此定义，
 * 机器与单测一律引用本表，禁在实现里散落魔法数。
 *
 * 兜底口径（W21）：规格切片与《落文-原文-04-八项新功能》均未单列高亮删除撤销栈的
 * 栈深、批量条数与存活时长；取值参考同包 [HighlightRuleTransferMachine] 的上限先例，
 * 理由见交付报告 §交付。
 */
object HighlightUndoLimits {

    /**
     * 撤销栈可保留的记录条数上限（兜底：规格无条目；取 20 步，覆盖最近一次到最近二十次
     * 删除动作，超出按入栈先后淘汰最旧记录，淘汰条数由机器结果显式回报，不静默丢弃）。
     */
    const val MAX_UNDO_DEPTH = 20

    /**
     * 单次批量删除允许合并为一条可撤销记录的最大条目数（兜底：规格无条目；参考规则导入
     * 上限 200 下调至 100，一次多选删除的常见量级低于规则贴入，超出整批拒绝、不截断后段）。
     */
    const val MAX_BULK_SIZE = 100

    /**
     * 条目可撤销存活时长，单位毫秒（兜底：规格无条目；取 5 分钟，避免跨会话残留过期删除
     * 记录；早于 `now - UNDO_TTL_MILLIS` 的记录在下次入栈时淘汰，淘汰条数显式回报）。
     */
    const val UNDO_TTL_MILLIS = 300_000L
}

/**
 * 一条被删除的高亮记录：可撤销条目的最小信息单元，纯数据、不挂 Room 实体与视图对象。
 *
 * 为什么存在：删除动作要能被撤销，必须在删除当下把高亮标识、所属书籍、区块起止与删除时刻
 * 固化成中立结构；撤销 / 重做只搬运本结构，不回查数据库，保证状态机纯函数可单测推演。
 *
 * @property highlightId 高亮条目主键；空白视为非法条目，不做默认兜底。
 * @property bookId 所属书籍 id；不同书的条目在记录内原样保留，机器不跨书归并、不跨书拆分。
 * @property chapterKey 所属章节 / 段落标识；同书不同章节的区块各自留痕。
 * @property start 区块起止偏移下界（含），字符偏移 0 起始。
 * @property end 区块起止偏移上界（不含）；`end < start` 视为畸形条目。
 * @property deletedAt 删除时刻（epoch millis）；由调用方时钟注入，状态机自身不读时钟。
 */
data class HighlightDeletedEntry(
    val highlightId: String,
    val bookId: Long,
    val chapterKey: String,
    val start: Int,
    val end: Int,
    val deletedAt: Long,
)

/**
 * 一条入栈的可撤销记录：一次删除动作（单条或批量合并）的整体快照。
 *
 * 为什么存在：批量删除在交互上是一次动作，撤销也必须整体回退；故同一批删除的多条目合并为
 * 同一记录入栈，撤销 / 重做在栈层级整条搬运，记录内条目顺序与入参顺序一致。
 *
 * @property entries 本次删除的条目；单条删除时列表长度为 1，批量删除时为合并后的多条。
 * @property deletedAt 本记录删除时刻，取条目删除时刻的最晚值，供过期淘汰判定。
 */
data class HighlightUndoRecord(
    val entries: List<HighlightDeletedEntry>,
    val deletedAt: Long,
) {

    /** 记录内条目条数。 */
    val size: Int get() = entries.size

    /** 记录涉及的书籍 id 集合；只用于跨书隔离核对，不参与定序。 */
    val bookIds: Set<Long> get() = entries.map { it.bookId }.toSet()
}

/** 撤销 / 重做链路的拒绝原因；每个分支对应一类显式边界，禁 null、禁静默降级兜底。 */
enum class UndoRejectReason {

    /** 待删除条目清单为空，或条目字段非法（空白 id、负下标、区间倒置、时刻为负）。 */
    ENTRY_EMPTY,

    /** 栈深上限非正（0 或负数）；上限必须为正整数，否则栈语义不成立。 */
    DEPTH_LIMIT_NON_POSITIVE,

    /** 单次批量删除条目数超过 [HighlightUndoLimits.MAX_BULK_SIZE]；整批拒绝、不截断后段。 */
    BULK_OVER_LIMIT,

    /** 撤销栈为空，没有可撤销的记录（撤销请求落到空栈）。 */
    NOTHING_TO_UNDO,

    /** 重做栈为空，没有可重做的记录（重做请求落到空栈）。 */
    NOTHING_TO_REDO,
}

/**
 * 撤销 / 重做链路的密封状态；消费方必须穷尽五个分支，漏分支不得回退默认栈。
 *
 * 栈口径：撤销栈底在前、栈顶在末位；重做栈同序。新删除动作清空重做栈；撤销把栈顶记录
 * 从撤销栈移到重做栈顶；重做把栈顶记录从重做栈压回撤销栈顶。
 */
sealed interface HighlightUndoState {

    /**
     * 可撤销：撤销栈非空。
     *
     * @property undoStack 撤销栈，栈底在前、栈顶在末位。
     * @property redoStack 重做栈；可撤销态下可为空，也可能保留此前撤销留下的待重做记录。
     */
    data class Undoable(
        val undoStack: List<HighlightUndoRecord>,
        val redoStack: List<HighlightUndoRecord>,
    ) : HighlightUndoState {

        /** 撤销栈深（记录条数，不含重做栈）。 */
        val depth: Int get() = undoStack.size

        /** 最近一条（栈顶）记录；撤销栈非空时必有值。 */
        val latest: HighlightUndoRecord get() = undoStack.last()
    }

    /**
     * 已撤销无重做：撤销栈已空、重做栈非空；此时只能重做，不能再撤销。
     *
     * @property redoStack 待重做记录栈，栈底在前、栈顶在末位。
     */
    data class RedoOnly(val redoStack: List<HighlightUndoRecord>) : HighlightUndoState

    /** 无可撤销：撤销栈与重做栈皆空，链路尚未接收任何删除动作。 */
    object Empty : HighlightUndoState

    /**
     * 拒绝：携带原因码与人读明细；不回退默认栈、不静默降级，明细用于日志与提示。
     *
     * @property reason 拒绝归类；消费方按分支给提示，不做笼统报错。
     * @property detail 人读明细，记录触发拒绝时的具体取值。
     */
    data class Rejected(val reason: UndoRejectReason, val detail: String) : HighlightUndoState
}

/**
 * 撤销 / 重做链路的输入事件；状态机为纯函数，事件只携带入参与时刻，不持有可变状态。
 */
sealed interface HighlightUndoEvent {

    /**
     * 一次删除（单条或批量）；批量条目合并为一条可撤销记录入栈。
     *
     * @property entries 本次删除条目，顺序即批量顺序；机器不就地改动本列表。
     * @property now 当前时刻（epoch millis），由调用方时钟注入，供过期淘汰判定。
     */
    data class Deleted(val entries: List<HighlightDeletedEntry>, val now: Long) : HighlightUndoEvent

    /** 撤销请求：从撤销栈顶弹出一条记录到重做栈顶。 */
    object Undo : HighlightUndoEvent

    /** 重做请求：把重做栈顶记录压回撤销栈顶。 */
    object Redo : HighlightUndoEvent
}
