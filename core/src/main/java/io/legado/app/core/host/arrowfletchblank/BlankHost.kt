package io.legado.app.core.host.arrowfletchblank

/**
 * 脏输入兜底执行层（blank 包）。
 * 纯函数、无平台依赖；六种输入各走确定分支，返回非空对象，不抛异常、不留 null。
 */
class BlankHost {

    /**
     * 辨认脏输入类别并出兜底结果。
     * 路由优先级写死：NaN → 无穷 → 空弓臂 → 零弦长 → 负反曲 → 极巨 → 极微。
     * 先判 NaN/无穷是因为它们参与比较会失真；要件缺失（零弓臂/零弦长）先于量级判断，
     * 否则一个零弓臂会被极微分支抢先认领。
     */
    fun rescue(raw: BlankRaw): BlankOutcome {
        if (hasNaN(raw)) {
            return BlankOutcome(
                kind = BlankKind.ALL_NAN,
                status = BlankStatus.SAFE_DEFAULT,
                tensionKgf = defaultTension(),
                storedEnergyJ = defaultEnergy(),
                effectiveRangeM = defaultRange(),
                note = "入参含 NaN，无法运算，按安全默认器物出占位估算"
            )
        }
        if (hasInfinite(raw)) {
            return BlankOutcome(
                kind = BlankKind.HUGE_VALUE,
                status = BlankStatus.SAFE_DEFAULT,
                tensionKgf = defaultTension(),
                storedEnergyJ = defaultEnergy(),
                effectiveRangeM = defaultRange(),
                note = "入参含无穷量纲，按极巨失真处置，回退安全默认值"
            )
        }
        if (raw.limbLengthCm == 0.0) {
            return BlankOutcome(
                kind = BlankKind.EMPTY_LIMB,
                status = BlankStatus.REJECTED,
                tensionKgf = 0.0,
                storedEnergyJ = 0.0,
                effectiveRangeM = 0.0,
                note = "弓臂长为 0，要件缺失，只出注记不估算"
            )
        }
        if (raw.stringLengthCm == 0.0) {
            return BlankOutcome(
                kind = BlankKind.ZERO_STRING,
                status = BlankStatus.REJECTED,
                tensionKgf = 0.0,
                storedEnergyJ = 0.0,
                effectiveRangeM = 0.0,
                note = "弦长为 0，未上弦，只出注记不估算"
            )
        }
        if (raw.reflexCm < 0.0) {
            val patched = raw.copy(reflexCm = 0.0)
            val estimate = estimate(patched)
            return BlankOutcome(
                kind = BlankKind.NEGATIVE_REFLEX,
                status = BlankStatus.CLAMPED,
                tensionKgf = estimate.first,
                storedEnergyJ = estimate.second,
                effectiveRangeM = estimate.third,
                note = "反曲为负，夹回 0 后按顺直弓估算"
            )
        }
        if (anyHuge(raw)) {
            return BlankOutcome(
                kind = BlankKind.HUGE_VALUE,
                status = BlankStatus.CLAMPED,
                tensionKgf = defaultTension(),
                storedEnergyJ = defaultEnergy(),
                effectiveRangeM = defaultRange(),
                note = "数值超过极巨阈值，夹回安全默认器物量级"
            )
        }
        if (anyTiny(raw)) {
            return BlankOutcome(
                kind = BlankKind.TINY_VALUE,
                status = BlankStatus.CLAMPED,
                tensionKgf = defaultTension(),
                storedEnergyJ = defaultEnergy(),
                effectiveRangeM = defaultRange(),
                note = "数值低于极微阈值，测量不可见，回退安全默认值"
            )
        }
        // 无缺陷分支仅为兜底完整性：正常器物估算不走本包，这里按原值保守出一组占位值
        val safe = estimate(raw)
        return BlankOutcome(
            kind = BlankKind.EMPTY_LIMB,
            status = BlankStatus.SAFE_DEFAULT,
            tensionKgf = safe.first,
            storedEnergyJ = safe.second,
            effectiveRangeM = safe.third,
            note = "未命中六类脏输入，按原值保守估算"
        )
    }

    /** 批量兜底：顺序映射，保留原始条目次序便于对账 */
    fun rescueBatch(raws: List<BlankRaw>): List<BlankOutcome> {
        return raws.map { rescue(it) }
    }

    /**
     * 安全默认器物原件。兜底分支统一从这里取默认值，避免各分支各写一套常量；
     * 默认值集中在 [BlankSpec]，调口径只改一处。
     */
    fun defaultRaw(): BlankRaw {
        return BlankRaw(
            limbLengthCm = BlankSpec.DEFAULT_LIMB_CM,
            reflexCm = BlankSpec.DEFAULT_REFLEX_CM,
            stringLengthCm = BlankSpec.DEFAULT_STRING_CM
        )
    }

    /** 弓臂或弦长是否为零。反曲为 0 属合法顺直，不计入零值缺陷 */
    fun hasZeroLimbOrString(raw: BlankRaw): Boolean {
        return raw.limbLengthCm == 0.0 || raw.stringLengthCm == 0.0
    }

    /** 估算值是否有限：兜底输出必须可入台账，出现 NaN/无穷说明兜底链有漏 */
    fun estimateIsFinite(outcome: BlankOutcome): Boolean {
        return outcome.tensionKgf.isFinite() &&
            outcome.storedEnergyJ.isFinite() &&
            outcome.effectiveRangeM.isFinite()
    }

    /** NaN 探测：任一字段为 NaN 即命中；NaN 不等于自身，用 isNaN 判 */
    private fun hasNaN(raw: BlankRaw): Boolean {
        return raw.limbLengthCm.isNaN() || raw.reflexCm.isNaN() || raw.stringLengthCm.isNaN()
    }

    /** 无穷探测：正负无穷都按极巨失真处置，器物口径不接受无限量纲 */
    private fun hasInfinite(raw: BlankRaw): Boolean {
        return raw.limbLengthCm.isInfinite() || raw.reflexCm.isInfinite() || raw.stringLengthCm.isInfinite()
    }

    /** 极巨探测：有限值超过阈值即命中；无穷已在前面单独路由 */
    private fun anyHuge(raw: BlankRaw): Boolean {
        return listOf(raw.limbLengthCm, raw.reflexCm, raw.stringLengthCm).any { it > BlankSpec.HUGE_THRESHOLD }
    }

    /** 极微探测：大于 0 但低于阈值即命中；0 值已被空弓臂/零弦长分支领走 */
    private fun anyTiny(raw: BlankRaw): Boolean {
        return listOf(raw.limbLengthCm, raw.reflexCm, raw.stringLengthCm).any {
            it in Double.MIN_VALUE..BlankSpec.TINY_THRESHOLD
        }
    }

    /** 安全默认器物的张力占位值 */
    private fun defaultTension(): Double {
        return estimate(BlankRaw(BlankSpec.DEFAULT_LIMB_CM, BlankSpec.DEFAULT_REFLEX_CM, BlankSpec.DEFAULT_STRING_CM)).first
    }

    /** 安全默认器物的蓄能占位值 */
    private fun defaultEnergy(): Double {
        return estimate(BlankRaw(BlankSpec.DEFAULT_LIMB_CM, BlankSpec.DEFAULT_REFLEX_CM, BlankSpec.DEFAULT_STRING_CM)).second
    }

    /** 安全默认器物的射程占位值 */
    private fun defaultRange(): Double {
        return estimate(BlankRaw(BlankSpec.DEFAULT_LIMB_CM, BlankSpec.DEFAULT_REFLEX_CM, BlankSpec.DEFAULT_STRING_CM)).third
    }

    /**
     * 保守估算三元组（张力、蓄能、射程）。
     * 公式与 form 包同量级口径，本包自包含不跨包引用，避免兜底层反向依赖核算层。
     */
    private fun estimate(raw: BlankRaw): Triple<Double, Double, Double> {
        val ratio = clamp(raw.stringLengthCm / raw.limbLengthCm, 0.4, 1.2)
        val reflexBoost = 1.0 + raw.reflexCm / 30.0
        val tension = BlankSpec.TENSION_K * raw.limbLengthCm * reflexBoost * ratio
        val energy = BlankSpec.ENERGY_K * tension * (raw.limbLengthCm / 100.0)
        val range = clamp(BlankSpec.RANGE_K * tension * (1.0 + raw.reflexCm / 50.0), 0.0, BlankSpec.RANGE_MAX_M)
        return Triple(round3(tension), round3(energy), round3(range))
    }

    /** 通用夹取：越界截断，不外推 */
    private fun clamp(value: Double, low: Double, high: Double): Double {
        return when {
            value < low -> low
            value > high -> high
            else -> value
        }
    }

    /** 三位修约，与其余包注记口径一致 */
    private fun round3(value: Double): Double {
        return Math.round(value * 1000.0) / 1000.0
    }
}
