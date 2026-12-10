package io.legado.app.ui.account

/**
 * 账号登录态与本地数据迁移提示判定的段模型、sealed 状态、原因码与集中阈值
 * （纯 Kotlin，不碰平台、视图类型、SharedPreferences 与网络）。
 *
 * 为什么存在：账号侧需要回答「当前登录态下，本地条目该不该给迁移提示、给哪一档、
 * 迁移中是否再触发、登录失败会不会冲掉本地数据标记」。若用可空登录态加布尔标志承载，
 * 登录态未知、本地空库、迁移进行中、登录失败撞已有数据、令牌为空、条目超上限这些边界
 * 会藏进默认值兜底；本件把每个出口钉成 sealed 分支，消费方按态穷尽，不读成 `null`
 * 兜底，也不静默降级。
 *
 * 〔分工〕本件只定义模型、状态、原因码与阈值；登录态 / 条目数 / 迁移状态 / 已迁移标记
 * 的裁决规则见 [AccountAuthPlanner]。本件不联网、不读本机账号库、不接弹窗与迁移执行；
 * 书源 JS 登录归 `ui/login`，设置项版本迁移归 `core/settings/SettingsMigrationArbiter`，
 * 备份包格式迁移归 `core/backup/BackupRestoreArbiter`，均不裁账号登录迁移提示。
 */

/**
 * 账号登录态：只描述认证结果，不携带会话句柄与用户资料。
 */
enum class AuthLoginState {

    /** 登录态尚未确认：会话未回读、状态未知，不进入任何迁移分支。 */
    UNKNOWN,

    /** 未登录：本地迁移提示不触发。 */
    NOT_LOGGED_IN,

    /** 已登录：令牌有效且本地条目在档，可按数据量进入迁移提示档位裁决。 */
    LOGGED_IN,

    /** 登录失败：已有本地数据标记原样保留，不冲掉、不重置。 */
    LOGIN_FAILED,
}

/**
 * 本地数据迁移所处阶段：只描述进度，不携带迁移批次与远端快照。
 */
enum class MigrationPhase {

    /** 空闲：未开始迁移，可接受新一轮提示裁决。 */
    IDLE,

    /** 进行中：已有一轮迁移在跑，禁止重复触发。 */
    IN_PROGRESS,

    /** 已完成：本地数据已迁完，不再重复提示。 */
    DONE,
}

/**
 * 迁移提示档位：按本地条目量分档，只描述提示轻重，不携迁移动作。
 */
enum class PromptTier {

    /** 少量条目：轻量提示，不打断当前阅读。 */
    SMALL,

    /** 中等条目：常规迁移提示。 */
    MEDIUM,

    /** 大量条目：重量级提示，建议择机迁移。 */
    LARGE,
}

/**
 * 裁决拒绝原因码：与 [AccountAuthDecision.Rejected] 分支一一对应，
 * 供上层按码分支提示，不靠匹配字符串猜原因。
 */
enum class AuthRejectReason {

    /** 登录态未知：会话未回读，不能判定是否可迁移。 */
    LOGIN_STATE_UNKNOWN,

    /** 未登录：未登录不触发本地数据迁移。 */
    NOT_LOGGED_IN,

    /** 令牌为空：已登录态下令牌去空白后为空串，会话不可用。 */
    EMPTY_TOKEN,

    /** 登录失败撞已有数据：失败不破坏本地条目数与已迁移标记，原样回带待上层裁决。 */
    LOGIN_FAILED_CONFLICT,

    /** 迁移进行中：已有一轮迁移在跑，重复触发被拦。 */
    IN_PROGRESS_BLOCK,

    /** 本地条目数非法：条目数为负，不是合法本地库口径。 */
    INVALID_ENTRY_COUNT,

    /** 条目超上限：本地条目数超过 [AccountAuthLimits.MAX_ENTRIES]，不截断不静默降级。 */
    ENTRY_COUNT_OVER_CAP,
}

/**
 * 账号迁移提示集中阈值：条目上限与分档界值只在此处出现一次，
 * 改口径只改本对象，不在规划器与调用方散落魔法数。
 */
object AccountAuthLimits {

    /**
     * 单批迁移提示条目数硬顶。
     *
     * 兜底口径：规格切片与既有账号件均无账号迁移条目上限条目；取 500——同 UI 层先例
     * `app/src/main/java/io/legado/app/ui/file/FileSortPlanner.kt:25` `MAX_ENTRIES = 200`、
     * `app/src/main/java/io/legado/app/ui/highlight/HighlightRuleTransferMachine.kt:25`
     * `MAX_ENTRIES = 200`，账号本地条目量级略宽，取 500；超限不截断、不丢弃，进拒绝态
     * 交上层分批。规格补条目后回填此处并改单测夹具。
     */
    const val MAX_ENTRIES: Int = 500

    /**
     * 少量 / 中等档界值：条目数 ≤ 此值归 [PromptTier.SMALL]。
     *
     * 兜底口径：切片无账号提示分档条文；取 20——少量本地条目不构成迁移负担，轻提示即可。
     */
    const val SMALL_MAX: Int = 20

    /**
     * 中等 / 大量档界值：条目数 ≤ 此值归 [PromptTier.MEDIUM]，超出归 [PromptTier.LARGE]。
     *
     * 兜底口径：切片无账号提示分档条文；取 100——百条以上进入重量级提示区间。
     */
    const val MEDIUM_MAX: Int = 100
}

/**
 * 裁决状态机全部出口；消费方按态穷尽分支，禁止把拒绝读成 `null` 或静默兜底。
 */
sealed interface AccountAuthDecision {

    /**
     * 可提示迁移：登录态成立、本地条目在档且未在迁移中，按条目量给出提示档位。
     *
     * @property tier 提示档位
     * @property entryCount 本地条目数（原样回带，未改写）
     * @property note 人读说明，写清命中档位与口径
     */
    data class PromptMigration(
        val tier: PromptTier,
        val entryCount: Int,
        val note: String,
    ) : AccountAuthDecision

    /**
     * 本地空库：条目数为 0，无数据可迁，确定序出口，不算拒绝也不弹提示。
     */
    object NoLocalData : AccountAuthDecision

    /**
     * 已迁移：已迁移标记为真或迁移阶段为 DONE，不再重复提示。
     */
    object AlreadyMigrated : AccountAuthDecision

    /**
     * 迁移进行中：已有一轮迁移在跑，重复触发被禁止，不叠加新一轮。
     */
    object MigrationRunning : AccountAuthDecision

    /**
     * 拒绝：输入校验未过或状态闸未开，不进入任何提示分支；本地数据标记原样回带，
     * 裁决层不破坏、不重置本地条目数与已迁移标记。
     *
     * @property reason 机器判定的拒绝原因码
     * @property message 人读说明，写清命中哪一道闸与阈值口径
     * @property retainedEntryCount 裁决前本地条目数（只读回带，未改写）
     * @property retainedMigrated 裁决前已迁移标记（只读回带，未改写）
     */
    data class Rejected(
        val reason: AuthRejectReason,
        val message: String,
        val retainedEntryCount: Int,
        val retainedMigrated: Boolean,
    ) : AccountAuthDecision
}
