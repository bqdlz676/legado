package io.legado.app.ui.dict

/**
 * 词典查词链路的 sealed 状态、事件、候选快照与原因码定义（纯 Kotlin，不碰平台 / 视图类型）。
 *
 * 为什么存在：阅读期点词弹窗的查词链路在「键入 → 取候选 → 命中 / 无结果 / 拒绝」之间
 * 有六条出口（单义、多义、无结果、离线、超长、失败）。若用一个布尔 loading 加可空 error
 * 串州，边界会藏进可空字段；本件把每个出口钉成 sealed 分支，归一词面与候选数量随状态携带，
 * 消费方按态穷尽分支，不许读成 `null` 兜底，也不许静默降级。
 *
 * 〔分工〕本件只定义状态、事件与阈值；状态迁移规则见 [DictLookupReducer]。
 */

/**
 * 查词候选快照：一条词典匹配项。只携展示所需的纯数据字段，不挂富文本、视图对象或词典源引用。
 *
 * @property headword 命中文面（已与查询词同口径归一）
 * @property senseCount 该候选带有的义项条数；供多义待选列表排序展示，本件不做释义排版
 */
data class LookupCandidate(
    val headword: String,
    val senseCount: Int,
)

/**
 * 状态原因码：与 sealed 分支一一对应，供上层按码分支提示，不靠匹配字符串猜状态。
 */
enum class LookupReasonCode {
    /** 空闲：初始态，无在途查询。 */
    IDLE,

    /** 输入中：词面已归一，尚未发起取候选。 */
    TYPING,

    /** 取候选：有在途请求，序号用于丢弃迟到的旧结果。 */
    FETCHING,

    /** 单义命中：唯一候选，直接进入释义展示。 */
    SINGLE_HIT,

    /** 多义待选：候选不少于两条，等待用户选择。 */
    AMBIGUOUS,

    /** 无结果：词面有效但零候选，进空态提示。 */
    NO_RESULT,

    /** 离线：词典源 / 网络不可用，显式拒绝本次取词。 */
    OFFLINE,

    /** 输入超长：词面超 [DictLookupLimits.MAX_QUERY_LENGTH]，显式拒绝，不发请求。 */
    TOO_LONG,

    /** 失败：取候选过程异常，带细分失败码与说明。 */
    FAILED,
}

/**
 * 失败细分码：取候选过程中的可归类出口；未归类落 [OTHER] 并在原因说明里交代细节。
 */
enum class LookupFailureCode {
    /** 词典源执行抛错，或返回结果不可解析。 */
    SOURCE_ERROR,

    /** 取候选响应超时。 */
    TIMEOUT,

    /** 其余未归类失败。 */
    OTHER,
}

/**
 * 查词链路集中阈值：魔法数只在此处出现一次，改口径只改本对象，调用方与测试都回源这里。
 */
object DictLookupLimits {

    /** 查询词归一后允许的最大字符数；超出落 [DictLookupState.TooLong]，不静默截断。 */
    const val MAX_QUERY_LENGTH: Int = 60

    /** 待选候选最多展示条数；超出保留原始总数并置 [DictLookupState.Ambiguous.capped]，不静默丢候选。 */
    const val MAX_CANDIDATES: Int = 10

    /** 翻页触发去抖窗口（ms）：列表到底连发只取首次，窗口内重复触发被抑制（口径同搜索域 D1）。 */
    const val LOAD_MORE_DEBOUNCE_MS: Long = 200L

    /** 热门词条展示上限。 */
    const val HOT_LIMIT: Int = 10
}

/**
 * 查词链路状态（sealed 九态；调用方按原因码 / 按分支穷尽，禁 `null` 兜底、禁静默降级）。
 */
sealed interface DictLookupState {

    /** 归一后的查询词；空闲 / 未带词面的拒绝态为空串。 */
    val query: String

    /** 候选数量；非候选态恒为 0。 */
    val candidateCount: Int

    /** 状态原因码；与本分支一一对应。 */
    val reasonCode: LookupReasonCode

    /** 空闲：初始态，无查询、无在途请求。 */
    data object Idle : DictLookupState {
        override val query: String = ""
        override val candidateCount: Int = 0
        override val reasonCode: LookupReasonCode = LookupReasonCode.IDLE
    }

    /**
     * 输入中：词面已归一，用户仍在键入，尚未提交取候选。
     *
     * @property query 归一后的词面；内部连续空白已压成单个空格
     */
    data class Typing(
        override val query: String,
    ) : DictLookupState {
        override val candidateCount: Int = 0
        override val reasonCode: LookupReasonCode = LookupReasonCode.TYPING
    }

    /**
     * 取候选：已有在途请求。
     *
     * @property query 归一后的词面
     * @property requestSeq 本轮请求序号；回包序号不匹配即判旧结果丢弃，不覆盖新结果
     */
    data class Fetching(
        override val query: String,
        val requestSeq: Long,
    ) : DictLookupState {
        override val candidateCount: Int = 0
        override val reasonCode: LookupReasonCode = LookupReasonCode.FETCHING
    }

    /**
     * 单义命中：唯一候选直接进入释义展示。
     *
     * @property candidate 唯一命中候选；义项明细由渲染层另行装配
     */
    data class SingleHit(
        override val query: String,
        val candidate: LookupCandidate,
    ) : DictLookupState {
        override val candidateCount: Int = 1
        override val reasonCode: LookupReasonCode = LookupReasonCode.SINGLE_HIT
    }

    /**
     * 多义待选：候选不少于两条，等待用户选择。
     *
     * @property candidates 待选候选展示段；超 [DictLookupLimits.MAX_CANDIDATES] 时为截断后的前段
     * @property totalCount 候选原始总数；与 [candidates] 长度不一致时 [capped] 为 `true`
     * @property capped `true` 表示候选总数超展示上限，截断已显式标记，不静默丢候选
     */
    data class Ambiguous(
        override val query: String,
        val candidates: List<LookupCandidate>,
        val totalCount: Int,
        val capped: Boolean,
    ) : DictLookupState {
        override val candidateCount: Int = totalCount
        override val reasonCode: LookupReasonCode = LookupReasonCode.AMBIGUOUS
    }

    /**
     * 无结果：词面有效但零候选，进空态提示，不伪装成命中，也不回退到模糊匹配。
     *
     * @property reason 空态原因说明，供上层提示用户换词
     */
    data class Empty(
        override val query: String,
        val reason: String,
    ) : DictLookupState {
        override val candidateCount: Int = 0
        override val reasonCode: LookupReasonCode = LookupReasonCode.NO_RESULT
    }

    /**
     * 离线：词典源 / 网络不可用。带原因说明交上层提示重试，不静默转空态或缓存兜底。
     *
     * @property reason 离线原因说明
     */
    data class Offline(
        override val query: String,
        val reason: String,
    ) : DictLookupState {
        override val candidateCount: Int = 0
        override val reasonCode: LookupReasonCode = LookupReasonCode.OFFLINE
    }

    /**
     * 输入超长：归一后长度超 [DictLookupLimits.MAX_QUERY_LENGTH]；记录长度，不发取候选请求。
     *
     * @property rawLength 触发拒绝的原始输入长度（字符计）
     * @property reason 超长原因说明，带上限数值
     */
    data class TooLong(
        override val query: String,
        val rawLength: Int,
        val reason: String,
    ) : DictLookupState {
        override val candidateCount: Int = 0
        override val reasonCode: LookupReasonCode = LookupReasonCode.TOO_LONG
    }

    /**
     * 失败：取候选异常。
     *
     * @property failureCode 细分失败类别
     * @property reason 可展示的失败说明；不抛异常上抛给状态机调用方
     */
    data class Failed(
        override val query: String,
        val failureCode: LookupFailureCode,
        val reason: String,
    ) : DictLookupState {
        override val candidateCount: Int = 0
        override val reasonCode: LookupReasonCode = LookupReasonCode.FAILED
    }
}

/**
 * 查词链路事件（首屏六类：键入、提交、候选回包、失败回包、离线探测、复位；
 * 翻页四类：发起、回填、失败、收口）。
 */
sealed interface DictLookupEvent {

    /** 键入：每次输入变更带来原始串；归一比在 reducer 内完成，事件只携原始文本。 */
    data class InputChanged(val raw: String) : DictLookupEvent

    /**
     * 提交取候选：携带本轮序号 [requestSeq]，供迟到回包判旧丢弃。
     *
     * @property raw 用户原始输入，未归一
     * @property requestSeq 本轮请求序号，由调用方单调递增
     */
    data class SubmitQuery(val raw: String, val requestSeq: Long) : DictLookupEvent

    /**
     * 候选回包：序号与在途序号比对，不符即旧结果迟到丢弃。
     *
     * @property requestSeq 回包对应的请求序号
     * @property query 回包携带的词面（供调试比对，迁移以在途状态词面为准）
     * @property candidates 词典源返回的匹配项；空列表落无结果态
     */
    data class CandidatesReady(
        val requestSeq: Long,
        val query: String,
        val candidates: List<LookupCandidate>,
    ) : DictLookupEvent

    /** 取候选失败回包：序号比对不匹配时按旧结果丢弃，不覆盖新结果。 */
    data class FetchFailed(
        val requestSeq: Long,
        val failureCode: LookupFailureCode,
        val reason: String,
    ) : DictLookupEvent

    /** 离线探测：词典源 / 网络不可用，进入离线拒绝态。 */
    data class Offline(val reason: String) : DictLookupEvent

    /** 复位：回到空闲态，清空词面与在途标记。 */
    data object Reset : DictLookupEvent

    /** 翻页：到底触发下一页；归约器二次闸门不满足时原样返回，不翻转状态。 */
    data object LoadMoreStart : DictLookupEvent

    /**
     * 翻页回填：下一页候选到达；仅内容态接收，按词面去重后追加。
     *
     * @property candidates 本页候选快照
     * @property hasMore 远端是否还有下一页；false 即终态收口，不再请求
     */
    data class LoadMoreAppend(
        val candidates: List<LookupCandidate>,
        val hasMore: Boolean,
    ) : DictLookupEvent

    /** 翻页失败：保留现有列表，进入可重试的分页错态。 */
    data class LoadMoreFailure(val message: String) : DictLookupEvent

    /** 翻页收口：按远端标记回空闲可翻页，或终态 [DictLookupPagingState.Ended]。 */
    data class LoadMoreFinish(val hasMore: Boolean) : DictLookupEvent
}

/**
 * 查词链路展示文案集中落点：空态 / 错误态 / 翻页脚注文案只在此处出现一次，
 * 归约器、ViewModel 与 Compose 层回源取文，不留空白页、不散落硬编码。
 */
object DictLookupDefaults {

    /** 无结果空态文案（带查询词占位由调用方拼接）。 */
    const val EMPTY_MESSAGE: String = "没有找到相关词条，换个说法试试"

    /** 取词失败兜底文案。 */
    const val ERROR_MESSAGE: String = "释义获取失败，请稍后重试"

    /** 离线兜底文案。 */
    const val OFFLINE_MESSAGE: String = "当前离线，词典源暂不可用"

    /** 翻页失败脚注兜底文案。 */
    const val LOAD_MORE_ERROR_MESSAGE: String = "加载更多失败"

    /** 翻页在途脚注文案（底部加载更多）。 */
    const val LOAD_MORE_HINT: String = "正在加载更多…"

    /** 无更多结果收口脚注文案。 */
    const val LOAD_MORE_END: String = "没有更多了"

    /** 重试按钮文案。 */
    const val RETRY_LABEL: String = "重试"
}

/**
 * 翻页（加载更多）分页态：与整页查词态正交——整页态管首屏查词，分页态只管列表底部
 * 的下一页请求。四态口径同搜索域 D1：空闲 / 在途 / 失败可重试 / 已收口。
 */
sealed interface DictLookupPagingState {

    /** 空闲：可接受下一次到底触发。 */
    data object Idle : DictLookupPagingState

    /** 下一页在途：并发保护，重复滚动到底不重复请求。 */
    data object LoadingMore : DictLookupPagingState

    /** 上一页失败：保留现有列表，底部脚注给可重试入口。 */
    data class LoadMoreError(val message: String) : DictLookupPagingState

    /** 已收口：远端告知无更多结果，到底不再请求（不许无限转圈）。 */
    data object Ended : DictLookupPagingState
}

/**
 * 热门词条来源档位：三档回落 + 防御空态；UI 据此区分分区标题与点色，回落词不冒充远程热搜。
 */
enum class DictHotSource {
    /** 本机高频搜索词（按 usage 降序）：真实本地搜索日志，离线可用。 */
    USAGE,

    /** 无高频词时回落：最近搜索历史回流到热门行。 */
    HISTORY,

    /** 历史也为空时回落：随包精选典籍词（离线内置，不对外声称实时热搜）。 */
    SEED,

    /** 三档皆空（防御态，正常不可达）：面板回落引导文案，不留白。 */
    EMPTY,
}

/**
 * 一条已解析的热门词条集合。
 *
 * @property keys 已清洗去重截断的词条
 * @property source 来源档位，供 UI 区分标题与点色
 */
data class DictHot(
    val keys: List<String>,
    val source: DictHotSource,
)

/**
 * 翻页触发策略纯函数（纯 JVM，可单测）：去抖窗口判定，不碰协程 / 网络。
 */
object DictPagingPolicy {

    /**
     * 距上一次触发不足 [debounceMs] 视为连发，抑制本次触发。
     * [lastAtMillis] 为 0（从未触发）时不做去抖。
     */
    fun withinDebounce(lastAtMillis: Long, nowMillis: Long, debounceMs: Long): Boolean =
        lastAtMillis > 0 && nowMillis - lastAtMillis < debounceMs
}

/**
 * 查词会话复合快照：整页查词态 + 翻页态 + 热门词条。纯数据，归约产出，Compose 只读。
 *
 * 〔分工〕本件只做会话装配与派生守卫；迁移规则见 [DictLookupReducer]。
 *
 * @property lookup 整页查词九态
 * @property hasMore 远端是否还有下一页；false 后到底不再请求
 * @property paging 加载更多分页态
 * @property hot 热门词条展示段
 * @property hotSource 热门词条来源档位
 */
data class DictLookupSession(
    val lookup: DictLookupState = DictLookupState.Idle,
    val hasMore: Boolean = true,
    val paging: DictLookupPagingState = DictLookupPagingState.Idle,
    val hot: List<String> = emptyList(),
    val hotSource: DictHotSource = DictHotSource.EMPTY,
) {

    /**
     * 是否允许「滚动到底」自动触发下一页：
     * 必须有内容展示（单义 / 多义态）、远端还有更多、且当前没有在途翻页请求。
     * 分页失败态不在此放行——重试只走脚注显式入口（[canRetryLoadMore]），
     * 避免去抖窗口一过被滚动到底隐式重发一页（D1-R3）。
     */
    val canLoadMore: Boolean
        get() = (lookup is DictLookupState.SingleHit || lookup is DictLookupState.Ambiguous) &&
            hasMore &&
            paging !is DictLookupPagingState.LoadingMore &&
            paging !is DictLookupPagingState.LoadMoreError

    /** 是否允许脚注显式重试上一页：仅分页错态可入，与自动到底入口分开（D1-R3）。 */
    val canRetryLoadMore: Boolean
        get() = paging is DictLookupPagingState.LoadMoreError
}
