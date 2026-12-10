package io.legado.app.ui.rss

import kotlin.math.abs

/**
 * RSS 分组折叠 / 展开动画节奏纯函数规划器（功能内核，零 android / 零 androidx / 零 ui 包 import）。
 *
 * 职责边界：本件只管「时长守卫、缓动插值、在途打断与反向重定向、时刻进度采样」四件事；
 * 折叠 / 展开离散记忆归 [RssGroupFolder]，未读计数归 [UnreadCounter]，置顶排序归
 * [FeedOrderMachine]，本件不翻转可见性、不改计数、不排置顶。
 *
 * 守卫顺序（任一闸不过即终结，不再进入迁移分支）：空白组键 → 目标进度越界 → 配置非法
 * （时长非正 / 超上限、缓动参数非法）→ 同组重复触发；打断入口另闸「无在途动画」。拒绝分支带
 * 原因码、组键、细节与拒绝前快照，不静默夹取、不回退默认动画。
 *
 * 纯度承诺：不读系统时钟、不抛运行时异常、不就地改动入参状态与集合；同一输入两次调用结论
 * 逐字段一致（幂等）。时间戳全为入参，采样区间外落确定分支，不外推进度。
 */
object RssFoldTimingPlanner {

    /**
     * 事件入口：起新过渡走 [start]，打断重定向走 [interrupt]；采样是只读查询，不走本入口。
     *
     * @param state 当前动画状态快照
     * @param event 起新 / 打断事件
     * @return 迁移后的状态；非法请求落 [RssFoldTimingState.Rejected]
     */
    fun apply(state: RssFoldTimingState, event: RssFoldTimingEvent): RssFoldTimingState =
        when (event) {
            is RssFoldTimingEvent.Start -> start(state, event)
            is RssFoldTimingEvent.Interrupt -> interrupt(state, event)
        }

    /**
     * 起新过渡入口（事件形态）。
     *
     * @param state 当前状态快照
     * @param event 起新过渡事件
     */
    fun start(state: RssFoldTimingState, event: RssFoldTimingEvent.Start): RssFoldTimingState =
        start(
            state = state,
            groupKey = event.groupKey,
            targetProgress = event.targetProgress,
            startMs = event.startMs,
            config = event.config,
        )

    /**
     * 起新过渡入口（参数形态）：守卫通过后，从该组定格进度（无定格记录按 0 全折叠口径）起一条
     * 在途记录推到目标进度。
     *
     * @param state 当前状态快照
     * @param groupKey 分组稳定键
     * @param targetProgress 目标进度（闭区间 [0,1]）
     * @param startMs 过渡起始时刻（epoch 毫秒）
     * @param config 过渡配置
     */
    fun start(
        state: RssFoldTimingState,
        groupKey: String,
        targetProgress: Float,
        startMs: Long,
        config: RssFoldTimingConfig,
    ): RssFoldTimingState {
        blankKey(state, groupKey)?.let { return it }
        if (!validProgress(targetProgress)) {
            return rejected(
                state, groupKey, RssFoldTimingRejectReason.TARGET_OUT_OF_RANGE,
                "目标进度 $targetProgress 越界：须在闭区间 [0,1] 且非 NaN，整批未排程",
            )
        }
        durationInvalid(config.durationMs)?.let { reason ->
            return rejected(state, groupKey, reason, "过渡时长 ${config.durationMs}ms 不合法：须为正且不超过 " +
                "${RssFoldTimingLimits.MAX_DURATION_MS}ms，整批未排程")
        }
        if (!validOvershoot(config.overshoot)) {
            return rejected(
                state, groupKey, RssFoldTimingRejectReason.INVALID_EASING,
                "回弹系数 ${config.overshoot} 非法：须在闭区间 [0,1] 且非 NaN，整批未排程",
            )
        }

        val (active, settled) = recordsOf(state)
        if (active.containsKey(groupKey)) {
            return rejected(
                state, groupKey, RssFoldTimingRejectReason.REPEATED_TRIGGER,
                "分组「$groupKey」已有在途过渡，重复起新过渡被拒收；反向改走打断重定向",
            )
        }

        val fromProgress = settled[groupKey] ?: 0f
        val record = RssFoldTimingRecord(
            groupKey = groupKey,
            fromProgress = fromProgress,
            toProgress = targetProgress,
            startMs = startMs,
            durationMs = config.durationMs,
            easing = config.easing,
            overshoot = config.overshoot,
        )
        val nextActive = active + (groupKey to record)
        val nextSettled = settled - groupKey
        return RssFoldTimingState.Running(nextActive, nextSettled)
    }

    /**
     * 起新过渡入口（曲线名形态）：曲线名解析不到枚举落缓动非法拒绝；解析成功转交参数形态入口。
     *
     * @param easingName 缓动曲线名（须与 [RssFoldTimingEasing.easingName] 一致，大小写敏感）
     * @param durationMs 过渡时长（毫秒）
     * @param overshoot 回弹幅度系数（闭区间 [0,1]）
     */
    fun startWithName(
        state: RssFoldTimingState,
        groupKey: String,
        targetProgress: Float,
        startMs: Long,
        easingName: String?,
        durationMs: Long,
        overshoot: Float,
    ): RssFoldTimingState {
        val easing = RssFoldTimingEasing.fromName(easingName) ?: return rejected(
            state, groupKey, RssFoldTimingRejectReason.INVALID_EASING,
            "缓动曲线名「$easingName」不在枚举内（linear / ease-out / ease-in-out / overshoot），整批未排程",
        )
        return start(
            state = state,
            groupKey = groupKey,
            targetProgress = targetProgress,
            startMs = startMs,
            config = RssFoldTimingConfig(durationMs = durationMs, easing = easing, overshoot = overshoot),
        )
    }

    /**
     * 打断重定向入口（事件形态）。
     *
     * @param state 当前状态快照
     * @param event 打断事件
     */
    fun interrupt(state: RssFoldTimingState, event: RssFoldTimingEvent.Interrupt): RssFoldTimingState =
        interrupt(
            state = state,
            groupKey = event.groupKey,
            redirectToProgress = event.redirectToProgress,
            atMs = event.atMs,
            velocityPxPerSec = event.velocityPxPerSec,
        )

    /**
     * 打断重定向入口（参数形态）：在途动画被反向手势打断，从打断时刻当前进度改推新目标；
     * 距目标已在落位邻域且非快速甩动时直接收口，否则起一条反向新过渡。
     *
     * @param state 当前状态快照
     * @param groupKey 分组稳定键
     * @param redirectToProgress 重定向目标进度（闭区间 [0,1]）
     * @param atMs 打断时刻（epoch 毫秒）
     * @param velocityPxPerSec 打断手势速度（px/s；负值按 0 口径，不构成快速甩动）
     */
    fun interrupt(
        state: RssFoldTimingState,
        groupKey: String,
        redirectToProgress: Float,
        atMs: Long,
        velocityPxPerSec: Float,
    ): RssFoldTimingState {
        blankKey(state, groupKey)?.let { return it }
        if (!validProgress(redirectToProgress)) {
            return rejected(
                state, groupKey, RssFoldTimingRejectReason.TARGET_OUT_OF_RANGE,
                "重定向目标进度 $redirectToProgress 越界：须在闭区间 [0,1] 且非 NaN，打断未收口",
            )
        }

        val (active, settled) = recordsOf(state)
        val record = active[groupKey] ?: return rejected(
            state, groupKey, RssFoldTimingRejectReason.INTERRUPT_WHEN_IDLE,
            "分组「$groupKey」无在途动画，打断重定向被拒收；先起新过渡再谈打断",
        )
        if (atMs < record.startMs || atMs > record.startMs + record.durationMs) {
            return rejected(
                state, groupKey, RssFoldTimingRejectReason.INTERRUPT_WHEN_IDLE,
                "打断时刻 $atMs 落在「$groupKey」过渡区间 [${record.startMs}, " +
                    "${record.startMs + record.durationMs}] 之外，当前无在途动画可重定向",
            )
        }

        val current = progressAt(record, atMs)
        val nearTarget = abs(current - redirectToProgress) <= RssFoldTimingLimits.SETTLE_FRACTION
        val fastFling = velocityPxPerSec >= RssFoldTimingLimits.FLING_VELOCITY_PX_PER_SEC
        if (nearTarget && !fastFling) {
            val nextActive = active - groupKey
            val nextSettled = settled + (groupKey to redirectToProgress)
            return RssFoldTimingState.Running(nextActive, nextSettled)
        }

        val redirected = RssFoldTimingRecord(
            groupKey = groupKey,
            fromProgress = current,
            toProgress = redirectToProgress,
            startMs = atMs,
            durationMs = RssFoldTimingLimits.DEFAULT_DURATION_MS,
            easing = RssFoldTimingEasing.EASE_OUT,
            overshoot = 0f,
        )
        return RssFoldTimingState.Running(active + (groupKey to redirected), settled)
    }

    /**
     * 进度采样（只读查询）：在途记录按区间落 [RssFoldTimingSample.Sampled] / [BeforeStart] /
     * [AfterEnd]；已落位组返回定格进度；未登记组落 [UnknownGroup]。采样不迁移状态。
     *
     * @param state 当前状态快照
     * @param groupKey 被采样分组键
     * @param atMs 采样时刻（epoch 毫秒）
     */
    fun sample(state: RssFoldTimingState, groupKey: String, atMs: Long): RssFoldTimingSample {
        val (active, settled) = recordsOf(state)
        val record = active[groupKey]
            ?: return settled[groupKey]?.let {
                RssFoldTimingSample.Sampled(groupKey = groupKey, progress = it, fraction = 1f)
            } ?: RssFoldTimingSample.UnknownGroup(groupKey)

        val endMs = record.startMs + record.durationMs
        return when {
            atMs < record.startMs -> RssFoldTimingSample.BeforeStart(groupKey, atMs, record.startMs)
            atMs > endMs -> RssFoldTimingSample.AfterEnd(groupKey, atMs, endMs)
            else -> {
                val fraction = ((atMs - record.startMs).toFloat() / record.durationMs).coerceIn(0f, 1f)
                val progress = progressAt(record, atMs)
                RssFoldTimingSample.Sampled(groupKey, progress, fraction)
            }
        }
    }

    /** 记录在给定时刻的插值进度；调用方须保证时刻落在区间内，本函数不做区间外推。 */
    private fun progressAt(record: RssFoldTimingRecord, atMs: Long): Float {
        val fraction = ((atMs - record.startMs).toFloat() / record.durationMs).coerceIn(0f, 1f)
        val eased = applyEasing(record.easing, fraction, record.overshoot)
        return record.fromProgress + (record.toProgress - record.fromProgress) * eased
    }

    /** 缓动纯函数：输入归一化时间比，输出插值系数；曲线名与系数映射见 [RssFoldTimingEasing]。 */
    private fun applyEasing(easing: RssFoldTimingEasing, t: Float, overshoot: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return when (easing) {
            RssFoldTimingEasing.LINEAR -> x
            RssFoldTimingEasing.EASE_OUT -> 1f - (1f - x) * (1f - x)
            RssFoldTimingEasing.EASE_IN_OUT -> if (x < 0.5f) {
                2f * x * x
            } else {
                1f - (-2f * x + 2f).let { it * it } / 2f
            }
            RssFoldTimingEasing.OVERSHOOT -> {
                val amp = overshoot.coerceIn(0f, 1f)
                val c1 = 1.70158f * amp
                val c3 = c1 + 1f
                val dx = x - 1f
                1f + c3 * dx * dx * dx + c1 * dx * dx
            }
        }
    }

    /** 时长守卫：≤ 0 或超过上限均判非法；返回拒绝码，合法返回 null。 */
    private fun durationInvalid(durationMs: Long): RssFoldTimingRejectReason? = when {
        durationMs <= 0L -> RssFoldTimingRejectReason.DURATION_NON_POSITIVE
        durationMs > RssFoldTimingLimits.MAX_DURATION_MS -> RssFoldTimingRejectReason.DURATION_NON_POSITIVE
        else -> null
    }

    /** 进度合法口径：非 NaN 且闭区间 [0,1]。 */
    private fun validProgress(progress: Float): Boolean =
        !progress.isNaN() && progress >= 0f && progress <= 1f

    /** 回弹系数合法口径：非 NaN 且闭区间 [0,1]。 */
    private fun validOvershoot(overshoot: Float): Boolean =
        !overshoot.isNaN() && overshoot >= 0f && overshoot <= 1f

    /** 空白组键闸：空白在入口即拒收；合法返回 null。 */
    private fun blankKey(state: RssFoldTimingState, groupKey: String?): RssFoldTimingState.Rejected? {
        if (!groupKey.isNullOrBlank()) return null
        return rejected(
            state, groupKey, RssFoldTimingRejectReason.BLANK_GROUP_KEY,
            "分组键为空白串，折展过渡未排程；组键须为非空归一标识",
        )
    }

    /** 从任意状态抽取在途记录与定格进度；拒绝态按空已知集处理，不回读拒绝前快照猜进度。 */
    private fun recordsOf(
        state: RssFoldTimingState,
    ): Pair<Map<String, RssFoldTimingRecord>, Map<String, Float>> = when (state) {
        is RssFoldTimingState.Idle -> emptyMap<String, RssFoldTimingRecord>() to state.settled
        is RssFoldTimingState.Running -> state.active to state.settled
        is RssFoldTimingState.Rejected -> emptyMap<String, RssFoldTimingRecord>() to emptyMap()
    }

    /** 统一装配拒绝态：原因码、组键、细节与拒绝前快照一次带齐。 */
    private fun rejected(
        state: RssFoldTimingState,
        groupKey: String?,
        reason: RssFoldTimingRejectReason,
        detail: String,
    ): RssFoldTimingState.Rejected = RssFoldTimingState.Rejected(
        reason = reason,
        groupKey = groupKey,
        detail = detail,
        previous = state,
    )
}
