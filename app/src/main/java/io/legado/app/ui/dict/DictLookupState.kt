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
 * 查词链路事件（sealed 六类：键入、提交、候选回包、失败回包、离线探测、复位）。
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
}
