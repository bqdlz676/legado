package io.legado.app.ui.highlight

/**
 * 一条待汇总的高亮条目（不可变快照）。
 *
 * 为什么存在：导出摘要头部与「按书 / 按色档 / 按标签」统计都要先把高亮落成同一中立结构；
 * 本数据类不挂 Room 实体、不挂视图，消费方只读不改，避免统计口径散落在 ViewModel 字段里。
 *
 * @property bookId 所属书籍标识；去首尾空白后为空的条目由聚合器整体拒绝，不做默认归属。
 * @property tierKey 色档键，取值必须落在 [HighlightStatsTierKeys.ALLOWED] 白名单内；
 * 键名与 [HighlightMark] 五档枚举常量名一一对应，不另立档位。
 * @property tags 本高亮挂的标签名集合；标签在聚合时去首尾空白，纯空白标签不进入标签分面。
 * @property charCount 本高亮覆盖的正文字符数；不允许为负，0 表示占位空选。
 */
data class HighlightStatEntry(
    val bookId: String,
    val tierKey: String,
    val tags: Set<String>,
    val charCount: Int,
)

/**
 * 按色档键聚合的一档计数条目。
 *
 * @property tierKey 色档键，与 [HighlightStatEntry.tierKey] 同口径。
 * @property count 本档高亮条数。
 * @property charCount 本档高亮字符数合计。
 */
data class TierStatEntry(
    val tierKey: String,
    val count: Int,
    val charCount: Int,
)

/**
 * 按标签聚合的一个标签计数条目。
 *
 * @property tag 规范化（去首尾空白）后的标签名。
 * @property count 挂有该标签的高亮条数；一条高亮挂多个标签时，在每个标签下各计一条。
 * @property charCount 挂有该标签的高亮字符数合计；一条多标签高亮的字符数只在字典序首标签计一次，不按标签数重复累计。
 */
data class TagStatEntry(
    val tag: String,
    val count: Int,
    val charCount: Int,
)

/**
 * 汇总结果：按色档、按标签两张分面，外加总条数与总字符数。
 *
 * 守恒口径：[totalCount] 恒等于各色档 [TierStatEntry.count] 之和，[totalChars] 恒等于
 * 各色档 [TierStatEntry.charCount] 之和；标签分面一条多标签只计条数、字符数去重计一次，不参与条数守恒对账。
 *
 * @property tierBreakdown 按色档聚合结果，按色档键字典序稳定输出。
 * @property tagBreakdown 按标签聚合结果，按标签名字典序稳定输出。
 * @property totalCount 高亮总条数，等于输入条目数（合法批次）。
 * @property totalChars 高亮总字符数，等于各色档字符数之和。
 */
data class HighlightStatsSummary(
    val tierBreakdown: List<TierStatEntry>,
    val tagBreakdown: List<TagStatEntry>,
    val totalCount: Int,
    val totalChars: Int,
)

/** 拒绝归类；每个分支对应一类显式边界，禁 null、禁静默降级兜底。 */
enum class HighlightStatsRejectReason {

    /** 条目字符数为负；字符数只统计正文长度，不允许负长度。 */
    NEGATIVE_CHAR_COUNT,

    /** 色档键不在五档白名单内；非法键原样带回明细，不静默归入兜底档。 */
    INVALID_TIER_KEY,

    /** 书 id 去首尾空白后为空；空白归属不落任何书。 */
    BLANK_BOOK_ID,
}

/**
 * 色档键白名单：阈值集中一处，聚合器与单测共用，禁在别处自造档位键。
 *
 * 键名来源：[HighlightMark] 五档枚举常量名（KEY_POINT / GOLD_MARK / COPPER_TAG /
 * SECONDARY / LIGHT_NOTE）；色 token 名见 `docs/契约-设计token.json` 冻结表，本件只认枚举名。
 */
object HighlightStatsTierKeys {

    /** 合法色档键集合；与 [HighlightMark.entries] 一一对应，新增档位时由枚举侧同步。 */
    val ALLOWED: Set<String> = HighlightMark.entries.map { it.name }.toSet()

    /** 键是否在白名单内；空白键一律判非法，不做大小写或别名归一。 */
    fun isValid(key: String): Boolean = key in ALLOWED
}

/**
 * 高亮统计与导出摘要状态机的全部状态；消费方必须穷尽分支，禁漏分支后回退默认值。
 *
 * 生命周期：空快照 [Empty] → 提交一批条目 [HighlightStatsEvent.Snapshot] →
 * 终态 [Summarized] / [Empty] / [Rejected]；清空事件 [HighlightStatsEvent.Cleared] 回到空集态。
 */
sealed interface HighlightStatsState {

    /** 已汇总：携带汇总结果，内含总条数与总字符数。 */
    data class Summarized(
        /** 本次汇总的分面与总量。 */
        val summary: HighlightStatsSummary,
    ) : HighlightStatsState

    /** 空集：输入批次没有任何条目，不产出分面与总量。 */
    object Empty : HighlightStatsState

    /** 拒绝：带原因与人读明细，不回退默认集合、不补默认档位或归属书。 */
    data class Rejected(
        /** 失败归类；消费方按分支给提示，不做笼统报错。 */
        val reason: HighlightStatsRejectReason,
        /** 人读明细，记录失败时的具体取值（非法键名 / 负字符数 / 空白书 id）。 */
        val message: String,
    ) : HighlightStatsState
}

/** 统计状态机事件；纯数据，不持有视图、时钟与平台类型。 */
sealed interface HighlightStatsEvent {

    /** 提交一批高亮条目做汇总；聚合器逐条校验后收敛到终态。 */
    data class Snapshot(
        /** 待汇总条目列表；空列表落 [HighlightStatsState.Empty]。 */
        val entries: List<HighlightStatEntry>,
    ) : HighlightStatsEvent

    /** 清空当前汇总；回到空集态，不保留上一轮分面。 */
    object Cleared : HighlightStatsEvent
}
