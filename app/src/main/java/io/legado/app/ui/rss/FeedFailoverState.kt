package io.legado.app.ui.rss

/**
 * RSS 订阅源刷新失败重试与备用地址切换状态机的地址模型、sealed 状态、事件与集中阈值定义
 * （纯 Kotlin，不碰平台 / 视图类型）。
 *
 * 为什么存在：订阅源在网络抖动、单地址失效时需要「本地址退避重试 → 重试耗尽切备用地址 →
 * 全部地址失败进终态」的固定出口。若把重试次数、退避间隔、当前地址下标藏进 ViewModel 的
 * 可空字段，空地址集、非正上限、空间隔档这些脏配置会静默降级成默认重试；本件把每个出口钉成
 * sealed 分支，消费方按态穷尽，禁 `null` 兜底、禁静默降级、禁空白态。
 *
 * 〔分工〕本件只定义地址模型、状态、事件与集中阈值；失败累计、退避递增、切备用与终态规则见
 * [FeedFailoverMachine]。刷新编排（在途序号、首屏 / 下拉分路、条目保留）归 [FeedRefreshReducer]，
 * 本件只管「单地址失败后的重试与地址间故障切换」，不发起请求、不回包、不翻已读。
 */

/**
 * 故障切换链路集中阈值：魔法数只在此处出现一次，改口径只改本对象，调用方与测试都回源这里。
 */
object FeedFailoverLimits {

    /**
     * 同一地址连续失败后的重试上限：在切到下一个地址前，本地址允许进入待重试的失败次数。
     *
     * 〔W21 兜底〕规格切片 `docs/落文-规格切片/` 与 `docs/落文-原文-*.md` 全目录检索无 RSS
     * 刷新重试次数条目；仓内亦无 RSS 重试次数常量先例（既有 `Retry` 均为代理鉴权、动态库安装、
     * 章节缓存等他域口径）。兜底取 2：首试失败后再重试 2 次仍失败才切备用，属保守量级；
     * 待规格件确认后回源改一处。
     */
    const val DEFAULT_MAX_RETRIES_PER_ADDRESS: Int = 2

    /**
     * 退避间隔档（毫秒）：按本地址失败次序依次取档，档尾重复末档；状态机本身不持时钟，
     * 此值是待重试态下次间隔的取值回源。
     *
     * 〔W21 兜底〕规格切片无 RSS 退避间隔条目；仓内无退避档先例，仅
     * `app/src/main/java/io/legado/app/help/artifact/policy/ArtifactLoadStrategy.kt:53`
     * `LOAD_TIMEOUT_MS = 5_000L` 为拉取超时口径，与退避间隔不同义。兜底取 1s → 3s → 8s
     * 递增三档：首档快速恢复瞬时抖动，末档拉长避开持续故障；档尾之后重复 8s，不无限拉长。
     */
    val DEFAULT_BACKOFF_INTERVALS_MS: List<Long> = listOf(1_000L, 3_000L, 8_000L)

    /**
     * 全局失败尝试总上限：跨地址累计失败次数达到此值即进全部失败终态，防止地址间无限轮换。
     *
     * 〔W21 兜底〕规格切片无全局尝试上限条目；兜底按「3 地址 × 每地址 3 次尝试（首试 + 2 重试）」
     * 的保守乘积取 9，覆盖常见主备双地址仍有余量；待规格件确认后回源改一处。
     */
    const val DEFAULT_MAX_FAILURE_ATTEMPTS: Int = 9
}

/**
 * 故障切换地址模型：地址集内的一个候选地址，只携纯数据字段，不挂视图对象、数据库实体或源引用。
 *
 * @property index 地址序号（地址集内位置，0 起；同集内稳定，切换次序按此下标前进，不依赖 hash 序）
 * @property isPrimary `true` 表示主源；地址集首项为主源，其余项为备用地址
 * @property reference 地址标识（源 URL 或归一标识）；原因文本与测试断言用，本件不做解析
 */
data class FeedAddress(
    val index: Int,
    val isPrimary: Boolean,
    val reference: String,
)

/** 拒绝细分码：与 [FeedFailoverState.Rejected] 一一对应，供上层按码分支提示，不靠匹配字符串猜状态。 */
enum class FeedFailoverRejectReason {

    /** 地址集为空：无任何候选地址可切换；整批拒绝，不发请求、不造占位地址。 */
    EMPTY_ADDRESSES,

    /** 重试上限非正：同一地址重试次数上限 ≤ 0 时切不出待重试节奏；整批拒绝，不静默夹取为默认值。 */
    NON_POSITIVE_RETRY_LIMIT,

    /** 退避间隔档为空：没有任何一档间隔可取下一次退避时间；整批拒绝，不回退到零间隔立即重试。 */
    EMPTY_BACKOFF_TIERS,
}

/**
 * 故障切换链路状态（sealed 四态；调用方按分支穷尽，禁 `null` 兜底、禁静默降级）。
 */
sealed interface FeedFailoverState {

    /**
     * 待重试：当前地址本轮尚未耗尽重试额度，等待按退避档间隔后重试。
     *
     * @property addressIndex 当前地址序号（对应 [FeedAddress.index]）
     * @property isPrimary 当前地址是否主源
     * @property reference 当前地址标识（原值保留备查）
     * @property failedAttempts 本地址已试次数（含本次失败；成功后归零，切备用后在新地址从零起计）
     * @property nextIntervalMs 下次重试间隔（毫秒）；取当前失败次序对应的退避档，档尾重复末档
     * @property totalFailures 跨地址累计失败次数（历史台账，成功不清零）
     * @property failureReason 触发进入待重试的失败说明（原值保留；无说明为 `null`，不静默吞掉）
     */
    data class WaitingRetry(
        val addressIndex: Int,
        val isPrimary: Boolean,
        val reference: String,
        val failedAttempts: Int,
        val nextIntervalMs: Long,
        val totalFailures: Int,
        val failureReason: String? = null,
    ) : FeedFailoverState

    /**
     * 已切备用：当前地址重试额度耗尽，刚切到下一个备用地址；新地址次数归零，等待首次结果。
     *
     * @property backupIndex 切到的备用地址序号（对应 [FeedAddress.index]）
     * @property isPrimary 备用地址是否主源（备用地址恒非主源，字段随模型携带以便穷尽分支）
     * @property reference 备用地址标识（原值保留备查）
     * @property totalFailures 跨地址累计失败次数（含触发本次切换的那次失败）
     * @property failureReason 触发本次切换的失败说明（原值保留；无说明为 `null`，不静默吞掉）
     */
    data class SwitchedBackup(
        val backupIndex: Int,
        val isPrimary: Boolean,
        val reference: String,
        val totalFailures: Int,
        val failureReason: String? = null,
    ) : FeedFailoverState

    /**
     * 全部失败：地址集耗尽或全局尝试上限触顶的终态；后续失败 / 成功事件原样吸收，不再迁移。
     *
     * @property reason 终态细分说明（地址集耗尽 / 全局尝试上限触顶）
     * @property reasonText 可展示的失败原因说明（中文短句，可直接展示给上层核对）
     * @property exhaustedAddressCount 已遍历地址数（地址集耗尽时为地址集总长；触顶时为当前已试地址数）
     * @property totalFailures 跨地址累计失败次数（终态定格值）
     * @property failureReason 触发终态的末次失败说明（原值保留；无说明为 `null`，不静默吞掉）
     */
    data class AllFailed(
        val reason: String,
        val reasonText: String,
        val exhaustedAddressCount: Int,
        val totalFailures: Int,
        val failureReason: String? = null,
    ) : FeedFailoverState

    /**
     * 拒绝：配置被守卫挡回；不产出地址切换结论。
     *
     * @property reason 拒绝细分码
     * @property reasonText 可展示的拒绝原因说明（中文短句，可直接展示给上层核对）
     */
    data class Rejected(
        val reason: FeedFailoverRejectReason,
        val reasonText: String,
    ) : FeedFailoverState
}

/**
 * 故障切换链路事件（sealed 三类：启动、失败、成功）。
 */
sealed interface FeedFailoverEvent {

    /** 启动首轮：落到地址集首地址的待重试态，次数归零、间隔为零；重复启动在非终态下幂等归零。 */
    data object Start : FeedFailoverEvent

    /**
     * 当前地址刷新失败：累计次数、按退避档取下一间隔；次数达上限后切下一个地址，地址耗尽进终态。
     *
     * @property reason 本次失败的归类说明（可空；非空时原值带入终态 / 待重试原因备查，不静默吞掉）
     */
    data class Failure(
        val reason: String? = null,
    ) : FeedFailoverEvent

    /** 当前地址刷新成功：本地址次数立即归零，间隔回零；跨地址累计失败台账保留。 */
    data object Success : FeedFailoverEvent
}
