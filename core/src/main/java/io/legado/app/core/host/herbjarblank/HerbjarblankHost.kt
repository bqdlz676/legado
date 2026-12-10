package io.legado.app.core.host.herbjarblank

/**
 * 六种兜底宿主：纯函数分流，不持状态、不读时钟、不打日志。
 * 入参约定顺序：畦长、畦宽、株距；任何形状的入参都返回确定对象，不抛异常。
 */
class HerbjarblankHost(private val spec: BlankSpec = BlankSpec()) {

    /** 主入口：对一组原始尺寸参数做兜底分流，返回确定的兜底结果。
     * 分流按固定优先级逐级收口，同一份参数只归一类，避免一条脏数据在多个情形里重复计数。 */
    fun resolve(raw: List<Double>): BlankFallback = resolve(raw, spec)

    /** 带规格入口：上下限由 spec 注入，分流顺序不变。 */
    fun resolve(raw: List<Double>, spec: BlankSpec): BlankFallback {
        return when (detect(raw, spec)) {
            BlankKind.EMPTY_BED -> onEmptyBed(raw)
            BlankKind.ZERO_SPACING -> onZeroSpacing(raw)
            BlankKind.NEGATIVE_WIDTH -> onNegativeWidth(raw)
            BlankKind.ALL_NAN -> onAllNan(raw)
            BlankKind.OVERSIZE -> onOversize(raw)
            BlankKind.UNDERSIZE -> onUndersize(raw)
        }
    }

    /**
     * 情形识别：判定顺序固定为 空 → 含非有限 → 负值 → 零株距 → 超巨 → 极微。
     * 理由：先拦截最污染的 NaN/Inf，再按物理非法性逐级收窄；同一份参数只归一类，避免重复计数。
     * 第三项视为株距；参数齐备且落在合法区间时，本包不做测算，按空态交回上层正式流程。
     */
    fun detect(raw: List<Double>, spec: BlankSpec = this.spec): BlankKind {
        if (raw.isEmpty()) return BlankKind.EMPTY_BED
        if (raw.any { !it.isFinite() }) return BlankKind.ALL_NAN
        if (raw.any { it < 0.0 }) return BlankKind.NEGATIVE_WIDTH
        if (raw.size >= 3 && raw[2] == 0.0) return BlankKind.ZERO_SPACING
        if (raw.any { it > spec.maxDim }) return BlankKind.OVERSIZE
        if (raw.any { it < spec.minDim }) return BlankKind.UNDERSIZE
        return BlankKind.EMPTY_BED
    }

    /** 问题直取：把识别到的情形翻成问题记录；参数齐备时回落 null。 */
    fun issueOf(raw: List<Double>): BlankIssue? {
        val kind = detect(raw)
        if (kind == BlankKind.EMPTY_BED && raw.isNotEmpty()) return null
        val code = when (kind) {
            BlankKind.EMPTY_BED -> BlankErr.ERR_EMPTY
            BlankKind.ZERO_SPACING -> BlankErr.ERR_ZERO
            BlankKind.NEGATIVE_WIDTH -> BlankErr.ERR_NEGATIVE
            BlankKind.ALL_NAN -> BlankErr.ERR_NAN
            BlankKind.OVERSIZE -> BlankErr.ERR_OVER
            BlankKind.UNDERSIZE -> BlankErr.ERR_UNDER
        }
        return BlankIssue(kind, code, kind.label)
    }

    /**
     * 安全取值：非有限值或越界值回落 fallback；合法值原样返回。
     * 适用条件：上层从原始参数取数时统一走这里，禁止裸用 NaN/Inf。
     */
    fun safeDouble(value: Double, fallback: Double, spec: BlankSpec = this.spec): Double {
        if (!value.isFinite()) return fallback
        if (value > spec.maxDim || value < spec.minDim) return fallback
        return value
    }

    /** 安全取值列表：逐元素过滤污染与越界值，长度与入参一致，不丢位。 */
    fun safeList(raw: List<Double>, fallback: Double): List<Double> =
        raw.map { safeDouble(it, fallback) }

    /** 空圃畦：待补参数，不计已回落，安全数值回落零值。 */
    fun onEmptyBed(raw: List<Double>): BlankFallback = fallback(
        BlankKind.EMPTY_BED,
        false,
        BlankErr.ERR_EMPTY,
        "空圃畦：缺少畦面参数，待补录",
        raw,
    )

    /** 零株距：已回落安全零值，避免除零。 */
    fun onZeroSpacing(raw: List<Double>): BlankFallback = fallback(
        BlankKind.ZERO_SPACING,
        true,
        BlankErr.ERR_ZERO,
        "株距为零：已回落安全零值，避免除零",
        raw,
    )

    /** 负畦宽：已回落安全零值，负值不参与排布。 */
    fun onNegativeWidth(raw: List<Double>): BlankFallback = fallback(
        BlankKind.NEGATIVE_WIDTH,
        true,
        BlankErr.ERR_NEGATIVE,
        "畦宽为负：已回落安全零值，负值不参与排布",
        raw,
    )

    /** 全非有限：已回落安全零值，NaN/Inf 不进入下游计算。 */
    fun onAllNan(raw: List<Double>): BlankFallback = fallback(
        BlankKind.ALL_NAN,
        true,
        BlankErr.ERR_NAN,
        "参数含非有限值：已回落安全零值",
        raw,
    )

    /** 极巨超上限：已回落安全零值，超巨尺寸不参与排布。 */
    fun onOversize(raw: List<Double>): BlankFallback = fallback(
        BlankKind.OVERSIZE,
        true,
        BlankErr.ERR_OVER,
        "尺寸极巨超上限：已回落安全零值",
        raw,
    )

    /** 极微低于下限：已回落安全零值，未落地参数不产生植株数。 */
    fun onUndersize(raw: List<Double>): BlankFallback = fallback(
        BlankKind.UNDERSIZE,
        true,
        BlankErr.ERR_UNDER,
        "尺寸极微低于下限：已回落安全零值",
        raw,
    )

    /** 情形中文名直取：与目录同标签，避免各处手抄中文串。 */
    fun labelOf(kind: BlankKind): String = kind.label

    /** 原始参数位数量：空表为 0，供上层判断缺了几个尺寸位。 */
    fun rawSize(raw: List<Double>): Int = raw.size

    /** 目录覆盖自检：六类情形枚举齐全时为 true，新增情形需同步目录。 */
    fun allKindsKnown(): Boolean = BlankCatalog.ordered.size == BlankKind.values().size

    /** 情形总数：固定六类，供上层校验目录是否完整。 */
    fun kindCount(): Int = BlankCatalog.ordered.size

    /** 兜底结果是否已回落安全值，供上层分流待补与已回落区块。 */
    fun isRecovered(fallback: BlankFallback): Boolean = fallback.recovered

    /** 取兜底结果错误码，与情形目录对照使用。 */
    fun errorCodeOf(fallback: BlankFallback): Int = fallback.errorCode

    /** 批量兜底：保持入参顺序，逐条分流；单条异常形状不影响其余条。 */
    fun resolveAll(rows: List<List<Double>>): List<BlankFallback> =
        rows.map { resolve(it) }

    /** 动作入口：消费 sealed 动作并回结果列表；Reset 回空态单元素列表。 */
    fun apply(action: BlankAction): List<BlankFallback> = when (action) {
        is BlankAction.Resolve -> listOf(resolve(action.raw))
        is BlankAction.ResolveAll -> resolveAll(action.rows)
        BlankAction.Reset -> listOf(BlankFallback.unknown(emptyList()))
    }

    /** 兜底对象工厂：安全数值恒为零值，原始参数整体留存供复核。 */
    private fun fallback(
        kind: BlankKind,
        recovered: Boolean,
        code: Int,
        message: String,
        raw: List<Double>,
    ): BlankFallback = BlankFallback(
        kind = kind,
        recovered = recovered,
        errorCode = code,
        message = message,
        safePlantCount = 0L,
        safeUtilization = 0.0,
        rawSnapshot = raw,
    )
}
