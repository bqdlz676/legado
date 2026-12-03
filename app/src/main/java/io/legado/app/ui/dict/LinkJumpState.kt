package io.legado.app.ui.dict

/**
 * 释义内互链跳转返回栈的 sealed 状态、事件、原因码与集中阈值（纯 Kotlin，不碰平台 / 视图类型）。
 *
 * 为什么存在：词典释义正文里的互链被点击后，需要一条 LIFO 返回栈记录「从哪一层跳到哪一层」：
 * 跳转入栈、返回出栈、同词条重复跳转不再产生重复层、栈深到顶拒绝新层、返回到根层后不再环绕。
 * 若用一个可变 List 加可空当前层承载，空栈返回、负锚点、空键、超深、重复这些边界会藏进可空
 * 字段；本件把每个出口钉成 sealed 分支，消费方按态穷尽分支，不许读成 `null` 兜底，也不许静默
 * 丢层或静默截断。
 *
 * 〔分工〕本件只管释义内互链的「跳转 ↔ 返回」层栈；查词命中 / 离线 / 失败归 [DictLookupState]，
 * 释义文本内查询词下标定位归 [DictHitLocator]，词条来源分组归 [DictGroupMachine]，词典包版本
 * 比较归 [DictVersionComparator]；词条导航历史（上一词 / 下一词环形历史）归 [LookupHistoryState]，
 * 两者口径不同，见报告冲突矩阵。
 */

/**
 * 一条互链跳转记录：落点词条键与其在释义内的锚点偏移；锚点偏移为释义字符下标，非负。
 *
 * @property termKey 归一后的词条键（空白已折叠，不含首尾空白）
 * @property anchorOffset 落点在释义文本中的字符下标；[LinkJumpRejectReason.NEGATIVE_ANCHOR]
 *   之外的记录恒非负
 */
data class LinkJumpEntry(
    val termKey: String,
    val anchorOffset: Int,
)

/**
 * 跳转 / 返回拒绝原因码：与 [LinkJumpState.Rejected] 分支一一对应，供上层按码分支提示。
 */
enum class LinkJumpRejectReason {

    /** 词条键空白：归一后无有效字符，不入栈、不跳转。 */
    EMPTY_KEY,

    /** 锚点偏移为负：下标小于 0，落点非法，不入栈。 */
    NEGATIVE_ANCHOR,

    /** 栈深超上限：当前层数已达 [LinkJumpLimits.MAX_DEPTH]，新层被拒，不淘汰旧层。 */
    DEPTH_EXCEEDED,

    /** 同词条重复：词条键已在层栈内，幂等无操作，不产生重复层。 */
    DUPLICATE_TERM,

    /** 栈空返回：层栈为空（已在根）仍触发返回，无可回退词条。 */
    EMPTY_STACK_BACK,

    /** 词条键超长：归一后长度超 [LinkJumpLimits.MAX_KEY_LENGTH]，不入栈，不静默截断。 */
    KEY_TOO_LONG,
}

/**
 * 状态原因码：与 sealed 分支一一对应，不靠匹配字符串猜状态。
 */
enum class LinkJumpReasonCode {

    /** 已跳转：新词条入栈为当前层。 */
    JUMPED,

    /** 已返回：出栈回到上一层，携带回退到的词条与出栈数。 */
    RETURNED,

    /** 已在根：层栈为空，无可返回词条；携带触发方向。 */
    AT_ROOT,

    /** 拒绝：本次跳转 / 返回被显式拒绝，带细分原因与入参留痕。 */
    REJECTED,
}

/**
 * 根态方向：标记进入 [LinkJumpState.AtRoot] 的来路；初始根态为 [IDLE]，从根层返回后为 [BACK]。
 */
enum class LinkJumpDirection {

    /** 初始根态：尚未发生过跳转，无返回方向。 */
    IDLE,

    /** 根处返回：从唯一根层出栈到达根，方向为向根回退。 */
    BACK,
}

/**
 * 互链跳转集中阈值：魔法数只在此处出现一次，改口径只改本对象，调用方与测试都回源这里。
 */
object LinkJumpLimits {

    /**
     * 层栈深度上限（最多同时保留的互链层数）；达到上限后新跳转显式拒绝，不淘汰旧层、不静默截断。
     *
     * 兜底取值（W21：规格切片与 [DictLookupState] 系列件均未给释义内互链栈深条目，无规格行号
     * 可锚）：取值 5，借鉴壳级返回栈先例 `app/src/main/java/io/legado/app/ui/main/NavShellState.kt:144`
     * （`MAX_BACK_STACK_DEPTH = 5`）；该先例是壳级 Tab 返回栈，非释义互链规格，仅作量级参照，
     * 待规格件确认后回源改本常量一处。
     */
    const val MAX_DEPTH: Int = 5

    /**
     * 词条键长度上限；与查词输入共用同一上限，避免两套字长表并存（W22）。
     *
     * 回源：[DictLookupLimits.MAX_QUERY_LENGTH]（`DictLookupState.kt:77`；该常量本身亦为
     * 兜底取值，待规格确认）。
     */
    const val MAX_KEY_LENGTH: Int = DictLookupLimits.MAX_QUERY_LENGTH
}

/**
 * 释义内互链跳转状态（sealed 四态；调用方按原因码 / 按分支穷尽，禁 `null` 兜底、禁静默降级）。
 */
sealed interface LinkJumpState {

    /** 层栈记录列表，根层在下标 0，当前层恒为末位；空栈恒为空表。 */
    val entries: List<LinkJumpEntry>

    /** 当前层数：等于 [entries] 条数；根态 / 拒绝态按快照口径回读。 */
    val depth: Int
        get() = entries.size

    /** 状态原因码；与本分支一一对应。 */
    val reasonCode: LinkJumpReasonCode

    /**
     * 已跳转：词条入栈成为当前层。
     *
     * @property entries 层栈，根层在前；[current] 恒为 [entries] 末位
     * @property current 当前层记录（词条键 + 锚点偏移）
     */
    data class Jumped(
        override val entries: List<LinkJumpEntry>,
        val current: LinkJumpEntry,
    ) : LinkJumpState {
        override val reasonCode: LinkJumpReasonCode = LinkJumpReasonCode.JUMPED
    }

    /**
     * 已返回：出栈一层回到上一层。
     *
     * @property entries 出栈后的层栈；[restored] 恒为其末位
     * @property restored 回退到的上层记录
     * @property poppedCount 本次出栈层数；本机一次返回只出一层，恒为 1
     */
    data class Returned(
        override val entries: List<LinkJumpEntry>,
        val restored: LinkJumpEntry,
        val poppedCount: Int,
    ) : LinkJumpState {
        override val reasonCode: LinkJumpReasonCode = LinkJumpReasonCode.RETURNED
    }

    /**
     * 已在根：层栈为空，无可返回词条；不环绕、不回绕到已丢弃的层。
     *
     * @property direction 进入根态的来路方向；初始为 [LinkJumpDirection.IDLE]，
     *   从根层返回后为 [LinkJumpDirection.BACK]
     */
    data class AtRoot(
        val direction: LinkJumpDirection,
    ) : LinkJumpState {
        override val entries: List<LinkJumpEntry> = emptyList()
        override val reasonCode: LinkJumpReasonCode = LinkJumpReasonCode.AT_ROOT
    }

    /**
     * 拒绝：本次跳转 / 返回被显式拒绝；保留拒绝前的层栈快照 [previous]，调用方回读旧栈继续展示，
     * 拒绝态不参与后续迁移的新层计算（回读快照口径）。
     *
     * @property reason 细分拒绝原因
     * @property rejectedKey 被拒词条键（原样留痕，未归一；栈空返回时为空串）
     * @property rejectedAnchor 被拒锚点偏移（栈空返回时为 -1 留痕）
     * @property reasonMessage 可展示的拒绝说明，带上限数值或重复口径
     * @property previous 拒绝前的状态；初始根态上的拒绝为 [AtRoot]
     */
    data class Rejected(
        val reason: LinkJumpRejectReason,
        val rejectedKey: String,
        val rejectedAnchor: Int,
        val reasonMessage: String,
        val previous: LinkJumpState,
    ) : LinkJumpState {
        override val entries: List<LinkJumpEntry> = previous.entries
        override val reasonCode: LinkJumpReasonCode = LinkJumpReasonCode.REJECTED
    }

    /** 初始态：根层为空、方向 IDLE；冷启与全量复位后落在本态。 */
    companion object {
        val Initial: AtRoot = AtRoot(LinkJumpDirection.IDLE)
    }
}

/**
 * 互链跳转事件（sealed 两类：跳转、返回）。
 */
sealed interface LinkJumpEvent {

    /**
     * 跳转：点击释义内互链，按词条键 + 锚点偏移入栈；空键 / 负锚点 / 超长 / 重复 / 超深在机器内裁决。
     *
     * @property termKey 被点词条键；归一与空 / 超长 / 重复判定在机器内完成，事件只携原始文本
     * @property anchorOffset 落点在释义文本中的字符下标
     */
    data class Jump(
        val termKey: String,
        val anchorOffset: Int,
    ) : LinkJumpEvent

    /** 返回：出栈一层回到上一层；已在根则落拒绝态，不环绕。 */
    data object Return : LinkJumpEvent
}
