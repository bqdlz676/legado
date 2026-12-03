package io.legado.app.ui.backup

/**
 * 备份包分卷规划器：给定条目尺寸序列与两道上限，纯函数产出卷切分方案；另提供卷序与单卷容量
 * 的封闭判定。状态模型、阈值常量与结论类型见 [BackupShardState]。
 *
 * 〔纯度承诺〕不读时钟、不联网、不写文件系统、不起线程、不就地改动入参列表；同一输入两次调用
 * 结果逐项一致，不依赖 hash 序。本件不 import `android.*` / `androidx.*`，同包类型直接引用。
 *
 * 〔装卷口径〕
 * - 贪心：当前卷已装条目时，下一条目加入后若字节合计超 [bytesLimit] 或条数超
 *   [maxEntriesPerVolume]，先闭当前卷再开新卷；两道阈值谁先到谁触发闭卷。
 * - 单条超字节阈值：单独占一卷，不把一条切成残片；不整单拒绝（与批注导出口径不同，见分域说明）。
 * - 末卷原样：条目与字节量不足一卷也不回填、不与他卷合并；末卷余量由末卷 [BackupShardRange]
 *   的字节合计与条目数直接表达，规划器不另造余量对象。
 * - 定序：卷内条目次序与输入列表一致；卷序号 1 起始、连续递增。
 */
object BackupShardPlanner {

    /**
     * 规划主入口：空序列闸 → 字节阈值闸 → 条数上限闸 → 负体积闸 → 贪心装卷。
     *
     * 任一闸不过即落对应 sealed 拒绝态，不再进入装卷分支；通过后产出区间首尾相接的卷清单。
     *
     * @param sizes 待备份条目尺寸序列（字节）；空列表落 [BackupShardPlanResult.EmptyInput]。
     * @param bytesLimit 单卷字节阈值；≤0 落 [BackupShardPlanResult.InvalidBytesLimit]。
     * @param maxEntriesPerVolume 单卷条目条数上限；≤0 落 [BackupShardPlanResult.InvalidEntriesPerVolumeLimit]。
     */
    fun plan(
        sizes: List<Long>,
        bytesLimit: Long = BackupShardLimits.DEFAULT_VOLUME_BYTES_LIMIT,
        maxEntriesPerVolume: Int = BackupShardLimits.DEFAULT_MAX_ENTRIES_PER_VOLUME,
    ): BackupShardPlanResult {
        if (sizes.isEmpty()) {
            return BackupShardPlanResult.EmptyInput("总条目为空：尺寸序列为空，无可分卷内容")
        }
        if (bytesLimit <= 0) {
            return BackupShardPlanResult.InvalidBytesLimit(
                reason = "单卷字节阈值非法：limit=$bytesLimit，必须为正整数",
                limit = bytesLimit,
            )
        }
        if (maxEntriesPerVolume <= 0) {
            return BackupShardPlanResult.InvalidEntriesPerVolumeLimit(
                reason = "单卷条目条数上限非法：limit=$maxEntriesPerVolume，必须为正整数",
                limit = maxEntriesPerVolume,
            )
        }
        val offending = sizes.indices.filter { sizes[it] < 0 }
        if (offending.isNotEmpty()) {
            return BackupShardPlanResult.InvalidEntrySize(
                reason = "条目大小为负：负体积不是合法条目，不按 0 静默兜底",
                offendingIndices = offending,
            )
        }

        val ranges = mutableListOf<BackupShardRange>()
        var startIndex = 0
        var byteTotal = 0L
        var entryCount = 0

        for (index in sizes.indices) {
            val size = sizes[index]
            val wouldOverflow = entryCount > 0 &&
                (byteTotal + size > bytesLimit || entryCount + 1 > maxEntriesPerVolume)
            if (wouldOverflow) {
                ranges += buildVolume(ranges.size + 1, startIndex, index, entryCount, byteTotal)
                startIndex = index
                byteTotal = 0L
                entryCount = 0
            }
            byteTotal += size
            entryCount += 1
        }
        if (entryCount > 0) {
            ranges += buildVolume(ranges.size + 1, startIndex, sizes.size, entryCount, byteTotal)
        }

        return BackupShardPlanResult.Planned(
            ranges = ranges,
            totalEntries = sizes.size,
            totalBytes = sizes.sum(),
        )
    }

    /**
     * 卷序判定：拿一卷清单（规划产物或外部回灌清单）核对 1 起始、连续、无重复。
     *
     * 判定顺序：重复卷号闸 → 非 1 起始闸 → 断号闸 → 定序；任一闸命中即返回对应 sealed 分支，
     * 不混报、不降级。空清单视为空方案，定序态承载空卷号表，卷序合法性由规划入口空序列闸兜底。
     */
    fun checkOrder(ranges: List<BackupShardRange>): BackupShardOrderState {
        val volumeNos = ranges.map { it.volumeNo }
        val duplicates = volumeNos
            .groupingBy { it }
            .eachCount()
            .filterValues { it > 1 }
            .keys
            .sorted()
        if (duplicates.isNotEmpty()) {
            return BackupShardOrderState.DuplicateVolume(
                reason = "卷号重复：同一卷号出现多次，卷清单不允许重复卷号",
                duplicates = duplicates,
            )
        }
        if (volumeNos.isEmpty()) {
            return BackupShardOrderState.Ordered(emptyList())
        }
        val first = volumeNos.first()
        if (first != 1) {
            return BackupShardOrderState.NotStartingAtOne(
                reason = "卷序非 1 起始：首卷号=$first，卷序号必须从 1 起编",
                firstVolumeNo = first,
            )
        }
        for (i in 1 until volumeNos.size) {
            val expected = volumeNos[i - 1] + 1
            val actual = volumeNos[i]
            if (actual != expected) {
                return BackupShardOrderState.HasGap(
                    reason = "卷序跳号：期望卷号 $expected，实收卷号 $actual",
                    expectedVolumeNo = expected,
                    actualVolumeNo = actual,
                )
            }
        }
        return BackupShardOrderState.Ordered(volumeNos)
    }

    /**
     * 单卷容量判定：逐卷核对条目条数是否超过上限；超限卷全部列入 [OffendingVolume]。
     *
     * @param ranges 受检卷清单。
     * @param maxEntriesPerVolume 生效的单卷条数上限；调用方须先经规划闸确认其为正。
     */
    fun verifyCapacity(
        ranges: List<BackupShardRange>,
        maxEntriesPerVolume: Int,
    ): BackupShardCapacityResult {
        val offending = ranges
            .filter { it.entryCount > maxEntriesPerVolume }
            .map { OffendingVolume(volumeNo = it.volumeNo, entryCount = it.entryCount, limit = maxEntriesPerVolume) }
        if (offending.isNotEmpty()) {
            return BackupShardCapacityResult.OverEntriesPerVolumeLimit(
                reason = "条目数超单卷上限：存在卷条目数超过 $maxEntriesPerVolume 条",
                offending = offending,
            )
        }
        return BackupShardCapacityResult.CapacityOk(volumeCount = ranges.size)
    }

    /** 组装一卷：序号 1 起始，区间 [startIndex, endIndexExclusive)，条目数与字节合计就地落定。 */
    private fun buildVolume(
        volumeNo: Int,
        startIndex: Int,
        endIndexExclusive: Int,
        entryCount: Int,
        byteTotal: Long,
    ): BackupShardRange = BackupShardRange(
        volumeNo = volumeNo,
        startIndex = startIndex,
        endIndexExclusive = endIndexExclusive,
        entryCount = entryCount,
        byteTotal = byteTotal,
    )
}
