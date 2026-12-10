package io.legado.app.core.host.ashpitblank

// 宿主件：只维护兜底状态与事件投递。六类异常输入全部走确定归一，
// 全程不抛异常、不返回 null；非法项替换为默认值，合法项原样保留。

/** 六种兜底宿主：把任意窑参规格归一为确定对象，并逐字段留痕。 */
class AshpitBlankHost {

    private var state: AshpitBlankState = AshpitBlankState.Idle

    private var resolvedCount: Int = 0
    private var validCount: Int = 0
    private var emptyBodyCount: Int = 0
    private var zeroDiameterCount: Int = 0
    private var negativeHeightCount: Int = 0
    private var allNanCount: Int = 0
    private var oversizedCount: Int = 0
    private var undersizedCount: Int = 0
    private var repairedFieldCount: Int = 0
    private var noticeCount: Int = 0
    private var warningCount: Int = 0
    private var severeCount: Int = 0

    /** 当前状态只读暴露；只回不可变状态机引用，外部拿不到对象去改写内部状态。 */
    fun state(): AshpitBlankState = state

    /** 事件入口：Resolve 走兜底归一、Reset 走复位；统一在此分派，避免外部直调私有归一口径。 */
    fun dispatch(event: AshpitBlankEvent): AshpitBlankState = when (event) {
        is AshpitBlankEvent.Resolve -> resolve(event.spec)
        AshpitBlankEvent.Reset -> reset()
    }

    /** 兜底入口：先分类再归一，任何入参都产出 Resolved 状态。 */
    private fun resolve(spec: AshpitBlankSpec): AshpitBlankState {
        val kind = classify(spec)
        val fallback = normalize(spec, kind)
        state = AshpitBlankState.Resolved(spec, fallback)
        resolvedCount += 1
        recordKind(kind)
        repairedFieldCount += fallback.repairedCount
        recordSeverity(fallback.severity)
        return state
    }

    /**
     * 分类顺序：先全 NaN，再三全零空窑，再口径缺失，再负窑高，
     * 然后极巨、极微，最后正常。
     * 为什么全 NaN 排最前：NaN 与任何值比较都为假，若先查量程会漏判，
     * 必须用 isNaN 单独拦住；全零空窑单独成类，避免被零口径类吞掉。
     */
    private fun classify(spec: AshpitBlankSpec): BlankKind {
        if (spec.diameterM.isNaN() && spec.heightM.isNaN() && spec.chargeTons.isNaN()) {
            return BlankKind.ALL_NAN
        }
        if (spec.diameterM == 0.0 && spec.heightM == 0.0 && spec.chargeTons == 0.0) {
            return BlankKind.EMPTY_BODY
        }
        if (spec.diameterM.isNaN() || spec.diameterM <= 0.0) {
            return BlankKind.ZERO_DIAMETER
        }
        if (spec.heightM.isNaN() || spec.heightM < 0.0) {
            return BlankKind.NEGATIVE_HEIGHT
        }
        if (spec.diameterM > AshpitBlankConst.MAX_DIAMETER_M ||
            spec.heightM > AshpitBlankConst.MAX_HEIGHT_M ||
            spec.chargeTons > AshpitBlankConst.MAX_CHARGE_TONS
        ) {
            return BlankKind.OVERSIZED
        }
        if (spec.diameterM < AshpitBlankConst.MIN_DIAMETER_M ||
            spec.heightM < AshpitBlankConst.MIN_HEIGHT_M ||
            spec.chargeTons < AshpitBlankConst.MIN_CHARGE_TONS
        ) {
            return BlankKind.UNDERSIZED
        }
        return BlankKind.VALID
    }

    /**
     * 归一：逐项判断是否落在量程内；越界或缺失项替换为默认值并留痕，
     * 合法项原样带回。分类只回答“属于哪类”，归一才负责给出可用数值，
     * 两者分开便于上层既看异常类型又看兜底结果。
     */
    private fun normalize(spec: AshpitBlankSpec, kind: BlankKind): AshpitBlankFallback {
        val diameterRepair = repairField(
            AshpitBlankConst.FIELD_DIAMETER,
            spec.diameterM,
            AshpitBlankConst.DEFAULT_DIAMETER_M
        ) { isDiameterUsable(it) }
        val heightRepair = repairField(
            AshpitBlankConst.FIELD_HEIGHT,
            spec.heightM,
            AshpitBlankConst.DEFAULT_HEIGHT_M
        ) { isHeightUsable(it) }
        val chargeRepair = repairField(
            AshpitBlankConst.FIELD_CHARGE,
            spec.chargeTons,
            AshpitBlankConst.DEFAULT_CHARGE_TONS
        ) { isChargeUsable(it) }
        // 留痕清单只收录实际被替换的字段；未替换字段不进 repairs。
        val repairs = listOf(diameterRepair, heightRepair, chargeRepair).filter { it.repaired }
        val repairedCount = repairs.size
        val severity = severityOf(kind)
        return AshpitBlankFallback(
            diameterM = diameterRepair.after,
            heightM = heightRepair.after,
            chargeTons = chargeRepair.after,
            kind = kind,
            severity = severity,
            repairedCount = repairedCount,
            repairs = repairs
        )
    }

    /** 单字段修复：可用则原值带回，不可用则换默认值；留痕记录原值与兜底值。 */
    private fun repairField(
        name: String,
        before: Double,
        default: Double,
        usable: (Double) -> Boolean
    ): FieldRepair {
        val repaired = !usable(before)
        val after = if (repaired) default else before
        return FieldRepair(field = name, before = before, after = after, repaired = repaired)
    }

    /** 严重度映射：整窑缺失或为空最严重，几何口径不成立为告警，单项偏离为提示。 */
    private fun severityOf(kind: BlankKind): Severity = when (kind) {
        BlankKind.VALID -> Severity.NORMAL
        BlankKind.OVERSIZED -> Severity.NOTICE
        BlankKind.UNDERSIZED -> Severity.NOTICE
        BlankKind.ZERO_DIAMETER -> Severity.WARNING
        BlankKind.NEGATIVE_HEIGHT -> Severity.WARNING
        BlankKind.EMPTY_BODY -> Severity.SEVERE
        BlankKind.ALL_NAN -> Severity.SEVERE
    }

    /** 口径可用：非 NaN 且在直径量程内。 */
    private fun isDiameterUsable(value: Double): Boolean {
        return !value.isNaN() &&
            value >= AshpitBlankConst.MIN_DIAMETER_M &&
            value <= AshpitBlankConst.MAX_DIAMETER_M
    }

    /** 高度可用：非 NaN 且在高度量程内；负值在此一并排除。 */
    private fun isHeightUsable(value: Double): Boolean {
        return !value.isNaN() &&
            value >= AshpitBlankConst.MIN_HEIGHT_M &&
            value <= AshpitBlankConst.MAX_HEIGHT_M
    }

    /** 装料可用：非 NaN 且在装料量程内；负值归极微并替换默认料。 */
    private fun isChargeUsable(value: Double): Boolean {
        return !value.isNaN() &&
            value >= AshpitBlankConst.MIN_CHARGE_TONS &&
            value <= AshpitBlankConst.MAX_CHARGE_TONS
    }

    /** 命中类别分账，便于统计六类兜底各自出现次数。 */
    private fun recordKind(kind: BlankKind) {
        when (kind) {
            BlankKind.VALID -> validCount += 1
            BlankKind.EMPTY_BODY -> emptyBodyCount += 1
            BlankKind.ZERO_DIAMETER -> zeroDiameterCount += 1
            BlankKind.NEGATIVE_HEIGHT -> negativeHeightCount += 1
            BlankKind.ALL_NAN -> allNanCount += 1
            BlankKind.OVERSIZED -> oversizedCount += 1
            BlankKind.UNDERSIZED -> undersizedCount += 1
        }
    }

    /** 严重度分账，便于观察兜底批次里告警与严重各占多少。 */
    private fun recordSeverity(severity: Severity) {
        when (severity) {
            Severity.NORMAL -> Unit
            Severity.NOTICE -> noticeCount += 1
            Severity.WARNING -> warningCount += 1
            Severity.SEVERE -> severeCount += 1
        }
    }

    /** 复位：状态回 Idle，计数清零；重复复位保持空态。 */
    private fun reset(): AshpitBlankState {
        state = AshpitBlankState.Idle
        resolvedCount = 0
        validCount = 0
        emptyBodyCount = 0
        zeroDiameterCount = 0
        negativeHeightCount = 0
        allNanCount = 0
        oversizedCount = 0
        undersizedCount = 0
        repairedFieldCount = 0
        noticeCount = 0
        warningCount = 0
        severeCount = 0
        return state
    }

    /** 产出当前统计快照；计数拷成不可变对象，之后再记录或复位都不改这份旧快照。 */
    fun snapshot(): AshpitBlankStats = AshpitBlankStats(
        resolvedCount = resolvedCount,
        validCount = validCount,
        emptyBodyCount = emptyBodyCount,
        zeroDiameterCount = zeroDiameterCount,
        negativeHeightCount = negativeHeightCount,
        allNanCount = allNanCount,
        oversizedCount = oversizedCount,
        undersizedCount = undersizedCount,
        repairedFieldCount = repairedFieldCount,
        noticeCount = noticeCount,
        warningCount = warningCount,
        severeCount = severeCount
    )
}
