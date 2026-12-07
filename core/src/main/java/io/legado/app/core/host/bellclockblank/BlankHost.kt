package io.legado.app.core.host.bellclockblank

/**
 * 兜底 Host：按固定优先级判定六类输入，产出字段完整的确定报告。
 * 判定顺序固定：空 → 全 NaN → 零流孔 → 负水位 → 极巨 → 极微 → 正常；
 * 前置分支先命中先返回，避免同一输入被多类标签重复覆盖。
 */
class BlankHost {

    /**
     * 解析一条兜底输入。
     * 适用条件：输入几何量可为 null；本函数不抛异常，不返回 null。
     */
    fun resolve(input: BlankInput): BlankReport {
        val kind = classify(input)
        val level = levelFor(kind)
        val (diameter, height, orifice) = sanitizeTriple(input)
        return BlankReport(
            kind = kind,
            level = level,
            code = kind.name,
            safeDiameter = diameter,
            safeHeight = height,
            safeOrifice = orifice,
            message = BlankAdviceBook.messageFor(kind),
            advice = BlankAdviceBook.adviceFor(kind)
        )
    }

    /**
     * 纯类别判定：只回兜底类别，不带安全值与文案。
     * 适用条件：上游只需要分流标签时复用本函数，避免重复实现优先级。
     */
    fun classify(input: BlankInput): BlankKind {
        // 第一优先级：三项全缺省，按空漏壶登记。
        if (BlankGuard.allAbsent(input)) return BlankKind.EMPTY_VESSEL

        // 第二优先级：非空但全为 NaN；NaN 不能与 0 或阈值比较，必须先于其余分支。
        if (BlankGuard.allNan(input)) return BlankKind.ALL_NAN

        // 第三优先级：流孔为零是泄流除零红线，单独成类。
        if (input.orifice != null && input.orifice == 0.0) return BlankKind.ZERO_ORIFICE

        // 第四优先级：负水位物理不成立。
        if (input.height != null && input.height < 0.0) return BlankKind.NEGATIVE_HEIGHT

        // 第四补：任一项 NaN/无穷都不能参与算术，一并归入非有限退化档，不漏网到正常。
        if (BlankGuard.anyNonFinite(input)) return BlankKind.ALL_NAN

        // 第五优先级：极巨值，安全值收到上限。
        if (BlankGuard.anyOversize(input)) return BlankKind.OVERSIZE

        // 第六优先级：极微正值，安全值托到下限。
        if (BlankGuard.anyTiny(input)) return BlankKind.TINY

        return BlankKind.NORMAL
    }

    /** 级别映射：前四类物理不成立记 DEGRADED，两类极值记 WATCH，正常记 NORMAL。 */
    fun levelFor(kind: BlankKind): BlankLevel = when (kind) {
        BlankKind.EMPTY_VESSEL,
        BlankKind.ZERO_ORIFICE,
        BlankKind.NEGATIVE_HEIGHT,
        BlankKind.ALL_NAN -> BlankLevel.DEGRADED

        BlankKind.OVERSIZE,
        BlankKind.TINY -> BlankLevel.WATCH

        BlankKind.NORMAL -> BlankLevel.NORMAL
    }

    /** 三项安全归一：null/NaN/无穷回缺省，负值回 0，极值回收上下限。 */
    fun sanitizeTriple(input: BlankInput): Triple<Double, Double, Double> = Triple(
        BlankGuard.sanitize(input.diameter, BlankBoundary.DEFAULT_DIAMETER),
        BlankGuard.sanitize(input.height, BlankBoundary.DEFAULT_HEIGHT),
        BlankGuard.sanitize(input.orifice, BlankBoundary.DEFAULT_ORIFICE)
    )

    /** 批量解析：逐条独立判定，单条异常不影响其余条目。 */
    fun resolveAll(inputs: List<BlankInput>): List<BlankReport> =
        inputs.map { resolve(it) }

    /** 字段在场标记：逐项记录几何量是否给出，便于展示还缺哪一项。 */
    fun presence(input: BlankInput): BlankPresence = BlankPresence(
        diameterPresent = input.diameter != null,
        heightPresent = input.height != null,
        orificePresent = input.orifice != null
    )

    /** 是否降级类别：DEGRADED 需要上游补录或修正后再入形制计算。 */
    fun isDegraded(kind: BlankKind): Boolean = levelFor(kind) == BlankLevel.DEGRADED

    /** 是否待复核类别：WATCH 可保留注记，但需人工确认单位与分辨力。 */
    fun isWatch(kind: BlankKind): Boolean = levelFor(kind) == BlankLevel.WATCH

    /** 类别中文名转写；文案单一来源在模型层登记。 */
    fun kindLabel(kind: BlankKind): String = BlankKindLabel.label(kind)

    /** 全部类别清单：六类兜底加正常，供上游遍历出档，不依赖枚举内部顺序假设。 */
    fun allKinds(): List<BlankKind> = BlankKind.entries.toList()

    /** 缺省器物三件套：返回缺省壶径、水位与孔径，供空漏壶快速取用。 */
    fun defaults(): Triple<Double, Double, Double> = Triple(
        BlankBoundary.DEFAULT_DIAMETER,
        BlankBoundary.DEFAULT_HEIGHT,
        BlankBoundary.DEFAULT_ORIFICE
    )

    /** 阈值快照入档：把本次判定用的上下限与缺省值打包返回，便于注记复核。 */
    fun thresholdSnapshot(): BlankThresholdSnapshot = BlankThresholdSnapshot(
        maxValue = BlankBoundary.MAX_VALUE,
        minValue = BlankBoundary.MIN_VALUE,
        defaultDiameter = BlankBoundary.DEFAULT_DIAMETER,
        defaultHeight = BlankBoundary.DEFAULT_HEIGHT,
        defaultOrifice = BlankBoundary.DEFAULT_ORIFICE
    )
}
