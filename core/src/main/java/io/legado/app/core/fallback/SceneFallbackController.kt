package io.legado.app.core.fallback

/**
 * 单一兜底控制器（纯 JVM 状态机）：缺包先读原文 + 2D 水墨；GL 丢失切 2D 水墨并后台重试 3D；
 * 配置缺失回落内置默认值；任何输入组合都给出非空模式，不空白。
 *
 * 为什么归 core：模式选择与重试迁移是零平台依赖的纯规则，可在纯 JVM 下单测；UI / 接入层只喂
 * 快照、读决策，不改规则。本件无真实线程、定时器、时钟：重试轮次由调用方推 tick，控制器只做
 * 纯函数判定；非法迁移（未丢 GL 却上报探针 / 未在重试中推 tick）安全忽略，不抛异常。
 */
class SceneFallbackController(
    private val policy: RetryPolicy = RetryPolicy(),
) {

    private var retry: RetryState = RetryState()
    private var counters: FallbackCounters = FallbackCounters()
    private var activeReasons: Set<FallbackReason> = emptySet()
    private var lastReason: FallbackReason? = null
    private var lastDecision: SceneDecision? = null

    /** 用户是否主动选择水墨图模式；与 GL 自动兜底区分：自选不重试、不出自动提示。 */
    private var userChosenInk: Boolean = false

    /** 按原因分类的兜底触发计数（只读快照，供上层上报）。 */
    val currentCounters: FallbackCounters get() = counters

    /** 最后一次新进入的兜底原因；从未触发过为 null（不静默吞失败）。 */
    val lastTriggerReason: FallbackReason? get() = lastReason

    /** 最近一次决策结果；未决策过为 null。 */
    val currentDecision: SceneDecision? get() = lastDecision

    /**
     * 主入口：按快照出决策并迁移状态。
     *
     * 规则：
     * - 包可用且 GL 可用、用户未自选水墨 → [SceneMode.NORMAL_3D]；
     * - 用户主动自选水墨 → [SceneMode.INK_2D]（不启用后台 3D 重试、不出自动兜底提示）；
     * - 否则 2D 水墨资源可用 → [SceneMode.INK_2D]（原文可读则伴随原文）；
     * - 否则 → [SceneMode.TEXT_ONLY]（最差兜底，模式仍非空）；
     * - 配置缺失只置回落标志，不影响出图模式；
     * - GL 丢失自动兜底进入后台重试并挂自动提示；GL 恢复退出重试、提示归零；
     * - 用户自选水墨与 GL 自动兜底在模式、重试、提示三条线上均可区分。
     */
    fun evaluate(snapshot: SceneAvailabilitySnapshot): SceneDecision {
        val reasons = classify(snapshot)
        enterNewReasons(reasons)

        val userChosen = userChosenInk || snapshot.inkModeUserChosen

        val mode = when {
            !snapshot.ink2dAvailable -> SceneMode.TEXT_ONLY
            userChosen -> SceneMode.INK_2D
            snapshot.packAvailable && snapshot.glAvailable -> SceneMode.NORMAL_3D
            else -> SceneMode.INK_2D
        }

        syncRetryState(reasons, userChosen)

        val shouldRetry = retry.retrying &&
            retry.attempts < policy.maxAttempts &&
            retry.ticksRemaining <= 0

        // 仅 GL 丢失且属自动兜底时提示；用户自选水墨、缺包、正常 3D 一律为 null，不把自动兜底伪装成用户选择。
        val hint = if (!userChosen && FallbackReason.GL_LOST in reasons) {
            SceneDecision.HINT_GL_AUTO_FALLBACK
        } else {
            null
        }

        val decision = SceneDecision(
            mode = mode,
            textAccompanies = snapshot.textReadable,
            shouldRetry3D = shouldRetry,
            configFellBackToDefaults = !snapshot.configAvailable,
            reasons = reasons,
            retryState = retry,
            hint = hint,
        )
        activeReasons = reasons.toSet()
        lastDecision = decision
        return decision
    }

    /**
     * 上报一次后台 3D 探针结果。
     *
     * 未在重试中调用属非法迁移，安全忽略、状态原样保留，不抛异常；探针恢复则退出重试并归零，
     * 探针失败则轮次加一、进入冷却。
     */
    fun reportProbeResult(restored: Boolean) {
        if (!retry.retrying) return
        retry = if (restored) {
            RetryState()
        } else {
            retry.copy(
                attempts = retry.attempts + 1,
                ticksRemaining = policy.cooldownTicks,
            )
        }
    }

    /** 调用方推进一步轮询 tick；未在重试中调用属非法迁移，安全忽略、不抛异常。 */
    fun advanceTick() {
        if (!retry.retrying) return
        if (retry.ticksRemaining > 0) {
            retry = retry.copy(ticksRemaining = retry.ticksRemaining - 1)
        }
    }

    /**
     * 用户主动进入水墨图模式：与 GL 自动兜底区分——自选水墨不启用后台 3D 重试，
     * 决策不出自动兜底提示。若此前处于自动重试态，进入自选即退出重试。
     */
    fun chooseUserInkMode() {
        userChosenInk = true
        retry = RetryState()
    }

    /** 用户退出自选水墨模式，回到按快照可用性自动兜底的规则（重试态由下一次 evaluate 对齐）。 */
    fun leaveUserInkMode() {
        userChosenInk = false
    }

    /**
     * 用户手动点「重试 3D / 恢复」：仅当当前处于 GL 自动兜底且仍有重试资格（重试中、未耗尽）时
     * 返回 true，并把冷却 tick 清零，使下一次 evaluate 立即再探；GL 恢复（glAvailable=true）
     * 时下一拍即回 [SceneMode.NORMAL_3D]。其余状态（正常 3D、缺包兜底、用户自选、已恢复、耗尽）
     * 幂等返回 false，不抛异常、不改状态。
     */
    fun requestManualRecovery(): Boolean {
        val decision = lastDecision ?: return false
        val eligible = decision.hint == SceneDecision.HINT_GL_AUTO_FALLBACK &&
            retry.retrying &&
            retry.attempts < policy.maxAttempts
        if (!eligible) return false
        retry = retry.copy(ticksRemaining = 0)
        return true
    }

    /** 会话切换等场景复位全部状态（计数一并清零；自选水墨标记一并复位）。 */
    fun reset() {
        retry = RetryState()
        counters = FallbackCounters()
        activeReasons = emptySet()
        lastReason = null
        lastDecision = null
        userChosenInk = false
    }

    /** 原因分类：包缺 / GL 丢 / 配置缺可同时命中，互不排斥。 */
    private fun classify(snapshot: SceneAvailabilitySnapshot): List<FallbackReason> {
        val out = ArrayList<FallbackReason>(3)
        if (!snapshot.packAvailable) out.add(FallbackReason.PACK_MISSING)
        if (!snapshot.glAvailable) out.add(FallbackReason.GL_LOST)
        if (!snapshot.configAvailable) out.add(FallbackReason.CONFIG_MISSING)
        return out
    }

    /** 只对「新进入」的原因计数，避免同一兜底态反复 evaluate 把触发计数累加爆。 */
    private fun enterNewReasons(reasons: List<FallbackReason>) {
        for (reason in reasons) {
            if (reason !in activeReasons) {
                counters = counters.plus(reason)
                lastReason = reason
            }
        }
    }

    /** 重试状态与快照对齐：用户自选水墨不重试；否则 GL 丢失且未在重试 → 进入重试；GL 恢复且在重试 → 退出并归零。 */
    private fun syncRetryState(reasons: List<FallbackReason>, userChosen: Boolean) {
        val glLost = FallbackReason.GL_LOST in reasons
        when {
            // 用户自选水墨优先于 GL 丢失：自选态一律无重试（含快照位 inkModeUserChosen=true 与控制器自选两条入口）。
            userChosen -> retry = RetryState()
            glLost && !retry.retrying ->
                retry = RetryState(retrying = true, attempts = 0, ticksRemaining = 0)
            !glLost && retry.retrying ->
                retry = RetryState()
        }
    }

    private fun FallbackCounters.plus(reason: FallbackReason): FallbackCounters = when (reason) {
        FallbackReason.PACK_MISSING -> copy(packMissing = packMissing + 1)
        FallbackReason.GL_LOST -> copy(glLost = glLost + 1)
        FallbackReason.CONFIG_MISSING -> copy(configMissing = configMissing + 1)
    }
}
