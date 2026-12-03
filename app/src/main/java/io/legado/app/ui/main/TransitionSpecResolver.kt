package io.legado.app.ui.main

/**
 * 书架封面 → 阅读页转场动效档解析器（纯函数，普通 JVM 单测可直接驱动）。
 *
 * 规则口径（沿状态件 KDoc 分工边界）：
 *  - 系统动画关闭（[TransitionSpecRequest.animationsEnabled] = false）一律降级直切，
 *    回报 [TransitionSpecDegradeReason.SYSTEM_ANIMATION_OFF]，不静默直切；
 *  - 档名键未知 / 空白落 [TransitionSpecRejectReason.UNKNOWN_KIND]，不兜底默认档；
 *  - 动画档请求时长为 0 / 负落 [TransitionSpecRejectReason.NON_POSITIVE_DURATION]；
 *  - 缓动键空白落 [TransitionSpecRejectReason.BLANK_EASING]，不在
 *    [TransitionEasingKeys.ALL] 落 [TransitionSpecRejectReason.UNKNOWN_EASING]；
 *  - 请求时长超 [TransitionSpecState.MAX_DURATION_MILLIS] 夹回上限并在
 *    [TransitionSpecState.Settled.clamped] 留痕；等于上限不夹取；
 *  - 直切档恒 0ms、无曲线，不参与时长非正 / 上限夹取判定；
 *  - 同输入同结论（幂等），结论确定；成员判定走封闭集、遍历走固定序，不依赖 hash 序。
 *
 * 纯函数：不碰平台 / 网络 / Compose，不取系统时钟，不抛业务异常。
 */
object TransitionSpecResolver {

    /**
     * 解析单个请求 → 结论快照；校验失败 / 降级均落对应 sealed 分支，无 null 兜底。
     */
    fun resolve(request: TransitionSpecRequest): TransitionSpecState {
        val parsedKind = TransitionSpecKind.byKey(request.kindKey)

        // 系统动画关闭优先级最高：任何档都降级瞬时直切，原因留痕；原档解析结果一并带出。
        if (!request.animationsEnabled) {
            return TransitionSpecState.DegradedDirect(
                reason = TransitionSpecDegradeReason.SYSTEM_ANIMATION_OFF,
                requestedKind = parsedKind,
            )
        }

        val kind = parsedKind ?: return TransitionSpecState.Rejected(
            reason = TransitionSpecRejectReason.UNKNOWN_KIND,
            request = request,
        )

        val easingKey = resolveEasing(request.easingKey, kind)
            ?: return TransitionSpecState.Rejected(
                reason = easingRejectReason(request.easingKey),
                request = request,
            )

        if (kind == TransitionSpecKind.DIRECT) {
            // 直切档恒瞬时：覆盖时长 / 缓动键不参与装配，结论仍登记原始请求留痕。
            return TransitionSpecState.Settled(
                kind = kind,
                durationMillis = TransitionSpecKind.DIRECT.defaultDurationMillis,
                easingKey = TransitionEasingKeys.NONE,
                clamped = false,
                requestedDurationMillis = request.durationMillis,
            )
        }

        val requestedDuration = request.durationMillis
        val duration = requestedDuration ?: kind.defaultDurationMillis
        if (duration <= 0L) {
            return TransitionSpecState.Rejected(
                reason = TransitionSpecRejectReason.NON_POSITIVE_DURATION,
                request = request,
            )
        }

        val clamped = duration > TransitionSpecState.MAX_DURATION_MILLIS
        val finalDuration = if (clamped) {
            TransitionSpecState.MAX_DURATION_MILLIS
        } else {
            duration
        }

        return TransitionSpecState.Settled(
            kind = kind,
            durationMillis = finalDuration,
            easingKey = easingKey,
            clamped = clamped,
            requestedDurationMillis = requestedDuration,
        )
    }

    /**
     * 顺序归约一串事件：被拒绝 / 被降级的事件按规则落对应态，继续喂后续事件。
     *
     * 空序列原样返回 [initial]，便于宿主回放保存的事件日志与单测空序列边界。
     */
    fun resolveAll(
        initial: TransitionSpecState,
        events: List<TransitionSpecEvent>,
    ): TransitionSpecState {
        var current = initial
        for (event in events) {
            current = when (event) {
                is TransitionSpecEvent.Resolve -> resolve(event.request)
            }
        }
        return current
    }

    /** 缓动解析：null 取档默认；空白 / 不在集内返回 null，原因由 [easingRejectReason] 判定。 */
    private fun resolveEasing(
        easingKey: String?,
        kind: TransitionSpecKind,
    ): String? {
        if (easingKey == null) return kind.defaultEasingKey
        val trimmed = easingKey.trim()
        if (trimmed.isBlank()) return null
        if (trimmed !in TransitionEasingKeys.ALL) return null
        return trimmed
    }

    /** 区分缓动拒绝原因：空白串判 [TransitionSpecRejectReason.BLANK_EASING]，其余判未知键。 */
    private fun easingRejectReason(easingKey: String?): TransitionSpecRejectReason =
        if (easingKey == null || easingKey.isBlank()) {
            TransitionSpecRejectReason.BLANK_EASING
        } else {
            TransitionSpecRejectReason.UNKNOWN_EASING
        }
}
