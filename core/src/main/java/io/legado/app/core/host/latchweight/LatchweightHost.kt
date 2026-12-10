package io.legado.app.core.host.latchweight

/**
 * 锁位排序权重状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：topK ≥1、每条簧片数与力矩 ≥0 合法，否则落 Failed；空批落 Empty。
 * 打分：片数、力矩分别除以批内最大值归一到 0..1（最大值为 0 时该项取 0，不做除零），
 * 再按方案权重合成簧片段与力矩段，两段相加为总分。排序按总分降序，同分按 id 升序，
 * 保证同一批次两次跑出的次序一致。nowMs 仅入参透传，不取系统时钟。
 */
class LatchweightHost {

    /** 当前排序结论（不可变，外部只读）。 */
    var state: WeightResolution = WeightResolution(
        resolved = false,
        messageKey = "",
        adviceKey = "",
        scheme = WeightScheme.BALANCED,
        topK = 0,
        totalEntries = 0,
        maxSpring = 0,
        maxTorque = 0,
        ranked = emptyList(),
        allScored = emptyList(),
        topScore = 0.0,
        floorScore = 0.0,
        averageScore = 0.0,
        schemeLabel = "",
        springWeightUsed = 0.0,
        torqueWeightUsed = 0.0,
    )
        private set

    /** 宿主显式三态：Ready / Empty / Failed。 */
    var stage: WeightStage = WeightStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: WeightMark = WeightMark.EMPTY_BATCH
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: LatchweightStats = LatchweightStats.Empty
        private set

    /**
     * 事件入口。
     * 为什么校验、归一与排序收口在本入口：topK 合法性、负片负力矩拦截、批内归一与同分次序只随本入口推进，
     * 外部不就地改打分口径，保证同一批次重复派发结论一致，复位只清结论而累计台账不清零。
     */
    fun dispatch(event: WeightEvent): WeightResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is WeightEvent.ScoreBatch -> onBatch(event)
            WeightEvent.Reset -> onReset()
        }
    }

    private fun onBatch(e: WeightEvent.ScoreBatch): WeightResolution {
        // topK 先判：小于 1 取不到名次，属非法入参，落 Failed 给错误码。
        if (e.topK < 1) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = WeightMark.INVALID
            lastHint = "latchweight-invalid-topk"
            reasonCode = CODE_INVALID_TOPK
            stage = WeightStage.Failed
            return state
        }
        // 逐条校验：负片数或负力矩没有形制意义，整批拒绝落 Failed。
        if (e.entries.any { it.springCount < 0 || it.torque < 0 }) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = WeightMark.INVALID
            lastHint = "latchweight-invalid-entry"
            reasonCode = CODE_INVALID_ENTRY
            stage = WeightStage.Failed
            return state
        }
        // 空批：没有可排的锁位，结论 ranked 为空表，落 Empty 而非报错。
        if (e.entries.isEmpty()) {
            stats = stats.copy(emptyBatchCount = stats.emptyBatchCount + 1)
            lastMark = WeightMark.EMPTY_BATCH
            lastHint = "latchweight-empty-batch"
            reasonCode = 0
            state = WeightResolution(
                resolved = false,
                messageKey = "latchweight-empty-batch",
                adviceKey = "latchweight-advice-add-entry",
                scheme = e.scheme,
                topK = e.topK,
                totalEntries = 0,
                maxSpring = 0,
                maxTorque = 0,
                ranked = emptyList(),
                allScored = emptyList(),
                topScore = 0.0,
                floorScore = 0.0,
                averageScore = 0.0,
                schemeLabel = e.scheme.label(),
                springWeightUsed = e.scheme.springWeight,
                torqueWeightUsed = e.scheme.torqueWeight,
            )
            stage = WeightStage.Empty
            return state
        }
        val maxSpring = e.entries.maxOf { it.springCount }
        val maxTorque = e.entries.maxOf { it.torque }
        val scheme = e.scheme
        // 逐条归一与分段：归一值乘方案权重得两段贡献，分段保留便于壳层展示来源。
        val scored = e.entries.map { entry ->
            val springNorm = if (maxSpring > 0) entry.springCount.toDouble() / maxSpring else 0.0
            val torqueNorm = if (maxTorque > 0) entry.torque.toDouble() / maxTorque else 0.0
            val springPart = scheme.springWeight * springNorm
            val torquePart = scheme.torqueWeight * torqueNorm
            val total = springPart + torquePart
            // 占比按总分摊；总分 0（两项归一都为 0）时记 0，不做除零。
            val springShare = if (total > 0) springPart / total else 0.0
            val torqueShare = if (total > 0) torquePart / total else 0.0
            WeightedEntry(
                id = entry.id,
                score = total,
                springPart = springPart,
                torquePart = torquePart,
                springShare = springShare,
                torqueShare = torqueShare,
                rank = 0,
                scheme = scheme,
            )
        }
        // 总分降序；同分按 id 升序兜底，避免哈希次序导致同输入两次排名漂移。
        val sorted = scored.sortedWith(
            compareByDescending<WeightedEntry> { it.score }.thenBy { it.id },
        )
        val allScored = sorted.mapIndexed { index, item -> item.copy(rank = index + 1) }
        val topN = if (e.topK > allScored.size) allScored.size else e.topK
        val ranked = allScored.take(topN)
        // 批次聚合：最高/最低/平均分供壳层看整体离散度；空批已在上游拦掉，这里仍留零值保护。
        val topScore = allScored.maxOfOrNull { it.score } ?: 0.0
        val floorScore = allScored.minOfOrNull { it.score } ?: 0.0
        val averageScore = if (allScored.isEmpty()) 0.0 else allScored.map { it.score }.average()
        // 总分归 0 的条目：片数与力矩在批内都排末位，单列计数供壳层识别无区分度条目。
        val zeroScoreCount = allScored.count { it.score == 0.0 }
        stats = stats.copy(
            readyCount = stats.readyCount + 1,
            rankedCount = stats.rankedCount + ranked.size,
            balancedCount = if (scheme == WeightScheme.BALANCED) stats.balancedCount + 1 else stats.balancedCount,
            torqueFirstCount = if (scheme == WeightScheme.TORQUE_FIRST) stats.torqueFirstCount + 1 else stats.torqueFirstCount,
            zeroScoreCount = stats.zeroScoreCount + zeroScoreCount,
        )
        lastMark = WeightMark.READY
        lastHint = ""
        reasonCode = 0
        state = WeightResolution(
            resolved = true,
            messageKey = "latchweight-ready",
            adviceKey = "latchweight-advice-none",
            scheme = scheme,
            topK = e.topK,
            totalEntries = e.entries.size,
            maxSpring = maxSpring,
            maxTorque = maxTorque,
            ranked = ranked,
            allScored = allScored,
            topScore = topScore,
            floorScore = floorScore,
            averageScore = averageScore,
            schemeLabel = scheme.label(),
            springWeightUsed = scheme.springWeight,
            torqueWeightUsed = scheme.torqueWeight,
        )
        stage = WeightStage.Ready
        return state
    }

    private fun onReset(): WeightResolution {
        state = WeightResolution(
            resolved = false,
            messageKey = "",
            adviceKey = "",
            scheme = WeightScheme.BALANCED,
            topK = 0,
            totalEntries = 0,
            maxSpring = 0,
            maxTorque = 0,
            ranked = emptyList(),
            allScored = emptyList(),
            topScore = 0.0,
            floorScore = 0.0,
            averageScore = 0.0,
            schemeLabel = "",
            springWeightUsed = 0.0,
            torqueWeightUsed = 0.0,
        )
        stage = WeightStage.Empty
        reasonCode = 0
        lastMark = WeightMark.EMPTY_BATCH
        lastHint = ""
        return state
    }

    companion object {
        const val CODE_INVALID_TOPK = 1
        const val CODE_INVALID_ENTRY = 2
    }
}
