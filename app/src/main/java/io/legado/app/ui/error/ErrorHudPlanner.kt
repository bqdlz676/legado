package io.legado.app.ui.error

/**
 * 错误提示分级纯函数规划器（零线程、零全局状态、零平台依赖）。
 *
 * 为什么归本件：错误码映射级别、不可重试类隐藏重试入口、连续同类合并计数、致命升级提示条，
 * 都是纯规则，可在纯 JVM 下单测；真正的视图绑定 / 气泡渲染 / 重试动作归接线层，
 * 本件只产出「这一批错误该怎么提示」的计划快照。
 *
 * 〔纯度承诺〕不读系统时钟、不引 `Random`、不起协程、不抛运行时异常、不就地改动入参；
 * 同一输入两次计划逐项一致（幂等）。分组次序只由入参先后决定，不依赖 hash 序。
 *
 * 〔裁决口径〕自上而下，上层闸不过即终结：
 * 1. 已重试次数为负：整批拒绝，不静默夹取为 0。
 * 2. 空列表：确定序收口为 [ErrorHudPlan.Idle]，不造占位组。
 * 3. 逐条守卫闸：空白消息 → 未知错误码 → 致命与可重试双真，任一不过整批拒绝。
 * 4. 连续同类归组：同码相邻压成一组，计数累加；连续条数超上限整批拒绝。
 * 5. 级别取全组最高权重；重试入口仅全组可重试且未达上限时可见；致命级别升级提示条。
 */
object ErrorHudPlanner {

    /**
     * 规划入口：纯函数，输入错误条目列表与已重试次数，输出封闭提示计划。
     *
     * @param entries 错误条目快照列表；空集合落 [ErrorHudPlan.Idle]
     * @param retriesUsed 已重试次数；< 0 落 [ErrorHudPlan.Rejected]
     * @return 就绪计划 / 空态 / 拒绝态之一；拒绝分支带细分码与可展示原因
     */
    fun plan(entries: List<ErrorHudEntry>, retriesUsed: Int): ErrorHudPlan {
        if (retriesUsed < 0) {
            return ErrorHudPlan.Rejected(
                reason = ErrorHudRejectReason.NEGATIVE_RETRIES,
                reasonText = "已重试次数 $retriesUsed 为负，切不出重试耗尽判定，整批未落地",
            )
        }
        if (entries.isEmpty()) {
            return ErrorHudPlan.Idle
        }

        val rejection = entries.mapIndexed { index, entry -> validateEntry(index, entry) }
            .firstOrNull { it != null }
        if (rejection != null) {
            return rejection
        }

        val groups = buildGroups(entries)
        val overflow = groups.firstOrNull { it.repeatCount > ErrorHudLimits.MAX_MERGE_COUNT }
        if (overflow != null) {
            return ErrorHudPlan.Rejected(
                reason = ErrorHudRejectReason.MERGE_OVERFLOW,
                reasonText = "错误码 ${overflow.code} 连续出现 ${overflow.repeatCount} 次，" +
                    "超过上限 ${ErrorHudLimits.MAX_MERGE_COUNT}，整批分流上报",
            )
        }

        val topLevel = groups.maxBy { it.level.rank }.level
        val allRetryable = groups.all { it.kind == ErrorKind.RETRYABLE }
        val retryVisible = allRetryable && retriesUsed < ErrorHudLimits.MAX_RETRIES
        return ErrorHudPlan.Ready(
            level = topLevel,
            retryVisible = retryVisible,
            banner = topLevel == HudLevel.FATAL,
            groups = groups,
            totalCount = groups.sumOf { it.repeatCount },
        )
    }

    /**
     * 单条守卫闸：固定次序判空白消息 → 未知码 → 致命可重试双真；全过返回 `null`，
     * 任一不过返回对应拒绝态（内部可空返回，公共出口仍为 sealed 计划）。
     */
    private fun validateEntry(index: Int, entry: ErrorHudEntry): ErrorHudPlan.Rejected? {
        if (entry.message.isBlank()) {
            return ErrorHudPlan.Rejected(
                reason = ErrorHudRejectReason.BLANK_MESSAGE,
                reasonText = "第 ${index + 1} 条错误消息为空白，无说明可展示，整批未落地",
            )
        }
        val mapping = ErrorHudErrorCode.resolve(entry.code)
        if (mapping is ErrorHudCodeMapping.Unknown) {
            return ErrorHudPlan.Rejected(
                reason = ErrorHudRejectReason.UNMAPPED_CODE,
                reasonText = "错误码 ${mapping.raw} 不在已知目录内，无法映射提示级别，整批未落地",
            )
        }
        if (entry.fatal && entry.retryable) {
            return ErrorHudPlan.Rejected(
                reason = ErrorHudRejectReason.FATAL_RETRYABLE_CONFLICT,
                reasonText = "第 ${index + 1} 条同时标记致命与可重试，语义自相矛盾，整批未落地",
            )
        }
        return null
    }

    /** 归组在途台账：连续同码尚未收口的一组；私有不变量，计数 ≥1。 */
    private data class Pending(
        val code: String,
        val level: HudLevel,
        val kind: ErrorKind,
        val message: String,
        val count: Int,
    ) {

        /** 收口为合并组：消息取首条原值，计数定格。 */
        fun toGroup(): ErrorHudGroup = ErrorHudGroup(
            code = code,
            level = level,
            kind = kind,
            message = message,
            repeatCount = count,
        )
    }

    /**
     * 连续同类归组：同码相邻合并计数，异码另起一组；组内消息取首条原值，次序按入参先后。
     */
    private fun buildGroups(entries: List<ErrorHudEntry>): List<ErrorHudGroup> {
        val groups = mutableListOf<ErrorHudGroup>()
        var pending: Pending? = null
        for (entry in entries) {
            val known = knownCode(entry.code)
            if (pending != null && pending.code == entry.code) {
                pending = pending.copy(count = pending.count + 1)
            } else {
                if (pending != null) {
                    groups += pending.toGroup()
                }
                pending = Pending(
                    code = entry.code,
                    level = known.level,
                    kind = known.kind,
                    message = entry.message,
                    count = 1,
                )
            }
        }
        if (pending != null) {
            groups += pending.toGroup()
        }
        return groups
    }

    /** 目录码解析：守卫闸已保证命中，此处取已知分支；不引入可空逃逸到公共出口。 */
    private fun knownCode(raw: String): ErrorHudErrorCode {
        val mapping = ErrorHudErrorCode.resolve(raw)
        return (mapping as ErrorHudCodeMapping.Known).code
    }
}
