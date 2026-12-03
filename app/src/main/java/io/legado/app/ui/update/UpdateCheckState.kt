package io.legado.app.ui.update

/**
 * 应用更新检查间隔与跳过版本判定的段模型、sealed 状态、裁决去向与集中阈值
 * （纯 Kotlin，不碰平台、视图类型、SharedPreferences 与网络）。
 *
 * 为什么存在：更新检查发起前需要回答「现在该不该提示更新」——距上次检查是否还在节流间隔内、
 * 候选版本是否已被用户忽略、是否强制更新不可忽略、连续失败是否已进退避窗口或触及失败上限。
 * 若用可空时间戳加布尔标志承载，首查缺失、负间隔、空白版本串、强制与忽略冲突、时钟回拨、
 * 连续失败超限这些边界会藏进默认值兜底；本件把每个出口钉成 sealed 分支，消费方按态穷尽，
 * 不读成 `null` 兜底，也不静默降级。
 *
 * 〔分工〕本件只定义模型、状态、去向码与阈值；节流 / 忽略 / 退避 / 上限的裁决规则见
 * [UpdateCheckPlanner]。版本大小比较不在本域：候选是否高于本机由外部比较层给出布尔结果，
 * 本件假定传入时候选已确认可升级，不重复做版本串比较；远端发布清单筛选归
 * `help/update/AppUpdateSelector`，关于页弹窗与下载归 `ui/about`。
 *
 * 〔口径约定〕
 * - 时间一律 epoch 毫秒 `Long`；[UpdateCheckLimits.NEVER_CHECKED_AT] 表示尚无检查 / 失败记录。
 * - 忽略集按去空白后的版本串精确匹配；匹配大小写敏感，规范化由上层比较层负责。
 * - 本件不读时钟：当前毫秒由调用方注入，纯函数同输入两次调用逐字段一致。
 */

/**
 * 可提示更新时的触发原因：只描述「为什么提示」，不携下载句柄与弹窗配置。
 */
enum class UpdatePromptReason {
    /** 强制更新：忽略集与节流间隔均不压制，上层必须承接升级去向。 */
    FORCED_UPDATE,

    /** 普通可升级：候选版本已通过间隔、忽略、退避与失败上限四道闸。 */
    NEW_VERSION_AVAILABLE,
}

/**
 * 不提示更新时的跳过原因：只描述「为什么压下」，供上层留痕与埋点，不靠匹配字符串猜原因。
 */
enum class UpdateSkipReason {
    /** 距上次检查仍在节流间隔内，本轮不重复发起检查。 */
    RECENTLY_CHECKED,

    /** 候选版本在用户忽略集中，本轮不再提示。 */
    IGNORED_VERSION,

    /** 上次检查失败后仍在退避窗口内，按退避次序延后重试。 */
    BACKOFF_ACTIVE,

    /** 连续失败次数已达失败上限，本轮不再自动检查，留待人工或重置后恢复。 */
    FAILURE_CAPPED,
}

/**
 * 输入校验拒绝原因码：与 [UpdateCheckState.Rejected] 分支一一对应，供上层按码分支修正输入。
 */
enum class UpdateCheckRejectReason {
    /** 节流间隔为负：间隔必须 ≥ 0；0 表示不节流。 */
    INVALID_INTERVAL,

    /** 候选版本号去空白后为空：无版本可裁决，整批拒绝。 */
    BLANK_VERSION,

    /** 时钟回拨：当前毫秒早于上次检查毫秒，时间轴被反转，不进入任何裁决态。 */
    CLOCK_ROLLBACK,

    /** 连续失败次数为负：失败计数从 0 起算，负值属输入错误。 */
    INVALID_FAILURE_COUNT,

    /** 失败上限为负：上限必须 ≥ 0；0 表示不计失败上限。 */
    INVALID_FAILURE_CAP,

    /** 退避窗口为负：退避窗口必须 ≥ 0；0 表示失败后不等待。 */
    INVALID_BACKOFF_WINDOW,
}

/**
 * 更新检查裁决状态机全部出口；消费方按态穷尽分支，禁止把拒绝读成 `null` 或静默兜底。
 */
sealed interface UpdateCheckState {

    /**
     * 可提示更新：通过全部闸门，携带候选版本串与触发原因。
     *
     * @property versionName 候选版本串（原样回带，未做规范化）
     * @property reason 触发原因（强制 / 普通可升级）
     */
    data class PromptUpdate(
        val versionName: String,
        val reason: UpdatePromptReason,
    ) : UpdateCheckState

    /**
     * 压下不提示：本轮不发起检查或不弹更新提示，携带跳过原因供留痕。
     *
     * @property reason 跳过原因（节流 / 已忽略 / 退避中 / 失败上限）
     */
    data class SkipSilently(
        val reason: UpdateSkipReason,
    ) : UpdateCheckState

    /**
     * 拒绝：输入校验未过，不进入任何裁决态；携带原因码与人读说明以便上层修正后重试。
     *
     * @property reason 机器判定的拒绝原因码
     * @property message 人读说明，写清命中哪一项与合法口径
     */
    data class Rejected(
        val reason: UpdateCheckRejectReason,
        val message: String,
    ) : UpdateCheckState
}

/**
 * 检查间隔 / 退避 / 失败上限集中阈值：默认值只在此处出现一次，改口径只改本对象，
 * 不在裁决器与调用方散落魔法数。
 */
object UpdateCheckLimits {

    /**
     * 尚无检查或失败记录的时间戳哨兵值；与合法 epoch 毫秒区分开，避免用 `null` 承载缺失态。
     */
    const val NEVER_CHECKED_AT: Long = -1L

    /**
     * 兜底默认节流间隔（毫秒）：距上次检查不足该间隔不重复自动检查。
     *
     * 兜底口径：仓库既有设置项与规格切片均无「App 自动检查更新间隔」条目；取 24 小时——
     * 自动更新检查属低频后台动作，日内重复检查无收益，24h 与日级维护节奏对齐。规格补条目
     * 后回填此处并改单测夹具。
     */
    val DEFAULT_INTERVAL_MS: Long = 86_400_000L

    /**
     * 兜底默认退避窗口（毫秒）：上次失败后不足该窗口不重试。
     *
     * 兜底口径：既有退避内核 `core/schedule/RetryBackoff` 只算下一次延迟，未规定更新检查域
     * 的首退窗口；取 30 分钟——失败多为网络抖动，短窗口避免卡死更新提示，长窗口避免抖动期
     * 内连刷请求。规格补条目后回填此处。
     */
    val DEFAULT_BACKOFF_MS: Long = 1_800_000L

    /**
     * 兜底默认连续失败上限：达到该次数不再自动检查。
     *
     * 兜底口径：无既有条目；取 3——容忍偶发抖动，连续三次失败即判定链路存在持续问题，
     * 交人工介入。规格补条目后回填此处。
     */
    const val DEFAULT_FAILURE_CAP: Int = 3
}
