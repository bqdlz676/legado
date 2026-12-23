package io.legado.app.core.notifyqueue.throttle

/**
 * 节流判定入口：合并归束 → 静默时段抑制 → 跨日计数重置 → 日上限截断。纯函数，不改入参。
 *
 * 〔口径〕
 * 1. 先经 [MergeWindow] 同型归束；静默时段内全部束抑制，不看冷却与上限；
 * 2. 跨日判定按天序号 `nowMs / DAY_MS`；与上次待发计数所属天不同，计数归零并留痕 DAY_RESET；
 * 3. 日上限：当日余量 = dailyCap - 重置后计数；超余量的束按次序抑制为 OVER_CAP；
 * 4. 静默起止非法、事件空白 / 时间倒流、上限 ≤0、窗口为负落封闭边界态。
 */
object ThrottleGuard {

    /** 一天毫秒数：跨日重置按天序号切分，不读系统时钟、不做日历换算。 */
    private const val DAY_MS: Long = 24L * 60L * 60_000L

    /** 一分钟毫秒数：当前时间戳换算分钟位用。 */
    private const val MINUTE_MS: Long = 60_000L

    /** 一天分钟数：静默时段边界 0..1439 以此为界。 */
    private const val MINUTES_PER_DAY: Int = 24 * 60

    /** 空输入 / 跨日留痕占位类型；与真实事件类型命名空间隔离。 */
    private const val SYSTEM_TYPE: String = "__system__"

    /** 日上限默认值（条 / 天）。兜底口径：防止批量同步后通知轰炸；阈值集中此处定义。 */
    const val DEFAULT_DAILY_CAP: Int = 8

    /** 合并窗默认值（毫秒）。兜底口径：5 分钟内的同型更新并入一束，减少重复弹窗。 */
    const val DEFAULT_MERGE_WINDOW_MS: Long = 5L * 60_000L

    /** 静默起始分钟（一天内分钟位，默认 23:00）。 */
    const val DEFAULT_QUIET_START_MINUTE: Int = 23 * 60

    /** 静默结束分钟（一天内分钟位，默认 07:00）；与起始配对构成跨夜静默。 */
    const val DEFAULT_QUIET_END_MINUTE: Int = 7 * 60

    /**
     * 跑一轮节流判定。
     *
     * @param events 本批事件；顺序即到达顺序。
     * @param nowMs 当前时间戳（毫秒，必须 > 0）；由入参带入，本件不读系统时钟。
     * @param pendingCount 当日已待发 / 已发条数；跨日后由本件归零。
     * @param pendingDay 上次计数所属天序号（`时间戳 / DAY_MS`）；0 视为从未计数。
     * @param dailyCap 当日上限（条）；必须 > 0。
     * @param mergeWindowMs 合并窗（毫秒）；≥0，0 表示不合并。
     * @param quietStartMinute 静默起始分钟（0..1439）。
     * @param quietEndMinute 静默结束分钟（0..1439）。
     * @return 封闭判定结果，见 [ThrottleDecision]。
     */
    fun decide(
        events: List<ThrottleEvent>,
        nowMs: Long,
        pendingCount: Int = 0,
        pendingDay: Long = 0L,
        dailyCap: Int = DEFAULT_DAILY_CAP,
        mergeWindowMs: Long = DEFAULT_MERGE_WINDOW_MS,
        quietStartMinute: Int = DEFAULT_QUIET_START_MINUTE,
        quietEndMinute: Int = DEFAULT_QUIET_END_MINUTE,
    ): ThrottleDecision {
        if (events.isEmpty()) {
            return ThrottleDecision.EmptyInput(
                trace = listOf(
                    ThrottleTraceEntry(SYSTEM_TYPE, ThrottleReason.EMPTY_INPUT, "事件为空，节流判定无束可排"),
                ),
            )
        }

        if (nowMs <= 0L || events.any { it.type.isBlank() || it.key.isBlank() || it.issuedMs > nowMs }) {
            return ThrottleDecision.InvalidEvent(
                reason = "当前时间非正、类型 / 键空白，或事件时间倒流（晚于当前时间），时间轴不可信，拒绝判定",
            )
        }

        if (dailyCap <= 0) {
            return ThrottleDecision.InvalidCap(
                cap = dailyCap,
                reason = "当日上限 $dailyCap 非正数，阈值无意义；请接线层先配正数上限",
            )
        }

        if (mergeWindowMs < 0L) {
            return ThrottleDecision.InvalidWindow(
                windowMs = mergeWindowMs,
                reason = "合并窗 $mergeWindowMs 为负数；零窗表示不合并，负窗无时间轴意义",
            )
        }

        if (!quietLegal(quietStartMinute, quietEndMinute)) {
            return ThrottleDecision.InvalidQuiet(
                startMinute = quietStartMinute,
                endMinute = quietEndMinute,
                reason = "静默时段 ${quietStartMinute}..${quietEndMinute} 非法：分钟须在 0..1439，起 == 止 非法，起 > 止 才是合法跨夜",
            )
        }

        val today = nowMs / DAY_MS
        val dayReset = today != pendingDay
        val effectivePending = if (dayReset) 0 else pendingCount.coerceAtLeast(0)

        val bundles = MergeWindow.merge(events, mergeWindowMs)
        val minuteOfDay = minuteOfDay(nowMs)
        val quietNow = inQuietHours(minuteOfDay, quietStartMinute, quietEndMinute)

        val trace = mutableListOf<ThrottleTraceEntry>()
        if (dayReset) {
            trace.add(
                ThrottleTraceEntry(
                    SYSTEM_TYPE,
                    ThrottleReason.DAY_RESET,
                    "待发计数所属天 $pendingDay 与当前天 $today 不同，计数跨日归零",
                ),
            )
        }

        val send = mutableListOf<MergeWindow.MergedBundle>()
        val suppressed = mutableListOf<SuppressedBundle>()
        val remaining = (dailyCap - effectivePending).coerceAtLeast(0)

        for (bundle in bundles) {
            val mergedTrace = if (bundle.mergedCount > 1) ThrottleReason.MERGED else ThrottleReason.SEND
            when {
                quietNow -> {
                    suppressed += SuppressedBundle(
                        bundle = bundle,
                        reason = SuppressReason.QUIET_HOURS,
                        reasonText = "当前处于静默时段 ${quietStartMinute}..${quietEndMinute}（分钟位 $minuteOfDay），压后待静默结束补发",
                    )
                    trace.add(
                        ThrottleTraceEntry(bundle.type, ThrottleReason.SUPPRESSED_QUIET, "静默时段抑制：${bundle.keys.size} 条同型事件压后"),
                    )
                }

                send.size < remaining -> {
                    send += bundle
                    trace.add(ThrottleTraceEntry(bundle.type, mergedTrace, "束通过判定，本次直发"))
                }

                else -> {
                    suppressed += SuppressedBundle(
                        bundle = bundle,
                        reason = SuppressReason.OVER_CAP,
                        reasonText = "当日上限 $dailyCap 已满（待发 $effectivePending 条），压后待余量释放",
                    )
                    trace.add(
                        ThrottleTraceEntry(bundle.type, ThrottleReason.SUPPRESSED_CAP, "超日上限抑制：余量不足，束压后"),
                    )
                }
            }
        }

        return ThrottleDecision.Decided(
            send = send.toList(),
            suppressed = suppressed.toList(),
            trace = trace.toList(),
            dayReset = dayReset,
            pendingAfterReset = effectivePending + send.size,
        )
    }

    /** 时段合法性：起止分钟均在 0..1439，且起 != 止；起 > 止 为合法跨夜。 */
    private fun quietLegal(startMinute: Int, endMinute: Int): Boolean {
        if (startMinute !in 0 until MINUTES_PER_DAY) return false
        if (endMinute !in 0 until MINUTES_PER_DAY) return false
        return startMinute != endMinute
    }

    /** 当前分钟位是否落在静默段；跨夜（起 > 止）按「≥ 起 或 < 止」判定，同夜按闭开区间 [起, 止)。 */
    private fun inQuietHours(minuteOfDay: Int, startMinute: Int, endMinute: Int): Boolean {
        return if (startMinute > endMinute) {
            minuteOfDay >= startMinute || minuteOfDay < endMinute
        } else {
            minuteOfDay >= startMinute && minuteOfDay < endMinute
        }
    }

    /** 由当前时间戳推一天内分钟位；当前时间已在前置闸验过为正，取模结果落 0..1439。 */
    private fun minuteOfDay(nowMs: Long): Int {
        return ((nowMs / MINUTE_MS) % MINUTES_PER_DAY).toInt()
    }
}
