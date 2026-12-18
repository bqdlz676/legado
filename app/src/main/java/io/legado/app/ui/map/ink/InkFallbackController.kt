package io.legado.app.ui.map.ink

/**
 * MAP-INK-01 2D 水墨兜底控制器（纯 JVM，零 Android / Compose 类型，不持时钟、不起协程）。
 *
 * 职责闭环：
 *  1. GL 丢失当帧落 [EffectiveMode.INK] 并起后台重试；
 *  2. 重试成功自动回 [EffectiveMode.GLOBE_3D]；用户手动选了水墨则用户选择优先，不强制弹回；
 *  3. 重试失败恒保持水墨可见，按指数退避排队；次数用尽转 degraded，不再自动狂重试；
 *  4. 用户水墨模式是正式常驻模式，不报 GL 丢失、不显示降级语义提示。
 *
 * kill switch：任何入口被异常调度器 / 非法时序打断，有效态至少落在 [EffectiveMode.INK]，
 * 绝不返回空白态；状态机自身不向上抛异常。
 *
 * 边界：不接真实 GL 链路、不碰 3D 渲染宿主；GL 探活由宿主完成，结果经 [onRetryResult] 回灌。
 */
class InkFallbackController(
    private val scheduler: InkRetryScheduler,
    private val backoff: InkBackoff = InkBackoff.DEFAULT,
) {

    /** 用户选择的目标模式；自动兜底不改写它。 */
    private var userMode: UserMode = UserMode.GLOBE_3D

    /** 当前生效模式；渲染层只读本件快照。 */
    private var effective: EffectiveMode = EffectiveMode.GLOBE_3D

    /** 当前提示条语义。 */
    private var hint: InkHint = InkHint.NONE

    /** 已消耗的自动重试次数（从 0 起，失败一次计一次）。 */
    private var attempt: Int = 0

    /** 重试用尽 / 调度通道损坏标记：true 后不再自动排队，等外部事件重启。 */
    private var degraded: Boolean = false

    /** 是否有未到点的重试排队中。 */
    private var pendingRetry: Boolean = false

    /** 是否处在探活段：到点回调已触发，等宿主回灌探活结果。 */
    private var probing: Boolean = false

    /** 当前状态只读快照；渲染层只读本件，不回写状态机。 */
    fun snapshot(): InkFallbackSnapshot = InkFallbackSnapshot(
        userMode = userMode,
        effective = effective,
        hint = hint,
        retryAttempt = attempt,
        degraded = degraded,
        pendingRetry = pendingRetry,
        message = currentMessage(),
    )

    /**
     * GL 丢失入口（宿主在 GL 上下文 / Surface 丢失当帧调用）。
     *
     * 契约①：同一帧内 [effective] 即落 [EffectiveMode.INK]、提示置自动兜底，不等下一帧、
     * 不等重试调度器回调。用户已选正式水墨时不重复报降级，也不替用户排队恢复 3D。
     */
    fun onGlLost() {
        if (userMode == UserMode.INK) {
            resetToUserInk()
            return
        }
        effective = EffectiveMode.INK
        hint = InkHint.AUTO_RETRY
        attempt = 0
        degraded = false
        probing = false
        scheduleNextRetry(nextAttempt = 1)
    }

    /**
     * 重试到点回调（调度端口动作触发）。
     *
     * 进入探活段后由宿主完成 GL 探活，结果经 [onRetryResult] 回灌；没有排队中的重试时
     * 本入口幂等空转，不改写任何状态。
     */
    fun onRetryTick() {
        if (!pendingRetry) return
        pendingRetry = false
        probing = true
    }

    /**
     * 重试结果回灌（宿主探活完成后调用）。
     *
     * 契约②：成功且用户目标是 3D → 自动回 Globe3D、清提示；成功但用户选了水墨 → 保持水墨，
     * 用户选择优先，不强制弹回。契约③：失败恒保持 Ink，按退避排下一次；次数用尽转 degraded，
     * 保持水墨可读，不再自动狂重试。非探活段收到结果为幂等边界，空转不改写状态。
     */
    fun onRetryResult(success: Boolean) {
        if (!probing) return
        probing = false
        if (success) {
            pendingRetry = false
            attempt = 0
            degraded = false
            safeCancelPending()
            if (userMode == UserMode.GLOBE_3D) {
                effective = EffectiveMode.GLOBE_3D
                hint = InkHint.NONE
            } else {
                effective = EffectiveMode.INK
                hint = InkHint.USER_INK
            }
        } else {
            // kill switch：失败收口回水墨，不抛异常、不留空白态。
            effective = EffectiveMode.INK
            attempt += 1
            if (attempt >= backoff.maxAttempts) {
                degraded = true
                pendingRetry = false
                safeCancelPending()
                hint = if (userMode == UserMode.INK) InkHint.USER_INK else InkHint.EXHAUSTED
            } else {
                scheduleNextRetry(nextAttempt = attempt + 1)
                // 保留切回 3D 受阻的轻提示语义；其余失败段回到自动兜底提示。
                if (hint != InkHint.UNAVAILABLE_STILL) {
                    hint = InkHint.AUTO_RETRY
                }
            }
        }
    }

    /**
     * 用户主动进入正式「水墨图」模式。
     *
     * 契约④：即便 GL 可用也生效 Ink；取消自动重试排队；提示语义为常驻模式，不是降级告警。
     */
    fun onUserSelectInk() {
        resetToUserInk()
    }

    /**
     * 用户主动切回 3D 主场景。
     *
     * 契约⑤：[glAvailable] 由宿主按当前 GL 上下文报告；不可用时保持 Ink 并给轻提示，
     * 不崩、不留空白，同时后台继续重试 3D。
     */
    fun onUserSelect3D(glAvailable: Boolean = true) {
        userMode = UserMode.GLOBE_3D
        probing = false
        if (glAvailable) {
            effective = EffectiveMode.GLOBE_3D
            hint = InkHint.NONE
            attempt = 0
            degraded = false
            pendingRetry = false
            safeCancelPending()
        } else {
            effective = EffectiveMode.INK
            hint = InkHint.UNAVAILABLE_STILL
            attempt = 0
            degraded = false
            scheduleNextRetry(nextAttempt = 1)
        }
    }

    /** 排下一次自动重试；调度端口抛错时按 degraded 收口，仍保持水墨可见。 */
    private fun scheduleNextRetry(nextAttempt: Int) {
        val delay = backoff.delayFor(nextAttempt)
        val scheduled = runCatching {
            scheduler.scheduleRetry(delay) { onRetryTick() }
        }.isSuccess
        pendingRetry = scheduled
        if (!scheduled) {
            degraded = true
        }
    }

    /** 取消未到点重试；端口抛错不向调用方扩散。 */
    private fun safeCancelPending() {
        runCatching { scheduler.cancelPending() }
    }

    /** 收口到用户水墨态：清重试计数与排队，提示按常驻模式语义。 */
    private fun resetToUserInk() {
        userMode = UserMode.INK
        effective = EffectiveMode.INK
        hint = InkHint.USER_INK
        attempt = 0
        degraded = false
        probing = false
        pendingRetry = false
        safeCancelPending()
    }

    private fun currentMessage(): String = when (hint) {
        InkHint.NONE -> ""
        InkHint.AUTO_RETRY -> INK_PROMPT_AUTO_RETRY
        InkHint.USER_INK -> INK_PROMPT_USER
        InkHint.UNAVAILABLE_STILL -> INK_PROMPT_UNAVAILABLE
        InkHint.EXHAUSTED -> INK_PROMPT_EXHAUSTED
    }
}
