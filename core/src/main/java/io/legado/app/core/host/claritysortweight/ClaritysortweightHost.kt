package io.legado.app.core.host.claritysortweight

/**
 * 双权重排序宿主。
 * 主线：条目进 → 逐条校验 → 工时归一化 → 加权打分与贡献分解 → 排序取 TopK。
 * 纯函数迁移器：同一份条目与方案重复调用结果一致，不持有跨调用可变外部状态。
 */
class ClaritysortweightHost {

    private val stats = ClaritysortweightStats()

    /** 只读累计计数快照；接线观测走这里。 */
    val snapshot: ClaritysortweightStats
        get() = stats

    /**
     * 按指定方案给条目打分排序并取前 K。
     * K 大于有效条目数时钳到全部有效条目；K 非正与空列表走结果级错误码，不抛异常。
     * 为什么收口在这一个入口：校验、工时归一化与双权重折算只此一处，外部只取 TopK 结果，
     * 避免接线侧各自复刻一套权重口径导致同票与占比漂移。
     */
    fun rank(items: List<WeightItem>, scheme: WeightScheme, k: Int): SortResult {
        stats.recordEvent()

        if (items.isEmpty()) {
            stats.recordRejected(true)
            return SortResult(
                WeightCode.ERR_EMPTY.code,
                "待排列表为空",
                scheme.label,
                emptyList(),
                emptyList(),
                0,
                k,
                0,
                false
            )
        }
        if (k <= 0) {
            stats.recordRejected(false)
            return SortResult(
                WeightCode.ERR_K.code,
                "K 必须为正整数",
                scheme.label,
                emptyList(),
                emptyList(),
                0,
                k,
                0,
                false
            )
        }

        val valid = mutableListOf<WeightItem>()
        val rejected = mutableListOf<RejectedItem>()
        for (item in items) {
            val reason = validate(item)
            if (reason == null) {
                valid.add(item)
            } else {
                rejected.add(RejectedItem(item.id, reason.label, reason.code))
            }
        }

        if (valid.isEmpty()) {
            stats.recordRejected(empty = false, rejectedItems = rejected.size)
            return SortResult(
                WeightCode.ERR_EMPTY.code,
                "无有效条目",
                scheme.label,
                emptyList(),
                rejected,
                0,
                k,
                0,
                false
            )
        }

        // 工时归一化基准：取有效条目中最大工时；最大工时落 0 分时，其余恒为满分。
        val hourMax = maxHours(valid)
        val scored = valid.map { score(it, scheme, hourMax) }
        val sorted = sortScored(scored)

        val clamped = k > sorted.size
        val servedK = if (clamped) sorted.size else k
        val topK = sorted.take(servedK)

        stats.recordValid(scheme, sorted.size, rejected.size, clamped)
        return SortResult(
            WeightCode.OK.code,
            "排序完成",
            scheme.label,
            topK,
            rejected,
            sorted.size,
            k,
            servedK,
            true
        )
    }

    /**
     * 条目校验：通透度先判有限性再判区间，工时同理；
     * 返回首个命中的原因，合格返回 null。
     */
    private fun validate(item: WeightItem): RejectReason? {
        if (!item.clarity.isFinite()) return RejectReason.CLARITY_NAN
        if (item.clarity < WeightBounds.CLARITY_MIN) return RejectReason.CLARITY_LOW
        if (item.clarity > WeightBounds.CLARITY_MAX) return RejectReason.CLARITY_HIGH
        if (!item.workHours.isFinite()) return RejectReason.HOURS_NAN
        if (item.workHours < WeightBounds.HOURS_MIN) return RejectReason.HOURS_NEG
        return null
    }

    /** 取有效条目中的最大工时；空列表回落 0，由调用方先判空。 */
    private fun maxHours(items: List<WeightItem>): Double {
        var peak = 0.0
        for (item in items) {
            if (item.workHours > peak) peak = item.workHours
        }
        return peak
    }

    /**
     * 单条打分：工时越少得分越高，hourScore 归一到 0–100；
     * 综合分 = 通透权重×通透度 + 工时权重×工时得分。
     * 两段占比以综合分为分母，综合分为 0 时落兜底 0，不做除零。
     */
    private fun score(item: WeightItem, scheme: WeightScheme, hourMax: Double): RankedItem {
        val hourScore = if (hourMax > 0.0) {
            100.0 * (1.0 - item.workHours / hourMax)
        } else {
            100.0
        }
        val clarityPart = scheme.wClarity * item.clarity
        val hourPart = scheme.wHour * hourScore
        val composite = clarityPart + hourPart
        val clarityShare = if (composite > 0.0) clarityPart / composite else WeightBounds.SHARE_FALLBACK
        val hourShare = if (composite > 0.0) hourPart / composite else WeightBounds.SHARE_FALLBACK
        return RankedItem(
            item.id,
            composite,
            clarityPart,
            hourPart,
            clarityShare,
            hourShare
        )
    }

    /**
     * 排序：综合分降序；同票按 id 升序兜底，保证并列结果确定可复现。
     * 相邻综合分相等即计一次同票兜底，供统计观测并列密度。
     */
    private fun sortScored(list: List<RankedItem>): List<RankedItem> {
        val out = list.sortedWith(
            compareByDescending<RankedItem> { it.composite }.thenBy { it.id }
        )
        for (i in 1 until out.size) {
            if (out[i].composite == out[i - 1].composite) {
                stats.recordTieBreak()
            }
        }
        return out
    }

    /**
     * 取条目贡献占比更高的一段；工时占比严格更高才归工时段，
     * 持平或通透占比更高归通透段，保证同票口径确定。
     */
    fun leadingSegment(item: RankedItem): String {
        stats.recordSegmentCall()
        return if (item.hourShare > item.clarityShare) "工时段" else "通透段"
    }

    /**
     * 校验单条分解占比之和是否落在容差内；供测试与接线对账。
     * 容差取自 WeightBounds.SHARE_EPSILON，不在方法内另立一份数值口径。
     */
    fun sharesBalanced(item: RankedItem): Boolean {
        val sum = item.clarityShare + item.hourShare
        return sum >= 1.0 - WeightBounds.SHARE_EPSILON &&
            sum <= 1.0 + WeightBounds.SHARE_EPSILON
    }

    /** 结果一句话摘要；拒入结果只回错误说明，不拼接 TopK 条目。 */
    fun describe(result: SortResult): String {
        if (!result.valid) {
            return "拒入：${result.message}"
        }
        return "${result.schemeLabel}方案，Top${result.servedK}，有效 ${result.totalValid} 条"
    }
}
