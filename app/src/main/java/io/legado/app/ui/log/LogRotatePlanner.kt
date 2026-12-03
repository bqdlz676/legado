package io.legado.app.ui.log

/**
 * 日志分卷与保留份数纯函数规划器（零线程、零全局状态、零平台依赖）。
 *
 * 为什么归本件：按大小切新卷、超保留份数删最旧、保留份数为 0 只留当前卷，都是纯规则，
 * 可在纯 JVM 下单测；真正的文件命名、落盘、压缩与删除归接线层，本件只产出计划快照。
 *
 * 〔纯度承诺〕不读系统时钟、不引 `Random`、不起协程、不抛运行时异常、不就地改动入参列表；
 * 同一输入两次规划逐项一致（幂等）。归档卷保留序只由入参先后决定，不依赖 hash 序。
 *
 * 〔裁决口径〕自上而下，上层闸不过即终结：
 * 1. 卷名空白：逐卷守卫，命中即落 [LogRotatePlanResult.EmptyVolumeName]。
 * 2. 卷名重复：分组计数，命中即落 [LogRotatePlanResult.DuplicateVolumeName]。
 * 3. 当前卷大小为负：落 [LogRotatePlanResult.InvalidCurrentSize]。
 * 4. 保留份数为负：落 [LogRotatePlanResult.InvalidKeepCount]；为 0 是确定序，继续规划。
 * 5. 切分阈值非正：落 [LogRotatePlanResult.InvalidThreshold]。
 * 6. 消息体为负：落 [LogRotatePlanResult.InvalidMessageSize]。
 * 7. 单条消息超过阈值：落 [LogRotatePlanResult.MessageExceedsThreshold]。
 * 8. 定序：当前卷达阈值即切；归档卷超出保留份数的最旧部分列入 [LogRotatePlanResult.Planned.toDelete]，
 *    保留最新若干份；当前卷始终不在清理名单内。
 */
object LogRotatePlanner {

    /**
     * 规划入口：纯函数，输入已归档卷清单、当前卷字节量、切分阈值、保留份数与待写消息体，
     * 输出封闭分卷与清理计划。
     *
     * @param existing 已归档卷清单（最旧在前、最新在后）；空清单为确定序，不出切卷计划。
     * @param currentSize 当前卷已写字节量；< 0 落 [LogRotatePlanResult.InvalidCurrentSize]。
     * @param threshold 单卷切分字节阈值；≤ 0 落 [LogRotatePlanResult.InvalidThreshold]。
     * @param keepCount 归档卷保留份数；< 0 落 [LogRotatePlanResult.InvalidKeepCount]，
     *   为 0 时只留当前卷、全部归档卷列入清理。
     * @param messageBytes 待写入消息体字节量；< 0 落 [LogRotatePlanResult.InvalidMessageSize]，
     *   > threshold 落 [LogRotatePlanResult.MessageExceedsThreshold]；= 0 视为无待写消息体。
     * @return 就绪计划 / 拒绝态之一；拒绝分支带可展示原因与涉事数值。
     */
    fun plan(
        existing: List<LogVolume>,
        currentSize: Long,
        threshold: Long = LogRotateLimits.DEFAULT_SPLIT_THRESHOLD_BYTES,
        keepCount: Int = LogRotateLimits.DEFAULT_KEEP_COUNT,
        messageBytes: Long = 0L,
    ): LogRotatePlanResult {
        val blankIndex = existing.indexOfFirst { it.name.isBlank() }
        if (blankIndex >= 0) {
            return LogRotatePlanResult.EmptyVolumeName(
                reason = "第 ${blankIndex + 1} 个归档卷名为空，无卷名可归档，整批未落地",
                offendingIndex = blankIndex,
            )
        }

        val duplicates = existing
            .groupingBy { it.name }
            .eachCount()
            .filterValues { it > 1 }
            .keys
            .sorted()
        if (duplicates.isNotEmpty()) {
            return LogRotatePlanResult.DuplicateVolumeName(
                reason = "归档卷名重复：同一卷名出现多次，卷清单不允许重复卷名",
                duplicates = duplicates,
            )
        }

        if (currentSize < 0) {
            return LogRotatePlanResult.InvalidCurrentSize(
                reason = "当前卷大小为负：currentSize=$currentSize，负体积不是合法卷量",
                currentSize = currentSize,
            )
        }
        if (keepCount < 0) {
            return LogRotatePlanResult.InvalidKeepCount(
                reason = "保留份数为负：keepCount=$keepCount，负份数切不出保留序",
                keepCount = keepCount,
            )
        }
        if (threshold <= 0) {
            return LogRotatePlanResult.InvalidThreshold(
                reason = "切分阈值非正：threshold=$threshold，必须为正整数字节量",
                threshold = threshold,
            )
        }
        if (messageBytes < 0) {
            return LogRotatePlanResult.InvalidMessageSize(
                reason = "待写消息体为负：messageBytes=$messageBytes，负消息体不是合法输入",
                messageBytes = messageBytes,
            )
        }
        if (messageBytes > threshold) {
            return LogRotatePlanResult.MessageExceedsThreshold(
                reason = "单条消息超过切分阈值：messageBytes=$messageBytes 大于 threshold=$threshold",
                messageBytes = messageBytes,
                threshold = threshold,
            )
        }

        val rotate = currentSize >= threshold
        val retained: List<LogVolume>
        val toDelete: List<String>
        if (keepCount == 0) {
            retained = emptyList()
            toDelete = existing.map { it.name }
        } else {
            val excess = existing.size - keepCount
            if (excess > 0) {
                toDelete = existing.take(excess).map { it.name }
                retained = existing.drop(excess)
            } else {
                retained = existing
                toDelete = emptyList()
            }
        }

        return LogRotatePlanResult.Planned(
            rotate = rotate,
            archived = existing,
            retained = retained,
            toDelete = toDelete,
        )
    }
}
