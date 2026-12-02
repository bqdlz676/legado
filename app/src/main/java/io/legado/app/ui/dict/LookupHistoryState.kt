package io.legado.app.ui.dict

/**
 * 词条导航历史的 sealed 状态、事件、原因码与集中阈值（纯 Kotlin，不碰平台 / 视图类型）。
 *
 * 为什么存在：词典弹窗在「上一词 / 下一词」之间需要一条环形导航历史：压栈去重移顶、超深
 * 环形覆盖最旧、回退 / 前进游标移动、回退后再查截断前向历史。若用一个可变 List 加可空游标
 * 承载，空栈、越界、空词、超长、重复这些边界会藏进可空字段；本件把每个出口钉成 sealed
 * 分支，消费方按态穷尽分支，不许读成 `null` 兜底，也不许静默丢条目。
 *
 * 〔分工〕本件只管导航历史（去过哪些词、当前在哪一格），不做查词：候选命中 / 离线 / 失败
 * 归 WB03 [DictLookupState]，释义分块可见性归 WB23 [SenseExpandState]。迁移规则见
 * [LookupHistoryStack]。
 */

/**
 * 历史压栈拒绝原因码：与 [LookupHistoryState.Rejected] 分支一一对应，供上层按码分支提示。
 */
enum class LookupHistoryRejectReason {

    /** 词条为空：去首尾空白并压内部空白后无有效字符，不入栈。 */
    EMPTY,

    /** 词条超长：长度超 [LookupHistoryLimits.MAX_WORD_LENGTH]，不入栈。 */
    TOO_LONG,

    /** 同词重复：与当前游标所在词条完全相同，幂等无操作，不重复入栈。 */
    DUPLICATE,
}

/**
 * 状态原因码：与 sealed 分支一一对应，不靠匹配字符串猜状态。
 */
enum class LookupHistoryReasonCode {

    /** 空历史：初始态 / 清空后，无词条、无游标。 */
    EMPTY,

    /** 有历史：栈内有条目，尚未达到深度上限。 */
    ACTIVE,

    /** 栈顶已满：环形栈达到深度上限，再压栈将覆盖最旧条目。 */
    FULL,

    /** 拒绝：本次压栈被显式拒绝，带细分原因与被拒词面。 */
    REJECTED,
}

/**
 * 导航历史集中阈值：魔法数只在此处出现一次，改口径只改本对象，调用方与测试都回源这里。
 */
object LookupHistoryLimits {

    /**
     * 历史环形栈深度上限；达到上限后压栈覆盖最旧条目，不静默截断中间段。
     *
     * 兜底取值（W21：规格未给历史条数，无规格行号可锚）：50 条对应词典弹窗最近查询一屏可
     * 回溯的量级，与阅读类应用最近查询条数同级；待规格件确认后回源改本常量一处。
     */
    const val MAX_DEPTH: Int = 50

    /**
     * 单条历史词面长度上限；与 WB03 查词输入共用同一上限，避免两套字长表并存（W22）。
     *
     * 回源：[DictLookupLimits.MAX_QUERY_LENGTH]（`DictLookupState.kt:77`；该常量本身亦为
     * 兜底取值，待规格确认）。
     */
    const val MAX_WORD_LENGTH: Int = DictLookupLimits.MAX_QUERY_LENGTH
}

/**
 * 词条导航历史状态（sealed 四态；调用方按原因码 / 按分支穷尽，禁 `null` 兜底、禁静默降级）。
 */
sealed interface LookupHistoryState {

    /** 历史条目，新词在最前（下标 0 = 栈顶 / 最新）；空栈恒为空表。 */
    val entries: List<String>

    /** 当前游标：下标指向 [entries] 中当前词条；空栈为 -1。 */
    val cursor: Int

    /** 状态原因码；与本分支一一对应。 */
    val reasonCode: LookupHistoryReasonCode

    /** 是否可回退：游标之后还有更旧词条（未落在最旧一条）。 */
    val canBack: Boolean
        get() = cursor in 0 until entries.lastIndex

    /** 是否可前进：游标之前还有更新词条（未落在栈顶）。 */
    val canForward: Boolean
        get() = cursor > 0

    /** 空历史：初始态 / 全量清空后，无词条、无游标。 */
    data object Empty : LookupHistoryState {
        override val entries: List<String> = emptyList()
        override val cursor: Int = -1
        override val reasonCode: LookupHistoryReasonCode = LookupHistoryReasonCode.EMPTY
    }

    /**
     * 有历史：栈内有条目，尚未达到深度上限。
     *
     * @property entries 新词在前；[cursor] 为当前下标，落在 [entries.indices] 内
     */
    data class Active(
        override val entries: List<String>,
        override val cursor: Int,
    ) : LookupHistoryState {
        override val reasonCode: LookupHistoryReasonCode = LookupHistoryReasonCode.ACTIVE
    }

    /**
     * 栈顶已满：环形栈达到 [LookupHistoryLimits.MAX_DEPTH]；再压栈时最旧条目被覆盖。
     *
     * @property entries 新词在前，长度恒为 [LookupHistoryLimits.MAX_DEPTH]
     * @property cursor 当前下标，落在 [entries.indices] 内
     */
    data class Full(
        override val entries: List<String>,
        override val cursor: Int,
    ) : LookupHistoryState {
        override val reasonCode: LookupHistoryReasonCode = LookupHistoryReasonCode.FULL
    }

    /**
     * 拒绝：本次压栈被显式拒绝；保留拒绝前的历史快照 [previous]，调用方回读旧栈继续展示，
     * 拒绝态不参与后续回退 / 前进迁移的新状态计算（回读快照口径）。
     *
     * @property rejectedWord 被拒词面（原样留痕，未归一）
     * @property reason 细分拒绝原因
     * @property reasonMessage 可展示的拒绝说明，带上限数值或重复口径
     * @property previous 拒绝前的历史态；初始空栈上的拒绝为 [Empty]
     */
    data class Rejected(
        val rejectedWord: String,
        val reason: LookupHistoryRejectReason,
        val reasonMessage: String,
        val previous: LookupHistoryState,
    ) : LookupHistoryState {
        override val entries: List<String> = previous.entries
        override val cursor: Int = previous.cursor
        override val reasonCode: LookupHistoryReasonCode = LookupHistoryReasonCode.REJECTED
    }
}

/**
 * 导航历史事件（sealed 四类：压栈、回退、前进、全量清空）。
 */
sealed interface LookupHistoryEvent {

    /**
     * 压栈：把查询词记入历史；去重移顶 / 超深覆盖最旧 / 回退后截断前向均在栈件内裁决。
     *
     * @property word 用户查询词；归一与空 / 超长 / 重复判定在栈件内完成，事件只携原始文本
     */
    data class Push(val word: String) : LookupHistoryEvent

    /** 回退：游标移向更旧一条；已在最旧一条则不越界、原样保留当前态。 */
    data object Back : LookupHistoryEvent

    /** 前进：游标移向更新一条；已在栈顶则不越界、原样保留当前态。 */
    data object Forward : LookupHistoryEvent

    /** 全量清空：清空条目与游标，回到 [LookupHistoryState.Empty]。 */
    data object Clear : LookupHistoryEvent
}
