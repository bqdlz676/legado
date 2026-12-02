package io.legado.app.ui.rss

/**
 * 订阅流刷新链路的 sealed 状态、事件、条目快照与原因码定义（纯 Kotlin，不碰平台 / 视图类型）。
 *
 * 为什么存在：订阅流在「首屏加载 → 下拉刷新 → 成功 / 无新增 / 离线 / 鉴权失败 / 失败」之间
 * 有多条出口。若用一个布尔 loading 加可空 error 串，边界会藏进可空字段；本件把每个出口钉成
 * sealed 分支，已载条目快照、本轮新增条数与上次成功时刻随状态携带，消费方按态穷尽分支，
 * 不许读成 `null` 兜底，也不许静默降级或清空已载列表。
 *
 * 〔分工〕本件只定义状态、事件与阈值；状态迁移规则见 [FeedRefreshReducer]。
 */

/**
 * 订阅流条目快照：一条 RSS 文章的展示所需字段。只携纯数据字段，不挂视图对象、数据库实体或源引用。
 *
 * @property id 条目稳定标识（源链接或原始标识的归一形式），供去重与列表 diff 使用
 * @property title 条目标题；列表行展示所需，本件不做排版
 */
data class FeedEntry(
    val id: String,
    val title: String,
)

/**
 * 状态原因码：与 sealed 分支一一对应，供上层按码分支提示，不靠匹配字符串猜状态。
 */
enum class FeedReasonCode {
    /** 空闲：初始态，无在途请求、无已载条目。 */
    IDLE,

    /** 首屏加载：页面首次进入，正在拉取首批条目，尚无已载列表。 */
    FIRST_LOADING,

    /** 刷新中：下拉刷新在途，已载列表保留在状态里。 */
    REFRESHING,

    /** 成功：回包落地，携带本轮新增条数与截断标记。 */
    SUCCESS,

    /** 无新增：回包落地但零新增，已载列表原样保留。 */
    NO_NEW,

    /** 离线：网络 / 订阅源不可用，保留已载列表与上次成功时刻。 */
    OFFLINE,

    /** 鉴权失败：回包为 401 / 403 一类鉴权拒绝，与网络失败分流。 */
    AUTH_FAILED,

    /** 失败：拉取过程异常，带细分失败码与原因说明。 */
    FAILED,

    /** 空订阅源：订阅源条数为零，显式拒绝发起拉取，不发请求。 */
    NO_SOURCES,
}

/**
 * 失败细分码：拉取过程中的可归类出口；未归类落 [OTHER] 并在原因说明里交代细节。
 */
enum class FeedFailureCode {
    /** 网络不可达 / 连接被拒等链路层失败。 */
    NETWORK,

    /** 拉取响应超过 [FeedRefreshLimits.REQUEST_TIMEOUT_MILLIS] 仍未回包。 */
    TIMEOUT,

    /** 回包内容不可解析（规则失配、结构损坏等）。 */
    PARSE,

    /** 订阅源执行抛错或返回不可用。 */
    SOURCE_ERROR,

    /** 其余未归类失败。 */
    OTHER,
}

/**
 * 订阅流刷新链路集中阈值：魔法数只在此处出现一次，改口径只改本对象，调用方与测试都回源这里。
 */
object FeedRefreshLimits {

    /**
     * 已载条目展示段上限；超出保留前段并置 `capped=true`，不静默丢条目。
     * 兜底口径：规格切片无 RSS 列表条数上限（`docs/落文-规格切片/` 无对应件）；取值对齐仓内
     * 单屏列表常见保留量级，待规格件确认后回源改一处。
     */
    const val MAX_FEED_ITEMS: Int = 50

    /**
     * 单次拉取超时阈值（毫秒）；状态机本身不持时钟，此值是失败码 [FeedFailureCode.TIMEOUT]
     * 的归类口径与接线期超时取值回源。兜底口径：对齐既有先例
     * `app/src/main/java/io/legado/app/help/artifact/policy/ArtifactLoadStrategy.kt:53`
     * `LOAD_TIMEOUT_MS = 5_000L`；规格切片无 RSS 拉取超时件。
     */
    const val REQUEST_TIMEOUT_MILLIS: Long = 5_000L
}

/**
 * 订阅流刷新链路状态（sealed 九态；调用方按原因码 / 按分支穷尽，禁 `null` 兜底、禁静默降级）。
 */
sealed interface FeedRefreshState {

    /** 当前已载条目快照；无已载条目的分支恒为空列表。 */
    val entries: List<FeedEntry>

    /** 本轮新增条数；非成功态恒为 0。 */
    val newCount: Int

    /** 上次成功时刻（epoch 毫秒）；从未成功为 `null`，由状态分支显式携带，不用可空字段兜底。 */
    val lastSuccessAt: Long?

    /** 状态原因码；与本分支一一对应。 */
    val reasonCode: FeedReasonCode

    /** 空闲：初始态，无请求、无已载条目。 */
    data object Idle : FeedRefreshState {
        override val entries: List<FeedEntry> = emptyList()
        override val newCount: Int = 0
        override val lastSuccessAt: Long? = null
        override val reasonCode: FeedReasonCode = FeedReasonCode.IDLE
    }

    /**
     * 首屏加载：页面首次进入，在途拉取首批条目；尚无已载列表。
     *
     * @property requestSeq 本轮请求序号；回包序号不匹配即判旧结果迟到丢弃，不覆盖新结果
     */
    data class FirstScreenLoading(
        val requestSeq: Long,
    ) : FeedRefreshState {
        override val entries: List<FeedEntry> = emptyList()
        override val newCount: Int = 0
        override val lastSuccessAt: Long? = null
        override val reasonCode: FeedReasonCode = FeedReasonCode.FIRST_LOADING
    }

    /**
     * 刷新中：下拉刷新在途，已载列表保留在状态里，回包落地前不清空、不替换。
     *
     * @property requestSeq 本轮请求序号，供迟到回包判旧丢弃
     * @property entries 刷新前已载条目快照；离线 / 失败回包时原样保留
     * @property lastSuccessAt 进入刷新前的上次成功时刻（epoch 毫秒）；从未成功为 `null`
     */
    data class Refreshing(
        val requestSeq: Long,
        override val entries: List<FeedEntry>,
        override val lastSuccessAt: Long?,
    ) : FeedRefreshState {
        override val newCount: Int = 0
        override val reasonCode: FeedReasonCode = FeedReasonCode.REFRESHING
    }

    /**
     * 成功：回包落地且有新增。
     *
     * @property entries 落地后的已载条目展示段；超 [FeedRefreshLimits.MAX_FEED_ITEMS] 时为截断后的前段
     * @property newCount 本轮新增条数（由调用方按既有列表去重后给出）
     * @property capped `true` 表示回包条目超展示上限，截断已显式标记，不静默丢条目
     * @property lastSuccessAt 本次成功时刻（epoch 毫秒），离线 / 失败态据此保留
     */
    data class Success(
        override val entries: List<FeedEntry>,
        override val newCount: Int,
        val capped: Boolean,
        override val lastSuccessAt: Long?,
    ) : FeedRefreshState {
        override val reasonCode: FeedReasonCode = FeedReasonCode.SUCCESS
    }

    /**
     * 无新增：回包落地但零新增，已载列表原样保留，不伪装成成功命中。
     *
     * @property entries 刷新前已载条目快照，原样保留
     * @property lastSuccessAt 上一次成功时刻（epoch 毫秒），本次未刷新成功不覆盖它
     */
    data class NoNew(
        override val entries: List<FeedEntry>,
        override val lastSuccessAt: Long?,
    ) : FeedRefreshState {
        override val newCount: Int = 0
        override val reasonCode: FeedReasonCode = FeedReasonCode.NO_NEW
    }

    /**
     * 离线：网络 / 订阅源不可用。保留已载列表与上次成功时刻，不静默转空态，也不用缓存兜底伪装成成功。
     *
     * @property entries 离线前已载条目快照，原样保留
     * @property lastSuccessAt 上一次成功时刻（epoch 毫秒）；从未成功为 `null`
     * @property reason 离线原因说明，供上层提示重试
     */
    data class Offline(
        override val entries: List<FeedEntry>,
        override val lastSuccessAt: Long?,
        val reason: String,
    ) : FeedRefreshState {
        override val newCount: Int = 0
        override val reasonCode: FeedReasonCode = FeedReasonCode.OFFLINE
    }

    /**
     * 鉴权失败：回包为 401 / 403 一类鉴权拒绝，与网络失败分流；已载列表保留。
     *
     * @property entries 失败前已载条目快照，原样保留
     * @property lastSuccessAt 上一次成功时刻（epoch 毫秒）；从未成功为 `null`
     * @property reason 鉴权失败原因说明（如要求重新登录 / 授权）
     */
    data class AuthFailed(
        override val entries: List<FeedEntry>,
        override val lastSuccessAt: Long?,
        val reason: String,
    ) : FeedRefreshState {
        override val newCount: Int = 0
        override val reasonCode: FeedReasonCode = FeedReasonCode.AUTH_FAILED
    }

    /**
     * 失败：拉取过程异常；细分失败码与原因说明随态携带，不把异常上抛给状态机调用方。
     *
     * @property failureCode 细分失败类别
     * @property reason 可展示的失败说明
     * @property entries 失败前已载条目快照，原样保留
     * @property lastSuccessAt 上一次成功时刻（epoch 毫秒）；从未成功为 `null`
     */
    data class Failed(
        val failureCode: FeedFailureCode,
        val reason: String,
        override val entries: List<FeedEntry>,
        override val lastSuccessAt: Long?,
    ) : FeedRefreshState {
        override val newCount: Int = 0
        override val reasonCode: FeedReasonCode = FeedReasonCode.FAILED
    }

    /**
     * 空订阅源：订阅源条数为零，显式拒绝发起拉取；不进入在途态，也不发请求。
     *
     * @property reason 空源原因说明（如尚未订阅任何源）
     */
    data class NoSources(
        val reason: String,
    ) : FeedRefreshState {
        override val entries: List<FeedEntry> = emptyList()
        override val newCount: Int = 0
        override val lastSuccessAt: Long? = null
        override val reasonCode: FeedReasonCode = FeedReasonCode.NO_SOURCES
    }
}

/**
 * 订阅流刷新链路事件（sealed 七类：首屏加载、下拉刷新、成功回包、失败回包、鉴权失败、离线探测、复位）。
 */
sealed interface FeedRefreshEvent {

    /**
     * 首屏加载：页面首次进入请求首批条目。
     *
     * @property requestSeq 本轮请求序号，由调用方单调递增，供迟到回包判旧丢弃
     * @property sourceCount 可用订阅源条数；为 0 落 [FeedRefreshState.NoSources]，不发请求
     */
    data class StartFirstScreen(
        val requestSeq: Long,
        val sourceCount: Int,
    ) : FeedRefreshEvent

    /**
     * 下拉刷新：用户手动刷新已有列表；在途重复触发按幂等保留当前态。
     *
     * @property requestSeq 本轮请求序号，供迟到回包判旧丢弃
     */
    data class StartPullRefresh(
        val requestSeq: Long,
    ) : FeedRefreshEvent

    /**
     * 成功回包：序号与在途序号比对，不符即旧结果迟到丢弃。
     *
     * @property requestSeq 回包对应的请求序号
     * @property entries 订阅源返回的条目；空列表按零新增处理，不落成功命中
     * @property newCount 相对既有列表的新增条数（调用方去重后给出）
     * @property succeededAt 本次成功时刻（epoch 毫秒），落地为新的上次成功时刻
     */
    data class EntriesReady(
        val requestSeq: Long,
        val entries: List<FeedEntry>,
        val newCount: Int,
        val succeededAt: Long,
    ) : FeedRefreshEvent

    /** 拉取失败回包：序号比对不匹配时按旧结果丢弃，不覆盖新结果。 */
    data class FetchFailed(
        val requestSeq: Long,
        val failureCode: FeedFailureCode,
        val reason: String,
    ) : FeedRefreshEvent

    /** 鉴权失败回包：与 [FetchFailed] 分流；序号不匹配时按旧结果丢弃。 */
    data class AuthFailed(
        val requestSeq: Long,
        val reason: String,
    ) : FeedRefreshEvent

    /** 离线探测：网络 / 源不可用；不清空已载列表，只置离线态并保留上次成功时刻。 */
    data class Offline(
        val reason: String,
    ) : FeedRefreshEvent

    /** 复位：回到空闲态，清空已载条目、在途标记与成功时刻。 */
    data object Reset : FeedRefreshEvent
}
