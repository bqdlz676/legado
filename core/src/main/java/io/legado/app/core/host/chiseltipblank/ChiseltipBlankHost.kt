package io.legado.app.core.host.chiseltipblank

import kotlin.math.max

/**
 * 六种兜底宿主：任何输入都解析出确定 Fallback，不返回 null、不抛异常。
 *
 * 判定优先级：NaN → 空砖面 → 零厚度 → 负密度 → 极巨 → 极微 → 正常。
 * NaN 必须最先：NaN 参与大小比较恒为 false，放后面会漏判；
 * 结构缺失（空面、零厚）优先于量值越界，因为前者连成形坯都不成立。
 */
class ChiseltipBlankHost {

    private var lastState: ChiseltipBlankState? = null

    private var resolveCalls: Int = 0
    private val degradedHits = mutableMapOf<ChiseltipBlankKind, Int>()

    /** 最近一次状态；未解析时返回 null 由外部兜底展示空态。 */
    fun state(): ChiseltipBlankState? = lastState

    /**
     * 主入口：分类 → 字段审计 → 归一 → 组装兜底对象；判定优先级与归一口径只此一处收口，
     * 审计侧不另立边界，保证同一坏字段在违例表与压界表里口径一致。
     * 归一保证输出的每个量都是有限、落在安全区间内的实数。
     */
    fun resolve(input: ChiseltipBlankInput): ChiseltipBlankFallback {
        val kind = classify(input)
        val audit = auditOf(input, kind)
        val normalized = normalize(input, kind)
        val salvage = salvageVolume(normalized)
        val fallback = ChiseltipBlankFallback(
            kind = kind,
            normalized = normalized,
            salvageVolumeCm3 = salvage,
            note = noteOf(kind),
            audit = audit
        )
        resolveCalls += 1
        if (kind == ChiseltipBlankKind.VALID) {
            lastState = ChiseltipBlankState.Ready(fallback)
        } else {
            degradedHits[kind] = (degradedHits[kind] ?: 0) + 1
            lastState = ChiseltipBlankState.Degraded(fallback)
        }
        return fallback
    }

    /** 按优先级判定类别；全部分支覆盖，不依赖抛异常兜底。 */
    private fun classify(input: ChiseltipBlankInput): ChiseltipBlankKind {
        if (input.widthCm.isNaN() || input.heightCm.isNaN() ||
            input.thicknessCm.isNaN() || input.density.isNaN()
        ) {
            return ChiseltipBlankKind.ALL_NAN
        }
        if (input.widthCm == 0.0 || input.heightCm == 0.0) {
            return ChiseltipBlankKind.EMPTY_SURFACE
        }
        if (input.thicknessCm == 0.0) {
            return ChiseltipBlankKind.ZERO_THICKNESS
        }
        if (input.density < BLANK_MIN_DENSITY) {
            return ChiseltipBlankKind.NEGATIVE_DENSITY
        }
        if (input.widthCm > BLANK_MAX_WIDTH_CM || input.heightCm > BLANK_MAX_HEIGHT_CM ||
            input.thicknessCm > BLANK_MAX_THICKNESS_CM || input.density > BLANK_MAX_DENSITY
        ) {
            return ChiseltipBlankKind.OVERSIZE
        }
        if (input.widthCm < BLANK_MIN_WIDTH_CM || input.heightCm < BLANK_MIN_HEIGHT_CM ||
            input.thicknessCm < BLANK_MIN_THICKNESS_CM || input.density < BLANK_MIN_DENSITY
        ) {
            return ChiseltipBlankKind.UNDERSIZE
        }
        return ChiseltipBlankKind.VALID
    }

    /** 逐字段归集违例清单；审计只报事实，不改值，改值交给归一。 */
    private fun auditOf(
        input: ChiseltipBlankInput,
        kind: ChiseltipBlankKind
    ): ChiseltipBlankAudit {
        val violated = mutableListOf<String>()
        when (kind) {
            ChiseltipBlankKind.ALL_NAN -> {
                if (input.widthCm.isNaN()) violated.add(BLANK_FIELD_WIDTH)
                if (input.heightCm.isNaN()) violated.add(BLANK_FIELD_HEIGHT)
                if (input.thicknessCm.isNaN()) violated.add(BLANK_FIELD_THICKNESS)
                if (input.density.isNaN()) violated.add(BLANK_FIELD_DENSITY)
            }
            ChiseltipBlankKind.EMPTY_SURFACE -> {
                if (input.widthCm == 0.0) violated.add(BLANK_FIELD_WIDTH)
                if (input.heightCm == 0.0) violated.add(BLANK_FIELD_HEIGHT)
            }
            ChiseltipBlankKind.ZERO_THICKNESS -> violated.add(BLANK_FIELD_THICKNESS)
            ChiseltipBlankKind.NEGATIVE_DENSITY -> violated.add(BLANK_FIELD_DENSITY)
            ChiseltipBlankKind.OVERSIZE -> {
                if (input.widthCm > BLANK_MAX_WIDTH_CM) violated.add(BLANK_FIELD_WIDTH)
                if (input.heightCm > BLANK_MAX_HEIGHT_CM) violated.add(BLANK_FIELD_HEIGHT)
                if (input.thicknessCm > BLANK_MAX_THICKNESS_CM) violated.add(BLANK_FIELD_THICKNESS)
                if (input.density > BLANK_MAX_DENSITY) violated.add(BLANK_FIELD_DENSITY)
            }
            ChiseltipBlankKind.UNDERSIZE -> {
                if (input.widthCm < BLANK_MIN_WIDTH_CM) violated.add(BLANK_FIELD_WIDTH)
                if (input.heightCm < BLANK_MIN_HEIGHT_CM) violated.add(BLANK_FIELD_HEIGHT)
                if (input.thicknessCm < BLANK_MIN_THICKNESS_CM) violated.add(BLANK_FIELD_THICKNESS)
                if (input.density < BLANK_MIN_DENSITY) violated.add(BLANK_FIELD_DENSITY)
            }
            ChiseltipBlankKind.VALID -> Unit
        }
        val clamped = mutableListOf<String>()
        if (input.widthCm.isNaN() || input.widthCm > BLANK_MAX_WIDTH_CM ||
            input.widthCm < BLANK_MIN_WIDTH_CM
        ) {
            clamped.add(BLANK_FIELD_WIDTH)
        }
        if (input.heightCm.isNaN() || input.heightCm > BLANK_MAX_HEIGHT_CM ||
            input.heightCm < BLANK_MIN_HEIGHT_CM
        ) {
            clamped.add(BLANK_FIELD_HEIGHT)
        }
        if (input.thicknessCm.isNaN() || input.thicknessCm > BLANK_MAX_THICKNESS_CM ||
            input.thicknessCm < BLANK_MIN_THICKNESS_CM
        ) {
            clamped.add(BLANK_FIELD_THICKNESS)
        }
        if (input.density.isNaN() || input.density > BLANK_MAX_DENSITY ||
            input.density < BLANK_MIN_DENSITY
        ) {
            clamped.add(BLANK_FIELD_DENSITY)
        }
        return ChiseltipBlankAudit(kind, violated, clamped)
    }

    /**
     * 归一：NaN 替安全下限，负值归零，超上限压到上限，不足下限抬到下限。
     * 归一后的值一定有限且在 [下限, 上限] 内，供后续保守估算使用。
     */
    private fun normalize(
        input: ChiseltipBlankInput,
        kind: ChiseltipBlankKind
    ): ChiseltipBlankInput {
        val w = clampWidth(input.widthCm)
        val h = clampHeight(input.heightCm)
        val t = clampThickness(input.thicknessCm)
        val d = clampDensity(input.density)
        // 空砖面归一后保留 0 宽/高：结构缺失不靠补值掩盖，估算量自然为 0。
        return if (kind == ChiseltipBlankKind.EMPTY_SURFACE) {
            input.copy(widthCm = 0.0, heightCm = 0.0, thicknessCm = t, density = d)
        } else {
            ChiseltipBlankInput(w, h, t, d)
        }
    }

    /** 宽归一：NaN 替下限，超上限压顶，不足下限抬底。 */
    private fun clampWidth(raw: Double): Double = when {
        raw.isNaN() -> BLANK_MIN_WIDTH_CM
        raw > BLANK_MAX_WIDTH_CM -> BLANK_MAX_WIDTH_CM
        raw < BLANK_MIN_WIDTH_CM -> BLANK_MIN_WIDTH_CM
        else -> raw
    }

    /** 高归一：口径同宽。 */
    private fun clampHeight(raw: Double): Double = when {
        raw.isNaN() -> BLANK_MIN_HEIGHT_CM
        raw > BLANK_MAX_HEIGHT_CM -> BLANK_MAX_HEIGHT_CM
        raw < BLANK_MIN_HEIGHT_CM -> BLANK_MIN_HEIGHT_CM
        else -> raw
    }

    /** 厚归一：口径同宽，下限为成坯最薄厚度。 */
    private fun clampThickness(raw: Double): Double = when {
        raw.isNaN() -> BLANK_MIN_THICKNESS_CM
        raw > BLANK_MAX_THICKNESS_CM -> BLANK_MAX_THICKNESS_CM
        raw < BLANK_MIN_THICKNESS_CM -> BLANK_MIN_THICKNESS_CM
        else -> raw
    }

    /** 密度归一：NaN 与负值归 0，超 1 压到 1。 */
    private fun clampDensity(raw: Double): Double = when {
        raw.isNaN() -> BLANK_MIN_DENSITY
        raw > BLANK_MAX_DENSITY -> BLANK_MAX_DENSITY
        raw < BLANK_MIN_DENSITY -> BLANK_MIN_DENSITY
        else -> raw
    }

    /** 保守可 salvage 量 = 归一面积 × 归一坯厚 × 归一密度；下限取 0，不为负。 */
    private fun salvageVolume(input: ChiseltipBlankInput): Double {
        val area = input.widthCm * input.heightCm
        val volume = area * input.thicknessCm * input.density
        return max(0.0, volume)
    }

    /** 类别到中文说明；兜底界面据此向用户解释被归一了什么。 */
    private fun noteOf(kind: ChiseltipBlankKind): String = when (kind) {
        ChiseltipBlankKind.EMPTY_SURFACE -> "砖面为空，按零面积兜底，不估剔料"
        ChiseltipBlankKind.ZERO_THICKNESS -> "坯厚为零，按不可成坯兜底"
        ChiseltipBlankKind.NEGATIVE_DENSITY -> "纹样密度为负，密度归零兜底"
        ChiseltipBlankKind.ALL_NAN -> "参数含非数值，替换为安全下限兜底"
        ChiseltipBlankKind.OVERSIZE -> "参数超上限，压到边界值兜底"
        ChiseltipBlankKind.UNDERSIZE -> "参数低于下限，抬到边界值兜底"
        ChiseltipBlankKind.VALID -> "参数合法，按原值估算"
    }

    /** 复位：清空最近结果与命中计数。 */
    fun reset() {
        resolveCalls = 0
        degradedHits.clear()
        lastState = null
    }

    /** 累计解析条数。 */
    fun resolveCallCount(): Int = resolveCalls

    /** 各类兜底命中次数只读快照。 */
    fun degradedHitMap(): Map<ChiseltipBlankKind, Int> = degradedHits.toMap()

    /** 最近一次兜底类别；未解析返回 null。 */
    fun currentKind(): ChiseltipBlankKind? = when (lastState) {
        is ChiseltipBlankState.Ready ->
            (lastState as ChiseltipBlankState.Ready).fallback.kind
        is ChiseltipBlankState.Degraded ->
            (lastState as ChiseltipBlankState.Degraded).fallback.kind
        null -> null
    }

    /** 最近一次字段审计；未解析返回 null。 */
    fun currentAudit(): ChiseltipBlankAudit? = when (lastState) {
        is ChiseltipBlankState.Ready ->
            (lastState as ChiseltipBlankState.Ready).fallback.audit
        is ChiseltipBlankState.Degraded ->
            (lastState as ChiseltipBlankState.Degraded).fallback.audit
        null -> null
    }
}
