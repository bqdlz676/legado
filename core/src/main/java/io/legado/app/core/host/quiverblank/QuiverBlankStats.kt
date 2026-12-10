package io.legado.app.core.host.quiverblank

/**
 * quiverblank 批次统计：在分档结果表上汇总桶位计数、正常数、回收数与异常条目数。
 * 纯函数聚合，重复调用结果一致；空表返回全零板，不返 null。
 */
object QuiverBlankStats {

    /** 汇总入口：逐条归桶，正常档单独计数，回收标记单独累加，异常条目数同步维护。 */
    fun tally(outcomes: List<BlankOutcome>): BlankStatsBoard {
        val byBucket = HashMap<BlankBucket, Int>()
        // 七档计数先初始化为零，避免空态下字典缺键导致上层取数判空。
        for (bucket in BlankBucket.values()) {
            byBucket[bucket] = 0
        }
        var okCount = 0
        var recoveredCount = 0
        var abnormalCount = 0
        for (outcome in outcomes) {
            byBucket[outcome.bucket] = (byBucket[outcome.bucket] ?: 0) + 1
            if (outcome.bucket == BlankBucket.OK) {
                okCount += 1
            } else {
                // 非 OK 条目一律计入异常；EMPTY 也在此列，但不计入回收数。
                abnormalCount += 1
            }
            if (outcome.recovered) {
                recoveredCount += 1
            }
        }
        return BlankStatsBoard(
            total = outcomes.size,
            okCount = okCount,
            recoveredCount = recoveredCount,
            abnormalCount = abnormalCount,
            byBucket = byBucket
        )
    }

    /** 回收率：经清洗回收的条目占总数之比；空表返回 0，避免除零。 */
    fun recoveredRate(board: BlankStatsBoard): Double {
        if (board.total == 0) return 0.0
        return board.recoveredCount.toDouble() / board.total
    }

    /** 异常率：非 OK 条目占总数之比；与回收率互补口径不同，EMPTY 计入异常。 */
    fun abnormalRate(board: BlankStatsBoard): Double {
        if (board.total == 0) return 0.0
        return board.abnormalCount.toDouble() / board.total
    }

    /** 桶位计数：指定桶位的条目数；字典缺键回落零。 */
    fun bucketCount(board: BlankStatsBoard, bucket: BlankBucket): Int {
        return board.byBucket[bucket] ?: 0
    }

    /** 桶位占比：指定桶位条目数占总数之比；空表返回 0。 */
    fun bucketShare(board: BlankStatsBoard, bucket: BlankBucket): Double {
        if (board.total == 0) return 0.0
        return bucketCount(board, bucket).toDouble() / board.total
    }

    /** 是否命中指定桶位：计数大于零即命中；供上层做分支展示。 */
    fun hasBucket(board: BlankStatsBoard, bucket: BlankBucket): Boolean {
        return bucketCount(board, bucket) > 0
    }

    /** 是否全正常：正常数等于总数且总数大于零；空表记为否，避免把空态当干净批次。 */
    fun allOk(board: BlankStatsBoard): Boolean {
        return board.total > 0 && board.okCount == board.total
    }

    /** 异常桶位数：非 OK 桶位中计数大于零的个数；用于一眼看出批次退化面。 */
    fun abnormalBucketCount(board: BlankStatsBoard): Int {
        var count = 0
        for (bucket in BlankBucket.values()) {
            if (bucket != BlankBucket.OK && (board.byBucket[bucket] ?: 0) > 0) {
                count += 1
            }
        }
        return count
    }

    /** 主导桶位：计数最高的桶位；全空返回 null，由上层决定展示文案。 */
    fun dominantBucket(board: BlankStatsBoard): BlankBucket? {
        var best: BlankBucket? = null
        var bestCount = 0
        for ((bucket, count) in board.byBucket) {
            if (count > bestCount) {
                best = bucket
                bestCount = count
            }
        }
        return best
    }

    /** 是否出现空甲片桶：列表级空态单独标记，与单条退化区分。 */
    fun emptyPresent(board: BlankStatsBoard): Boolean {
        return hasBucket(board, BlankBucket.EMPTY)
    }

    /** 可回收桶位表：按桶位序返回计数大于零且可回收的桶；EMPTY 与 OK 不入表。 */
    fun recoveredBuckets(board: BlankStatsBoard): List<BlankBucket> {
        val recovered = ArrayList<BlankBucket>()
        for (bucket in BlankBucket.values()) {
            if (QuiverBlankHost.isRecoverable(bucket) && bucketCount(board, bucket) > 0) {
                recovered.add(bucket)
            }
        }
        return recovered
    }

    /** 汇总标记串：全正常记 OK，否则取主导桶位中文名；不含随机量，重复调用一致。 */
    fun summaryTag(board: BlankStatsBoard): String {
        if (allOk(board)) return BlankBucket.OK.label
        return dominantBucket(board)?.label ?: BlankBucket.EMPTY.label
    }

    /** 正常率：OK 条目占总数之比；空表返回 0，与异常率互补。 */
    fun normalRate(board: BlankStatsBoard): Double {
        if (board.total == 0) return 0.0
        return board.okCount.toDouble() / board.total
    }

    /** 可回收桶位数：recoveredBuckets 的表长；供批次退化面的粗粒度核对。 */
    fun recoveredBucketCount(board: BlankStatsBoard): Int {
        return recoveredBuckets(board).size
    }
}
