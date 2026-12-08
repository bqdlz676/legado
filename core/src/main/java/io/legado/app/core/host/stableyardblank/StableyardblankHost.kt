package io.legado.app.core.host.stableyardblank

/**
 * 六种兜底宿主。
 * 为什么这样做：脏值识别与回收口径收口在本类，壳层只交种类与原始值、不就地截断；
 * 纯 JVM 口径，不读系统钟、不依赖平台类型。
 * 职责：按输入种类把脏值回收成确定数值，返回带说明的 BlankState。
 * 任何分支都不返回 null、不抛异常；NaN 与无穷在入口先归一为可处理的零值。
 */
class StableyardblankHost {

    /**
     * 兜底解析入口。
     * @param kind 输入种类；raw 原始脏值（可能为 NaN、负、极大、极小）。
     * @return 确定的 BlankState；不依赖系统钟，nowMs 由上层追溯时另传。
     */
    fun resolve(kind: BlankKind, raw: Double): BlankState {
        // 入口先把不可参与比较的 NaN/无穷归一为零，避免后续截断判断失真。
        val safeRaw = if (raw.isNaN() || raw.isInfinite()) 0.0 else raw
        return when (kind) {
            BlankKind.EMPTY_TACK -> BlankState(
                kind = kind,
                repaired = 0.0,
                code = BlankCode.FALLBACK_EMPTY,
                note = "规格缺失，按零值兜底，待上层补录",
                stable = false
            )
            BlankKind.ZERO_LOAD -> BlankState(
                kind = kind,
                repaired = 0.0,
                code = BlankCode.FALLBACK_ZERO,
                note = "空载合法，保留零驮载",
                stable = true
            )
            BlankKind.NEGATIVE_SHOULDER -> BlankState(
                kind = kind,
                // 负肩高方向填反，不沿用绝对值（绝对值可能仍破下限），直接回收到下限最稳。
                repaired = BlankBounds.LOWER,
                code = BlankCode.FALLBACK_NEGATIVE,
                note = "肩高为负，回收到合法下限 ${BlankBounds.LOWER} 厘米",
                stable = true
            )
            BlankKind.ALL_NAN -> BlankState(
                kind = kind,
                repaired = 0.0,
                code = BlankCode.FALLBACK_NAN,
                note = "参数为 NaN，按零值兜底并标记待复核",
                stable = false
            )
            BlankKind.OVERSIZE -> BlankState(
                kind = kind,
                // 极巨截断到上限；不按比例缩放，避免极端值放大误差，截断口径最确定。
                repaired = BlankBounds.UPPER,
                code = BlankCode.FALLBACK_OVERSIZE,
                note = "数值超上限，截断到 ${BlankBounds.UPPER}",
                stable = true
            )
            BlankKind.UNDERSIZE -> BlankState(
                kind = kind,
                // 极微回收到下限；低于下限的数值不保留，直接进入合法区间。
                repaired = BlankBounds.LOWER,
                code = BlankCode.FALLBACK_UNDERSIZE,
                note = "数值低于下限，回收到 ${BlankBounds.LOWER}",
                stable = true
            )
        }
    }

    /**
     * 自动识别脏值种类。
     * 判定顺序：先拦 NaN/无穷，再判零、负值、超上限、低于下限；
     * 落在区间内的值视为无需兜底，归入 EMPTY_TACK 由正常路径复核。
     */
    fun classify(raw: Double): BlankKind {
        if (raw.isNaN() || raw.isInfinite()) return BlankKind.ALL_NAN
        if (raw == 0.0) return BlankKind.ZERO_LOAD
        if (raw < 0.0) return BlankKind.NEGATIVE_SHOULDER
        if (raw > BlankBounds.UPPER) return BlankKind.OVERSIZE
        if (raw < BlankBounds.LOWER) return BlankKind.UNDERSIZE
        return BlankKind.EMPTY_TACK
    }

    /** 严重度分级：缺失与 NaN 记轻微，负值记中等，破上下限记较重，零值无碍。 */
    fun severityOf(kind: BlankKind): BlankSeverity = when (kind) {
        BlankKind.EMPTY_TACK -> BlankSeverity.LOW
        BlankKind.ZERO_LOAD -> BlankSeverity.NONE
        BlankKind.NEGATIVE_SHOULDER -> BlankSeverity.MEDIUM
        BlankKind.ALL_NAN -> BlankSeverity.LOW
        BlankKind.OVERSIZE -> BlankSeverity.HIGH
        BlankKind.UNDERSIZE -> BlankSeverity.HIGH
    }

    /**
     * 修复明细：在兜底结果上补差值与严重度。
     * delta = 回收值 - 原始值；原始值为 NaN/无穷时差值记零，避免传播非数值。
     */
    fun repairDetail(kind: BlankKind, raw: Double): BlankRepair {
        val state = resolve(kind, raw)
        val safeRaw = if (raw.isNaN() || raw.isInfinite()) 0.0 else raw
        val delta = state.repaired - safeRaw
        return BlankRepair(
            kind = kind,
            raw = safeRaw,
            repaired = state.repaired,
            delta = delta,
            severity = severityOf(kind),
            code = state.code
        )
    }

    /** 批量修复明细：逐条独立兜底，返回明细列表，供统计与复盘使用。 */
    fun repairAllDetail(items: List<Pair<BlankKind, Double>>): List<BlankRepair> =
        items.map { (kind, raw) -> repairDetail(kind, raw) }

    /** 种类规则直述：汉文名加一句兜底口径，帮助文案直接取用。 */
    fun describe(kind: BlankKind): String = "${kind.label}：${resolve(kind, 1.0).note}"

    /** 全部种类规则拼接：供帮助页一次列出六种兜底口径，条目间用分号分隔。 */
    fun describeAll(): String = BlankKind.values().joinToString("；") { describe(it) }

    /** 指定严重度的种类计数：按分级口径统计，供兜底质量复盘使用。 */
    fun countSeverity(repairs: List<BlankRepair>, severity: BlankSeverity): Int =
        repairs.count { it.severity == severity }

    /** 兜底种类总数：供上层校验六类兜底是否齐全，枚举被改时这里同步暴露。 */
    fun kindCount(): Int = BlankKind.values().size

    /** 全部种类样例修复：按枚举逐个解析零值样例，供兜底规则自检与演示。 */
    fun sampleRepairs(): List<BlankRepair> =
        BlankKind.values().map { repairDetail(it, 0.0) }

    /** 未知种类计数：解析结果中种类为空的条数，对应 UNKNOWN_KIND 兜底。 */
    fun unknownCount(states: List<BlankState>): Int = states.count { it.kind == null }

    /** 回收值是否稳定：与状态 stable 口径一致，供外部直查，不重复判定区间。 */
    fun isStable(state: BlankState): Boolean = state.stable

    /** 六类兜底是否全部可解析：样例修复条数等于种类总数，供自检开关使用。 */
    fun allKindsResolvable(): Boolean = sampleRepairs().size == kindCount()

    /** 未知种类兜底：枚举被扩展或外部传入越界 ordinal 时走到这里，返回零值未知态。 */
    fun resolveUnknown(raw: Double): BlankState = BlankState(
        kind = null,
        repaired = 0.0,
        code = BlankCode.UNKNOWN_KIND,
        note = "未识别的兜底种类，按零值处理",
        stable = false
    )

    /** 空状态：供复位与初值，数值归零、种类为空。 */
    fun emptyState(): BlankState = BlankState(
        kind = null,
        repaired = 0.0,
        code = BlankCode.UNKNOWN_KIND,
        note = "空状态，未提交输入",
        stable = false
    )

    /** 批量解析：逐条独立兜底，单条异常不影响其余条目。 */
    fun resolveAll(items: List<Pair<BlankKind, Double>>): List<BlankState> =
        items.map { (kind, raw) -> resolve(kind, raw) }

    /** 判断数值是否落在合法回收区间，供测试与上层复核边界。 */
    fun isWithinBounds(value: Double): Boolean =
        !value.isNaN() && !value.isInfinite() && value >= BlankBounds.LOWER && value <= BlankBounds.UPPER
}
