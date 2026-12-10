package io.legado.app.core.host.ashblank

/**
 * 空态兜底宿主：六种边界输入各自返回确定快照，字段全部有限、孔数非负，
 * 不产生 null、不抛异常。分类优先级写死，命中一档即出档，不再向后复核。
 */
class AshBlankHost {

    private var stats = AshBlankStats()

    /**
     * 解析一条输入并产出兜底快照。
     * 优先级：全 NaN → 极巨/无穷 → 极微 → 空容积/负孔径 → 零孔 → 负孔数 → 正常。
     * 为什么 NaN/无穷先判：它们参与比较会失真；要件缺失与量级后判，避免零值被极微分支抢先认领。
     */
    fun resolve(input: AshBlankInput): AshBlankSnapshot {
        val snapshot = when {
            AshBlankMath.anyNaN(input) -> allNan()
            AshBlankMath.anyHuge(input) -> huge(input)
            AshBlankMath.anyTiny(input) -> tiny(input)
            input.volume <= 0.0 || input.holeDiameter <= 0.0 -> emptyVolume(input)
            input.holeCount == 0.0 -> zeroHoles(input)
            input.holeCount < 0.0 -> negativeHoles(input)
            else -> normal(input)
        }
        stats = stats.record(snapshot)
        return snapshot
    }

    /** 便捷重载：以三个度量直接入参，免去组装 Input；分类与收敛口径与 Input 入口完全一致，避免两条链路分叉。 */
    fun resolve(volume: Double, holeDiameter: Double, holeCount: Double): AshBlankSnapshot {
        return resolve(AshBlankInput(volume, holeDiameter, holeCount))
    }

    /**
     * 批量兜底：逐条复用单条口径，返回顺序与入参一致。
     * 为什么保留批量入口：旧档批量回读时一次性过六类边界，不必循环进出统计。
     */
    fun resolveBatch(inputs: List<AshBlankInput>): List<AshBlankSnapshot> {
        return inputs.map { resolve(it) }
    }

    /** 全 NaN：三个度量全部回安全缺省，避免把 NaN 透进任何下游公式。 */
    private fun allNan(): AshBlankSnapshot = AshBlankSnapshot(
        volume = AshBlankConst.VOLUME_SAFE,
        holeDiameter = AshBlankConst.DIA_SAFE,
        holeCount = AshBlankConst.HOLES_SAFE,
        kind = AshBlankKind.ALL_NAN,
        errorCode = AshBlankError.FALLBACK_NAN,
        level = AshBlankMath.levelOf(AshBlankKind.ALL_NAN),
        note = AshBlankMath.describe(AshBlankKind.ALL_NAN)
    )

    /** 极巨或无穷：钳到安全大尺度，孔数收敛为缺省，远离双精度上溢区。 */
    private fun huge(input: AshBlankInput): AshBlankSnapshot {
        val safeVolume = if (input.volume.isFinite() && input.volume < AshBlankConst.HUGE_LIMIT) {
            input.volume
        } else {
            AshBlankConst.HUGE_CLAMP
        }
        val safeDia = if (input.holeDiameter.isFinite() && input.holeDiameter < AshBlankConst.HUGE_LIMIT) {
            input.holeDiameter
        } else {
            AshBlankConst.HUGE_CLAMP
        }
        return AshBlankSnapshot(
            volume = safeVolume,
            holeDiameter = safeDia,
            holeCount = AshBlankMath.clampHoles(input.holeCount),
            kind = AshBlankKind.HUGE,
            errorCode = AshBlankError.FALLBACK_HUGE,
            level = AshBlankMath.levelOf(AshBlankKind.HUGE),
            note = AshBlankMath.describe(AshBlankKind.HUGE)
        )
    }

    /** 极微：正值抬到下限，防止下溢成零；孔数正常收敛。 */
    private fun tiny(input: AshBlankInput): AshBlankSnapshot {
        val liftedVolume = liftTiny(input.volume)
        val liftedDia = liftTiny(input.holeDiameter)
        return AshBlankSnapshot(
            volume = liftedVolume,
            holeDiameter = liftedDia,
            holeCount = AshBlankMath.clampHoles(input.holeCount),
            kind = AshBlankKind.TINY,
            errorCode = AshBlankError.FALLBACK_TINY,
            level = AshBlankMath.levelOf(AshBlankKind.TINY),
            note = AshBlankMath.describe(AshBlankKind.TINY)
        )
    }

    private fun liftTiny(x: Double): Double {
        if (x.isFinite() && x > 0.0 && x < AshBlankConst.TINY_FLOOR) return AshBlankConst.TINY_FLOOR
        if (!x.isFinite() || x <= 0.0) return AshBlankConst.VOLUME_SAFE
        return x
    }

    /** 空容积或非正孔径：容积回缺省，孔径取有效部分否则回缺省，孔数收敛。 */
    private fun emptyVolume(input: AshBlankInput): AshBlankSnapshot {
        val safeDia = if (input.holeDiameter.isFinite() && input.holeDiameter > 0.0) {
            input.holeDiameter
        } else {
            AshBlankConst.DIA_SAFE
        }
        return AshBlankSnapshot(
            volume = AshBlankConst.VOLUME_SAFE,
            holeDiameter = safeDia,
            holeCount = AshBlankMath.clampHoles(input.holeCount),
            kind = AshBlankKind.EMPTY_VOLUME,
            errorCode = AshBlankError.FALLBACK_VOLUME,
            level = AshBlankMath.levelOf(AshBlankKind.EMPTY_VOLUME),
            note = AshBlankMath.describe(AshBlankKind.EMPTY_VOLUME)
        )
    }

    /** 零孔：保留炉体尺度，孔数记 0，由下游按无孔炉形处置。 */
    private fun zeroHoles(input: AshBlankInput): AshBlankSnapshot = AshBlankSnapshot(
        volume = input.volume,
        holeDiameter = input.holeDiameter,
        holeCount = 0,
        kind = AshBlankKind.ZERO_HOLES,
        errorCode = AshBlankError.FALLBACK_HOLES_ZERO,
        level = AshBlankMath.levelOf(AshBlankKind.ZERO_HOLES),
        note = AshBlankMath.describe(AshBlankKind.ZERO_HOLES)
    )

    /** 负孔数：孔数回缺省，炉体尺度保留；负数计数不允许透传。 */
    private fun negativeHoles(input: AshBlankInput): AshBlankSnapshot = AshBlankSnapshot(
        volume = input.volume,
        holeDiameter = input.holeDiameter,
        holeCount = AshBlankConst.HOLES_SAFE,
        kind = AshBlankKind.NEGATIVE_HOLES,
        errorCode = AshBlankError.FALLBACK_HOLES_NEG,
        level = AshBlankMath.levelOf(AshBlankKind.NEGATIVE_HOLES),
        note = AshBlankMath.describe(AshBlankKind.NEGATIVE_HOLES)
    )

    /** 正常档：原样保留，孔数收敛为非负整数。 */
    private fun normal(input: AshBlankInput): AshBlankSnapshot = AshBlankSnapshot(
        volume = input.volume,
        holeDiameter = input.holeDiameter,
        holeCount = AshBlankMath.clampHoles(input.holeCount),
        kind = AshBlankKind.NORMAL,
        errorCode = AshBlankError.OK,
        level = AshBlankMath.levelOf(AshBlankKind.NORMAL),
        note = AshBlankMath.describe(AshBlankKind.NORMAL)
    )

    /**
     * 读取当前统计快照；快照不随后续 resolve 变动。
     * 为什么只返回累计件：内部统计随 resolve 累加，外露可变引用会让接线侧误改累计口径。
     */
    fun snapshot(): AshBlankStats = stats

    /** 清空累计计数：回放到初始空台账便于新一轮批次对账；兜底阈值与安全缺省口径保持不变，只清计数不动规则。 */
    fun reset() {
        stats = AshBlankStats()
    }
}
