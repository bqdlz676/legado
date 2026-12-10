package io.legado.app.ui.main

/**
 * WB68 · 书架搜索历史与建议状态机（ui/main 层纯 JVM 状态定义）。
 *
 * 职责边界：本文件只持有书架搜索框的历史条目快照、sealed 状态 / 事件分支与集中阈值；
 * 归并、淘汰、排序等迁移规则见 [ShelfSearchHistoryMachine]。本件不碰时钟、存储、网络与
 * 视图类型：时间戳只从入参携带，可在普通 JVM 单测内逐分支推演。
 *
 * 〔分域 W22〕既有 `ui/main/search/SearchHistory.kt` 服务搜索页下拉浮层（纯 `List<String>`
 * 置顶去重截断，无时间戳 / 命中次数 / 淘汰留痕）；`ui/dict/LookupHistoryState.kt` 服务词典
 * 查词导航环形栈（上一词 / 下一词游标）。本件面向书架搜索历史：条目带关键词、最后命中时刻
 * 与累计命中次数，重复归并累加、超上限按「旧且少命中」淘汰并回报被淘汰键，三套口径不互通。
 *
 * 纯 Kotlin：不 import android.* / androidx.* / io.legado.app.ui.*，同包类型直接引用。
 */

/**
 * 书架搜索历史条目：一条用户搜过的关键词及其使用痕迹。
 *
 * @property keyword 归一后的关键词（首尾空白裁去、内部连续空白压成单空格）；同词归并后栈内不重复占位
 * @property timestamp 最后一次命中的时刻（毫秒时间戳，由入参携带，本件不读系统时钟）
 * @property hitCount 累计命中次数；重复关键词再次记录时在旧值上累加，不另起新条目
 */
data class ShelfSearchHistoryEntry(
    val keyword: String,
    val timestamp: Long,
    val hitCount: Int,
)

/**
 * 历史记录拒绝原因码：与 [ShelfSearchHistoryState.Rejected] 分支一一对应，供上层按码分支提示。
 */
enum class ShelfSearchHistoryRejectReason {

    /** 关键词空白：去首尾空白并折叠内部空白后无有效字符，不入历史。 */
    BLANK_KEYWORD,

    /** 时间戳负值：时刻早于零点，视为坏数据，不写入历史。 */
    NEGATIVE_TIMESTAMP,

    /** 上限配置非法：容量上限 ≤ 0，无法承载任何条目，本次记录与既有快照一并拒绝。 */
    ILLEGAL_LIMIT,
}

/**
 * 状态原因码：与 sealed 分支一一对应，不靠匹配字符串猜状态。
 */
enum class ShelfSearchHistoryReasonCode {

    /** 空历史：初始态 / 清空后，无条目。 */
    EMPTY,

    /** 已记录：历史有条目，本次记录未触发淘汰。 */
    RECORDED,

    /** 已截断：本次记录触发上限淘汰，状态携带被淘汰关键词清单。 */
    TRUNCATED,

    /** 拒绝：本次记录被显式拒绝，带细分原因与被拒词面。 */
    REJECTED,
}

/**
 * 书架搜索历史集中阈值：魔法数只在此处出现一次，改口径只改本对象，调用方与测试都回源这里。
 */
object ShelfSearchHistoryLimits {

    /**
     * 历史条目容量上限；达到上限后再记录，按「旧且少命中」淘汰最不活跃条目，不静默截断中间段。
     *
     * 兜底取值（W21：规格切片-10 书架页、切片-13 搜索页均未给历史条数，无规格行号可锚）：
     * 取 20 条，与 core 侧搜索历史内核同档兜底——`core/src/main/java/io/legado/app/core/search/
     * SearchHistoryPlanner.kt:36` `DEFAULT_MAX_ENTRIES = 20`；待规格件确认后回源改本常量一处。
     */
    const val MAX_ENTRIES: Int = 20
}

/**
 * 书架搜索历史状态（sealed 四态；调用方按原因码 / 按分支穷尽，禁 `null` 兜底、禁静默降级）。
 */
sealed interface ShelfSearchHistoryState {

    /** 当前存活条目；空历史恒为空表，拒绝态回读拒绝前快照。 */
    val entries: List<ShelfSearchHistoryEntry>

    /** 状态原因码；与本分支一一对应。 */
    val reasonCode: ShelfSearchHistoryReasonCode

    /** 空历史：初始态 / 全量清空后，无条目。 */
    data object Empty : ShelfSearchHistoryState {
        override val entries: List<ShelfSearchHistoryEntry> = emptyList()
        override val reasonCode: ShelfSearchHistoryReasonCode = ShelfSearchHistoryReasonCode.EMPTY
    }

    /**
     * 已记录：历史有条目，本次记录未触发上限淘汰。
     *
     * @property entries 按时间倒序、同时间按关键词字典序稳定排列
     */
    data class Recorded(
        override val entries: List<ShelfSearchHistoryEntry>,
    ) : ShelfSearchHistoryState {
        override val reasonCode: ShelfSearchHistoryReasonCode = ShelfSearchHistoryReasonCode.RECORDED
    }

    /**
     * 已截断：本次记录使历史超出 [ShelfSearchHistoryLimits.MAX_ENTRIES]，部分条目被淘汰。
     *
     * @property entries 淘汰后的存活条目，排序口径同 [Recorded]
     * @property evictedKeys 本次被淘汰的关键词（归一后）；按淘汰优先级排列，不静默丢条目
     */
    data class Truncated(
        override val entries: List<ShelfSearchHistoryEntry>,
        val evictedKeys: List<String>,
    ) : ShelfSearchHistoryState {
        override val reasonCode: ShelfSearchHistoryReasonCode = ShelfSearchHistoryReasonCode.TRUNCATED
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
        val reason: ShelfSearchHistoryRejectReason,
        val reasonMessage: String,
        val previous: ShelfSearchHistoryState,
    ) : ShelfSearchHistoryState {
        override val entries: List<ShelfSearchHistoryEntry> = previous.entries
        override val reasonCode: ShelfSearchHistoryReasonCode = ShelfSearchHistoryReasonCode.REJECTED
    }
}

/**
 * 书架搜索历史事件（sealed 两类：记录一条搜索、全量清空）。
 */
sealed interface ShelfSearchHistoryEvent {

    /**
     * 记录一次搜索：关键词归一、空白 / 负时刻 / 上限合法性校验、重复归并累加与超上限淘汰
     * 均在状态机内裁决，事件只携原始文本与使用痕迹。
     *
     * @property keyword 用户搜索词；归一与空值判定在状态机内完成
     * @property timestamp 本次命中时刻（毫秒）；由接入层传入，状态机不读系统时钟
     * @property hitCount 本次新增命中次数；默认 1，重复关键词时在旧条目命中次数上累加
     */
    data class Record(
        val keyword: String,
        val timestamp: Long,
        val hitCount: Int = 1,
    ) : ShelfSearchHistoryEvent

    /** 全量清空：清空条目，回到 [ShelfSearchHistoryState.Empty]；重复清空幂等。 */
    data object Clear : ShelfSearchHistoryEvent
}
