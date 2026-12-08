package io.legado.app.core.host.willowweight

/**
 * 柳族双权重排序状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：枝长、枝径必须有限且 ≥0；K ∈ [1, branchCount]；任一不满足落 Failed（错误码 1/2），不抛异常。
 * 归一化按入参内最大值折到 0–1，避免长枝与粗径量纲压过彼此；得分 = 长权重×归一长 + 径权重×归一径；
 * 方案可切：长度为主 0.7/0.3，直径为主 0.3/0.7。排序按得分降序，同分按枝编号升序兜底，保证结果确定。
 * 贡献分解：长度/直径分量占比按各自加权分量除以得分；上榜占比按枝得分除以总分；总分退化时占比记 0。
 */
class WillowweightHost {

    /** 当前排序结论（不可变，外部只读）。 */
    var state: WeightResolution = WeightResolution(
        reason = WeightReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        scheme = WeightScheme.LENGTH_FIRST,
        branchCount = 0,
        requestedK = 0,
        topK = emptyList(),
        totalScore = 0.0,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: WeightStage = WeightStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: WeightMark = WeightMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: WillowweightStats = WillowweightStats.Empty
        private set

    private var lastBranches: List<WeightBranch> = emptyList()
    private var lastK: Int = 0
    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: WeightEvent): WeightResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is WeightEvent.Inspect -> onInspect(event)
            is WeightEvent.SwitchScheme -> onSwitch(event)
            WeightEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: WeightEvent.Inspect): WeightResolution {
        val branches = e.branches
        if (branches.isEmpty()) {
            // 空表：没有枝可排，榜为空并落 Empty；不抛异常、不返 null。
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = WeightMark.EMPTY
            lastHint = "willowweight-branches-empty"
            reasonCode = 0
            state = WeightResolution(
                reason = WeightReason.EMPTY,
                messageKey = "willowweight-branches-empty",
                adviceKey = "willowweight-advice-add-branches",
                resolved = false,
                scheme = e.scheme,
                branchCount = 0,
                requestedK = e.k,
                topK = emptyList(),
                totalScore = 0.0,
            )
            configured = true
            stage = WeightStage.Empty
            return state
        }
        if (branches.any { !it.length.isFinite() || !it.diameter.isFinite() || it.length < 0.0 || it.diameter < 0.0 }) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = WeightMark.INVALID
            lastHint = "willowweight-invalid-branch"
            reasonCode = CODE_INVALID_BRANCH
            stage = WeightStage.Failed
            return state
        }
        if (e.k < 1 || e.k > branches.size) {
            // 取头数越界：K 小于 1 无意义，大于枝数没有足够候选，统一非法收口。
            stats = stats.copy(kInvalidCount = stats.kInvalidCount + 1)
            lastMark = WeightMark.K_INVALID
            lastHint = "willowweight-k-invalid"
            reasonCode = CODE_K_INVALID
            stage = WeightStage.Failed
            return state
        }
        lastBranches = branches
        lastK = e.k
        state = rank(branches, e.k, e.scheme)
        configured = true
        stage = if (state.totalScore <= EPS) WeightStage.Degraded else WeightStage.Ready
        return state
    }

    private fun onSwitch(e: WeightEvent.SwitchScheme): WeightResolution {
        if (!configured || lastBranches.isEmpty()) {
            // 尚无入参就切方案：保持 Empty，避免拿空表造出一份无依据的榜。
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = WeightMark.EMPTY
            lastHint = "willowweight-branches-empty"
            reasonCode = 0
            stage = WeightStage.Empty
            return state
        }
        state = rank(lastBranches, lastK, e.scheme)
        stage = if (state.totalScore <= EPS) WeightStage.Degraded else WeightStage.Ready
        return state
    }

    /** 归一化、加权、排序与分解的主流程；纯函数式组装，便于逐字段核对。 */
    private fun rank(branches: List<WeightBranch>, k: Int, scheme: WeightScheme): WeightResolution {
        val maxLen = branches.maxOf { it.length }
        val maxDia = branches.maxOf { it.diameter }
        val wLen = if (scheme == WeightScheme.LENGTH_FIRST) LEN_WEIGHT_FIRST else LEN_WEIGHT_SWITCH
        val wDia = if (scheme == WeightScheme.LENGTH_FIRST) DIA_WEIGHT_FIRST else DIA_WEIGHT_SWITCH
        val scored = branches.map { b ->
            val nLen = if (maxLen > EPS) b.length / maxLen else 0.0
            val nDia = if (maxDia > EPS) b.diameter / maxDia else 0.0
            val lenPart = wLen * nLen
            val diaPart = wDia * nDia
            val score = round4(lenPart + diaPart)
            val lenPortion = if (score > EPS) round4(lenPart / score) else 0.0
            val diaPortion = if (score > EPS) round4(diaPart / score) else 0.0
            Triple(b, score, lenPart to diaPart)
        }
        val total = scored.sumOf { it.second }
        val ordered = scored.sortedWith(
            compareByDescending<Triple<WeightBranch, Double, Pair<Double, Double>>> { it.second }
                .thenBy { it.first.branchId },
        )
        val top = ordered.take(k).mapIndexed { index, entry ->
            val (b, score) = entry
            RankedBranch(
                branchId = b.branchId,
                length = b.length,
                diameter = b.diameter,
                rawScore = score,
                lengthPortion = if (score > EPS) round4(entry.third.first / score) else 0.0,
                diameterPortion = if (score > EPS) round4(entry.third.second / score) else 0.0,
                topShare = if (total > EPS) round4(score / total) else 0.0,
                rank = index + 1,
            )
        }
        val degraded = total <= EPS
        stats = stats.copy(
            readyCount = stats.readyCount + 1,
            rankedSeenTotal = stats.rankedSeenTotal + top.size,
        )
        lastMark = WeightMark.READY
        lastHint = ""
        reasonCode = 0
        return WeightResolution(
            reason = WeightReason.READY,
            messageKey = if (degraded) "willowweight-all-zero" else "willowweight-ready",
            adviceKey = "willowweight-advice-none",
            resolved = !degraded,
            scheme = scheme,
            branchCount = branches.size,
            requestedK = k,
            topK = top,
            totalScore = round4(total),
        )
    }

    private fun onReset(): WeightResolution {
        state = WeightResolution(
            reason = WeightReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            scheme = WeightScheme.LENGTH_FIRST,
            branchCount = 0,
            requestedK = 0,
            topK = emptyList(),
            totalScore = 0.0,
        )
        lastBranches = emptyList()
        lastK = 0
        configured = false
        stage = WeightStage.Empty
        reasonCode = 0
        lastMark = WeightMark.READY
        lastHint = ""
        return state
    }

    private fun round4(v: Double): Double = Math.round(v * 10000.0) / 10000.0

    companion object {
        const val CODE_INVALID_BRANCH = 1
        const val CODE_K_INVALID = 2
        const val LEN_WEIGHT_FIRST = 0.7
        const val DIA_WEIGHT_FIRST = 0.3
        const val LEN_WEIGHT_SWITCH = 0.3
        const val DIA_WEIGHT_SWITCH = 0.7
        const val EPS = 1e-9
    }
}
