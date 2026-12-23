package io.legado.app.core.fallback

/**
 * 兜底展示模式枚举（正式模式名，2D 水墨是正式「水墨图」模式而非错误页）。
 */
enum class SceneMode {

    /** 正常 3D 场景。 */
    NORMAL_3D,

    /** 2D 水墨正式模式；原文可读时伴随原文（见 [SceneDecision.textAccompanies]）。 */
    INK_2D,

    /** 纯原文模式（最差兜底）：2D 水墨资源也不可用时退到仅剩原文。 */
    TEXT_ONLY,
}

/**
 * 兜底触发原因分类（供上层按类计数上报；控制器记录最后原因，不静默吞失败）。
 */
enum class FallbackReason {

    /** 场景包缺失。 */
    PACK_MISSING,

    /** 3D / GL 渲染丢失。 */
    GL_LOST,

    /** 配置缺失，回落内置默认值。 */
    CONFIG_MISSING,
}

/**
 * 场景可用性快照（调用方在决策前取一次纯数据；控制器不持有任何平台状态）。
 *
 * @param packAvailable 场景包是否可用。
 * @param glAvailable 3D 渲染 / GL 是否可用（false 即 GL 丢失）。
 * @param configAvailable 配置是否可用（false 回落内置默认值）。
 * @param textReadable 原文是否可读（缺包时决定是否伴随原文）。
 * @param ink2dAvailable 2D 水墨资源是否可用；作为最差兜底边界位，默认 true。
 * @param inkModeUserChosen 是否用户主动选择水墨图模式；为真时与 GL 自动兜底在状态与决策上区分，
 *        不启用后台 3D 重试、不出自动兜底轻提示，默认 false。
 */
data class SceneAvailabilitySnapshot(
    val packAvailable: Boolean,
    val glAvailable: Boolean,
    val configAvailable: Boolean,
    val textReadable: Boolean,
    val ink2dAvailable: Boolean = true,
    val inkModeUserChosen: Boolean = false,
)

/**
 * 后台重试 3D 的退避参数（纯计数器口径：无真实线程、定时器、时钟，轮次由调用方推 tick）。
 *
 * @param maxAttempts 最多允许的探针次数；耗尽后不再发起后台重试。
 * @param cooldownTicks 一次探针失败后冷却多少个调用方 tick 才允许下一次探针。
 */
data class RetryPolicy(
    val maxAttempts: Int = 3,
    val cooldownTicks: Int = 1,
)

/**
 * 重试状态（不可变快照；[attempts] 为已失败探针次数，[ticksRemaining] 为剩余冷却 tick）。
 */
data class RetryState(
    val retrying: Boolean = false,
    val attempts: Int = 0,
    val ticksRemaining: Int = 0,
) {
    init {
        require(attempts >= 0) { "attempts 不能为负" }
        require(ticksRemaining >= 0) { "ticksRemaining 不能为负" }
    }
}

/**
 * 兜底触发计数（按原因分类；[total] 为三类之和，供上层上报）。
 */
data class FallbackCounters(
    val packMissing: Int = 0,
    val glLost: Int = 0,
    val configMissing: Int = 0,
) {

    val total: Int get() = packMissing + glLost + configMissing

    fun countOf(reason: FallbackReason): Int = when (reason) {
        FallbackReason.PACK_MISSING -> packMissing
        FallbackReason.GL_LOST -> glLost
        FallbackReason.CONFIG_MISSING -> configMissing
    }

    fun byReason(): Map<FallbackReason, Int> = mapOf(
        FallbackReason.PACK_MISSING to packMissing,
        FallbackReason.GL_LOST to glLost,
        FallbackReason.CONFIG_MISSING to configMissing,
    )
}

/**
 * 一次决策结果（纯数据，上层只读本对象；[mode] 恒非空，满足不空白不变量）。
 *
 * @param mode 出图模式。
 * @param textAccompanies 原文是否伴随展示（INK_2D 下随原文可读位；TEXT_ONLY 下即仅剩原文）。
 * @param shouldRetry3D 是否应发起后台 3D 探针（重试中且未耗尽、冷却已到；用户自选水墨不重试）。
 * @param configFellBackToDefaults 配置是否回落到内置默认值（不影响出图模式）。
 * @param reasons 本次决策命中的兜底原因（按分类顺序）。
 * @param retryState 当前重试状态快照。
 * @param hint 上层轻提示文案；仅 GL 丢失自动兜底（非用户主动选择）时展示自动重试提示，
 *        用户自选水墨与正常 3D 均为 null。放末尾带默认值，不破坏既有构造调用。
 */
data class SceneDecision(
    val mode: SceneMode,
    val textAccompanies: Boolean,
    val shouldRetry3D: Boolean,
    val configFellBackToDefaults: Boolean,
    val reasons: List<FallbackReason>,
    val retryState: RetryState,
    val hint: String? = null,
) {

    companion object {

        /** GL 丢失自动兜底轻提示：告知用户已切水墨图并在后台重试 3D；用户自选水墨不展示此文案。 */
        const val HINT_GL_AUTO_FALLBACK = "已切水墨图，正在重试 3D"
    }
}
