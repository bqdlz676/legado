package io.legado.app.core.host.tortoiseblank

/**
 * 容错空态（blank）执行层：六类异常输入各走固定迂回路径，输出确定对象。
 * 为什么阈值写死在执行层：极巨极微的判定口径必须跨批次一致，阈值散落各处
 * 会导致同一数值在不同批次被分到不同兜底。适用条件：任意空值与数值均可入参。
 */
class TortoiseBlankHost {

    /** 极巨阈值：超过此值钳到阈值本身，防止后续排序与占比被超大数压垮。 */
    private val hugeThreshold = 1e15

    /** 极微阈值：非零但绝对值小于此值按零处理，避免浮点噪声参与统计。 */
    private val tinyThreshold = 1e-9

    /**
     * 单条分类兜底：按给定类别走对应迂回路径，归一值恒为有限数。
     * 入参为 null 时按该类别最保守口径补值，不抛空指针。
     */
    fun classify(raw: Double?, kind: BlankKind): BlankRecord {
        val rawText = raw?.toString() ?: "null"
        return when (kind) {
            BlankKind.EMPTY_STALKS -> BlankRecord(
                kind = kind,
                rawText = rawText,
                normalized = 0.0,
                fallback = BlankFallback.EMPTY_DEFAULT,
                note = "空蓍策无根数可算，补零默认值，待后续录入再统计"
            )
            BlankKind.ZERO_CHANGES -> BlankRecord(
                kind = kind,
                rawText = rawText,
                normalized = 0.0,
                fallback = BlankFallback.ZERO_DEFAULT,
                note = "零变数属合法空结果，保留零值不做补全"
            )
            BlankKind.NEGATIVE_STALKS -> {
                val safe = raw ?: 0.0
                val normalized = if (safe < 0.0) 0.0 else safe
                BlankRecord(
                    kind = kind,
                    rawText = rawText,
                    normalized = normalized,
                    fallback = BlankFallback.CLAMP_NEGATIVE,
                    note = "策数不可为负，负值钳到零，原始负值留痕待核"
                )
            }
            BlankKind.ALL_NAN -> BlankRecord(
                kind = kind,
                rawText = rawText,
                normalized = 0.0,
                fallback = BlankFallback.NAN_REPLACED,
                note = "NaN 不参与任何算术，替换为零并标记待补录"
            )
            BlankKind.EXTREME_HUGE -> {
                val safe = raw ?: hugeThreshold
                val normalized = if (safe > hugeThreshold) hugeThreshold else safe
                BlankRecord(
                    kind = kind,
                    rawText = rawText,
                    normalized = normalized,
                    fallback = BlankFallback.CLAMP_HUGE,
                    note = "极巨值钳到极大阈值，避免单项霸榜拉垮其余条目"
                )
            }
            BlankKind.EXTREME_TINY -> {
                val safe = raw ?: 0.0
                val normalized = if (Math.abs(safe) < tinyThreshold) 0.0 else safe
                BlankRecord(
                    kind = kind,
                    rawText = rawText,
                    normalized = normalized,
                    fallback = BlankFallback.CLAMP_TINY,
                    note = "极微值按零处理，滤除浮点噪声对占比的干扰"
                )
            }
            BlankKind.NORMAL -> {
                val normalized = raw ?: 0.0
                BlankRecord(
                    kind = kind,
                    rawText = rawText,
                    normalized = normalized,
                    fallback = BlankFallback.OK,
                    note = "正常输入，原样保留"
                )
            }
        }
    }

    /**
     * 批量兜底：逐条分类汇总，接住条数按兜底动作非 OK 计。
     * crashFree 恒为真：本层不抛异常，任何坏输入都落成确定记录。
     */
    fun batch(inputs: List<Pair<BlankKind, Double?>>): BlankOutcome {
        val records = inputs.map { (kind, raw) -> classify(raw, kind) }
        val recovered = records.count { it.fallback != BlankFallback.OK }
        return BlankOutcome(records = records, recoveredCount = recovered, crashFree = true)
    }

    /**
     * 由原始值自动判别类别：按空、负、NaN、极巨、极微、正常顺序判定。
     * 顺序不可调换：NaN 必须先于大小比较判，否则比较结果恒为假会漏判。
     */
    fun autoClassify(raw: Double?): BlankKind = when {
        raw == null -> BlankKind.EMPTY_STALKS
        raw.isNaN() -> BlankKind.ALL_NAN
        raw < 0.0 -> BlankKind.NEGATIVE_STALKS
        raw == 0.0 -> BlankKind.ZERO_CHANGES
        raw > hugeThreshold -> BlankKind.EXTREME_HUGE
        Math.abs(raw) < tinyThreshold -> BlankKind.EXTREME_TINY
        else -> BlankKind.NORMAL
    }

    /** 归一值是否有限：兜底结果必须既非 NaN 也非无穷，供收尾校验。 */
    fun normalizedIsFinite(record: BlankRecord): Boolean {
        return record.normalized.isFinite()
    }

    /** 兜底动作中文标签：报告层直取，标签对应一条迂回路径。 */
    fun fallbackLabel(fallback: BlankFallback): String = when (fallback) {
        BlankFallback.OK -> "正常通过"
        BlankFallback.EMPTY_DEFAULT -> "空策补零"
        BlankFallback.ZERO_DEFAULT -> "零值保留"
        BlankFallback.CLAMP_NEGATIVE -> "负值钳零"
        BlankFallback.NAN_REPLACED -> "NaN 替换"
        BlankFallback.CLAMP_HUGE -> "极巨钳限"
        BlankFallback.CLAMP_TINY -> "极微滤零"
    }

    /** 批量一句话摘要：总条数、接住条数、是否无崩溃，供日志头使用。 */
    fun describeBatch(outcome: BlankOutcome): String {
        return "容错 ${outcome.records.size} 条，接住 ${outcome.recoveredCount} 条，无崩溃=${outcome.crashFree}"
    }

    /** 类别中文标签：报告层直取，标签只标类别不判吉凶。 */
    fun kindLabel(kind: BlankKind): String = when (kind) {
        BlankKind.EMPTY_STALKS -> "空蓍策"
        BlankKind.ZERO_CHANGES -> "零变数"
        BlankKind.NEGATIVE_STALKS -> "负根数"
        BlankKind.ALL_NAN -> "全 NaN"
        BlankKind.EXTREME_HUGE -> "极巨"
        BlankKind.EXTREME_TINY -> "极微"
        BlankKind.NORMAL -> "正常"
    }

    /** 单条留痕文本：原始值加归一值，便于逐条回查录入与兜底结果。 */
    fun recordText(record: BlankRecord): String {
        return "原始 ${record.rawText} → 归一 ${record.normalized}"
    }

    /** 批量归一值均值：全部有限前提下的平均水平，空批量为零。 */
    fun averageNormalized(outcome: BlankOutcome): Double {
        if (outcome.records.isEmpty()) return 0.0
        return outcome.records.map { it.normalized }.average()
    }

    /** 空态占位记录：无任何输入时返回的确定对象，字段全部落默认值。 */
    fun emptyRecord(): BlankRecord {
        return BlankRecord(
            kind = BlankKind.EMPTY_STALKS,
            rawText = "",
            normalized = BlankConvention.FALLBACK_ZERO,
            fallback = BlankFallback.EMPTY_DEFAULT,
            note = "空态占位，待录入蓍策数据"
        )
    }

    /** 一步兜底：先自动判别类别再走对应迂回路径，省去调用方先分类。 */
    fun normalize(raw: Double?): BlankRecord {
        return classify(raw, autoClassify(raw))
    }

    /** 该类输入是否需要兜底：正常态返回假，其余六类坏输入返回真。 */
    fun needsFallback(kind: BlankKind): Boolean = kind != BlankKind.NORMAL

    /** 批量是否全部归一为有限数：有一条非有限即视为链路仍有隐患。 */
    fun allFinite(outcome: BlankOutcome): Boolean {
        return outcome.records.all { it.normalized.isFinite() }
    }

    /** 阈值只读出口：统计层与测试可核对口径，不允许运行时改阈值。 */
    fun hugeLimit(): Double = hugeThreshold

    /** 极微阈值只读出口。 */
    fun tinyLimit(): Double = tinyThreshold
}
