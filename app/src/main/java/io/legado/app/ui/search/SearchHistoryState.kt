package io.legado.app.ui.search

/**
 * WB279 · 搜索历史容量与重复置顶判定状态定义（ui/search 层纯 JVM，不持有平台类型）。
 *
 * 职责边界：本文件只持有历史词条快照、sealed 状态 / 原因码分支与集中阈值；归并、置顶、
 * 淘汰等迁移规则见 [SearchHistoryPlanner]。本件不碰时钟、存储、网络与视图类型：历史入参
 * 为一串词面（`List<String>`，约定最近在前），可在普通 JVM 单测内逐分支推演。
 *
 * 〔六类语义边界，逐条钉死〕
 * 1. 空白 / 仅空格（含全角空格）：归一后无有效字符，落 [SearchHistoryRejectReason.BLANK_KEYWORD]；
 * 2. 长度为 1 的短词：归一后短于 [SearchHistoryLimits.MIN_KEYWORD_LENGTH]，落
 *    [SearchHistoryRejectReason.KEYWORD_TOO_SHORT]；
 * 3. 重复项已存在：归一后相等即判重复，旧位移除、新词置顶，不重复占位，不走拒绝态；
 * 4. 容量为 0 或负：上限非法，落 [SearchHistoryRejectReason.ILLEGAL_LIMIT]，先于词面校验；
 * 5. 全角与半角混写：全角字母 / 数字 / 空格折半角后再比较与入库，混写本身不拒绝；
 * 6. 超长关键词：原始串超过 [SearchHistoryLimits.MAX_KEYWORD_LENGTH]，落
 *    [SearchHistoryRejectReason.KEYWORD_OVERFLOW]，不做静默截断。
 *
 * 〔不归并口径〕仅归一后完全相等才算重复；前缀相同（如「三国」与「三国演义」）保留为两条，
 * 前缀 / 同义归并属召回扩词域，本件不做，避免两套归一口径并存（W22）。
 *
 * 纯 Kotlin：不 import `android.*` / `androidx.*` / `io.legado.app.ui.*` 其他包，同包类型直接引用。
 */

/**
 * 搜索历史集中阈值：魔法数只在此处出现一次，改口径只改本对象，调用方与测试都回源这里。
 */
object SearchHistoryLimits {

    /**
     * 历史词条容量上限；达到上限后再记录，淘汰尾位（最旧）条目并逐条回报被淘汰词。
     *
     * 锚点（W21）：同层纯 `List<String>` 搜索历史既有常量
     * `app/src/main/java/io/legado/app/ui/main/search/SearchTokens.kt:110`
     * `HISTORY_LIMIT = 12`；本件与同层口径对齐取 12，不另立档位。
     */
    const val DEFAULT_MAX_ENTRIES: Int = 12

    /**
     * 关键词最短长度（字符数）；归一后短于此值落短词拒绝态。
     *
     * 锚点（W21）：检索域既有短词门槛 `core/src/main/java/io/legado/app/core/annotate/
     * AnnotationSearchState.kt:34` `MIN_KEYWORD_LENGTH = 2`；本件同档取 2，单字词不入库。
     */
    const val MIN_KEYWORD_LENGTH: Int = 2

    /**
     * 关键词原始串最大字符数；超出落超长拒绝态，不静默截断。
     *
     * 锚点（W21）：检索词规整件 `core/src/main/java/io/legado/app/core/search/
     * QueryNormalizer.kt:42` `MAX_RAW_LENGTH = 256`；本件沿用同一超长闸门，口径不双立。
     */
    const val MAX_KEYWORD_LENGTH: Int = 256
}

/**
 * 历史记录拒绝原因码：与 [SearchHistoryState.Rejected] 分支一一对应，供上层按码分支提示；
 * 不靠匹配字符串猜状态。
 */
enum class SearchHistoryRejectReason {

    /** 关键词空白：去首尾空白并折叠内部空白后无有效字符（含全角空格），不入历史。 */
    BLANK_KEYWORD,

    /** 短词：归一后长度短于 [SearchHistoryLimits.MIN_KEYWORD_LENGTH]（单字词），不入历史。 */
    KEYWORD_TOO_SHORT,

    /** 上限配置非法：容量上限 ≤ 0，无法承载任何条目，本次记录与既有快照一并拒绝。 */
    ILLEGAL_LIMIT,

    /** 超长：原始串字符数超过 [SearchHistoryLimits.MAX_KEYWORD_LENGTH]，不静默截断。 */
    KEYWORD_OVERFLOW,
}

/**
 * 状态原因码：与 sealed 分支一一对应，不靠匹配字符串猜状态。
 */
enum class SearchHistoryReasonCode {

    /** 空历史：初始态 / 清空后，无条目。 */
    EMPTY,

    /** 已记录：历史有条目，本次记录未触发容量淘汰。 */
    RECORDED,

    /** 已截断：本次记录触发上限淘汰，状态携带被淘汰关键词清单。 */
    TRUNCATED,

    /** 拒绝：本次记录被显式拒绝，带细分原因与被拒词面。 */
    REJECTED,
}

/**
 * 搜索历史状态（sealed 四态；调用方按原因码 / 按分支穷尽，禁 `null` 兜底、禁静默降级）。
 *
 * 条目顺序约定：最近使用在前，尾位最旧；淘汰从尾位起算。
 */
sealed interface SearchHistoryState {

    /** 当前存活词条；空历史恒为空表，拒绝态回读拒绝前快照。 */
    val entries: List<String>

    /** 状态原因码；与本分支一一对应。 */
    val reasonCode: SearchHistoryReasonCode

    /** 空历史：初始态 / 全量清空后，无条目。 */
    data object Empty : SearchHistoryState {
        override val entries: List<String> = emptyList()
        override val reasonCode: SearchHistoryReasonCode = SearchHistoryReasonCode.EMPTY
    }

    /**
     * 已记录：历史有条目，本次记录未触发上限淘汰（含重复项前移置顶，条目数不变）。
     *
     * @property entries 置顶后的历史词条；顺序为最近在前
     */
    data class Recorded(
        override val entries: List<String>,
    ) : SearchHistoryState {
        override val reasonCode: SearchHistoryReasonCode = SearchHistoryReasonCode.RECORDED
    }

    /**
     * 已截断：本次记录使历史超出 [SearchHistoryLimits.DEFAULT_MAX_ENTRIES]，尾位条目被淘汰。
     *
     * @property entries 淘汰后的存活词条，顺序口径同 [Recorded]
     * @property evictedKeys 本次被淘汰的关键词（归一后）；按淘汰先后排列，不静默丢条目
     */
    data class Truncated(
        override val entries: List<String>,
        val evictedKeys: List<String>,
    ) : SearchHistoryState {
        override val reasonCode: SearchHistoryReasonCode = SearchHistoryReasonCode.TRUNCATED
    }

    /**
     * 拒绝：本次记录被显式拒绝；保留拒绝前的历史快照 [previous]，调用方回读旧历史继续展示，
     * 拒绝态不参与后续迁移的新状态计算（回读快照口径）。
     *
     * @property rejectedKeyword 被拒词面（原样留痕，未归一）
     * @property reason 细分拒绝原因
     * @property reasonMessage 可展示的拒绝说明，带上限数值或坏数据口径
     * @property previous 拒绝前的历史态；初始空历史上的拒绝为 [Empty]
     */
    data class Rejected(
        val rejectedKeyword: String,
        val reason: SearchHistoryRejectReason,
        val reasonMessage: String,
        val previous: SearchHistoryState,
    ) : SearchHistoryState {
        override val entries: List<String> = previous.entries
        override val reasonCode: SearchHistoryReasonCode = SearchHistoryReasonCode.REJECTED
    }
}
