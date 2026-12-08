package io.legado.app.core.host.weaveblank

/**
 * Host：识别残缺输入并给出兜底对象。
 * 判定优先级写死：空采样 → 单点 → 零密度 → 张力 NaN → 极密 → 极疏 → 正常。
 * 顺序固定是为了让六类输入各归其位，测试按顺序逐条对照。
 */
class WeaveBlankHost {

    /** 极密上限：超过此密度视为采样失真；与 silkform 的密度上限取同一量级。 */
    private val denseMax = 1.0e6

    /** 极疏下限：低于此密度织纹已不可分辨，按空态兜底。 */
    private val sparseMin = 1.0e-3

    /**
     * 入口：无论输入多残缺，都返回非空的 [BlankOutcome]，不抛异常。
     * 为什么六类判定收口在本方法：判定优先级与中性兜底值只在此处固定，外部不就地改类别与兜底字段，
     * 保证同一输入重复归类结果一致，残缺帧也带回确定的中性值而不留脏参数。
     */
    fun inspect(sampleSize: Int, density: Double, tension: Double): BlankOutcome {
        when {
            sampleSize <= 0 -> return outcome(BlankKind.EMPTY)
            sampleSize == 1 -> return outcome(BlankKind.SINGLE)
            density.isNaN() || density == 0.0 -> return outcome(BlankKind.ZERO_DENSITY)
            tension.isNaN() -> return outcome(BlankKind.TENSION_NAN)
            density > denseMax -> return outcome(BlankKind.TOO_DENSE)
            density < sparseMin -> return outcome(BlankKind.TOO_SPARSE)
            else -> return normalOutcome(density, tension)
        }
    }

    /** 兜底结果：统一补回中性密度与中性张力，recovered 记为 true。 */
    private fun outcome(kind: BlankKind): BlankOutcome {
        return BlankOutcome(
            kind = kind,
            safeDensity = FALLBACK_DENSITY,
            safeTension = FALLBACK_TENSION,
            recovered = true,
            message = kind.note
        )
    }

    /** 正常结果：原值夹到合理区间后透传，recovered 为 false；不做兜底替换。 */
    private fun normalOutcome(density: Double, tension: Double): BlankOutcome {
        val safeDensity = density.coerceIn(sparseMin, denseMax)
        val safeTension = if (tension < 0.0) 0.0 else tension
        return BlankOutcome(
            kind = BlankKind.NORMAL,
            safeDensity = safeDensity,
            safeTension = safeTension,
            recovered = false,
            message = BlankKind.NORMAL.note
        )
    }

    /** 是否需要兜底：除 NORMAL 外都算残缺，供上层决定是否走空态占位渲染。 */
    fun needsFallback(outcome: BlankOutcome): Boolean {
        return outcome.kind != BlankKind.NORMAL
    }

    /** 残缺等级：空采样最重，单点与零密度中等，越界与缺失为轻微；正常为无碍。 */
    fun severityOf(kind: BlankKind): BlankSeverity {
        return when (kind) {
            BlankKind.EMPTY -> BlankSeverity.HEAVY
            BlankKind.SINGLE, BlankKind.ZERO_DENSITY -> BlankSeverity.MIDDLE
            BlankKind.TENSION_NAN, BlankKind.TOO_DENSE, BlankKind.TOO_SPARSE -> BlankSeverity.LIGHT
            BlankKind.NORMAL -> BlankSeverity.NONE
        }
    }

    /** 修复建议：按类别给出可执行的补样方向，供上层提示重试而不是静默吞掉空态。 */
    fun repairHint(kind: BlankKind): String {
        return when (kind) {
            BlankKind.EMPTY -> "重新采集经纬样本，至少保留两条以上"
            BlankKind.SINGLE -> "补充对向纱线，构成交织后再采样"
            BlankKind.ZERO_DENSITY -> "检查密度计数，排除零值漏记"
            BlankKind.TENSION_NAN -> "重新读取张力传感器，补回缺失张力"
            BlankKind.TOO_DENSE -> "降低采样密度到可织范围后重试"
            BlankKind.TOO_SPARSE -> "提高纱线密度，达到可分辨下限后重试"
            BlankKind.NORMAL -> "无需修复"
        }
    }

    /** 是否可自愈：轻微与中等残缺可用中性值补回；空采样无法本地补全，需重新采样。 */
    fun isRecoverable(kind: BlankKind): Boolean {
        return kind != BlankKind.EMPTY
    }

    /** 密度归类：把密度值映射到极疏 / 适中 / 极密三档，NaN 与零单独交给 inspect 判定。 */
    fun densityBand(density: Double): String {
        return when {
            density.isNaN() -> "缺失"
            density <= 0.0 -> "零密度"
            density < sparseMin -> "极疏"
            density > denseMax -> "极密"
            else -> "适中"
        }
    }

    /** 张力安全夹取：负值记零，NaN 记中性值，返回可直接参与渲染的有限张力。 */
    fun safeTension(tension: Double): Double {
        if (tension.isNaN()) return FALLBACK_TENSION
        return if (tension < 0.0) 0.0 else tension
    }

    /** 批量巡检：逐条 inspect，返回同长结果列表；输入残缺不会中断整批。 */
    fun inspectBatch(samples: List<BlankSample>): List<BlankOutcome> {
        return samples.map { sample ->
            inspect(sample.sampleSize, sample.density, sample.tension)
        }
    }

    /** 修复提示打包：把类别、建议与可自愈标志组成不可变对象，直接交给界面展示。 */
    fun hintOf(kind: BlankKind): BlankHint {
        return BlankHint(
            kind = kind,
            hint = repairHint(kind),
            recoverable = isRecoverable(kind)
        )
    }

    /** 等级权重：取残缺等级的数值分量，供汇总严重度打分，不取文案。 */
    fun severityWeight(kind: BlankKind): Int {
        return severityOf(kind).weight
    }

    /** 张力归类：NaN、负值、正常三态；负值按零张力处理，不再单独抛错。 */
    fun tensionBand(tension: Double): String {
        return when {
            tension.isNaN() -> "缺失"
            tension < 0.0 -> "松弛"
            else -> "正常"
        }
    }

    /** 样本量标签：零与负记空样本，一记单点，其余记多条，供空态说明取用。 */
    fun sampleLabel(sampleSize: Int): String {
        return when {
            sampleSize <= 0 -> "空样本"
            sampleSize == 1 -> "单点"
            else -> "多条"
        }
    }

    /** 中性兜底结果：在没有任何输入时给出统一占位，密度与张力都取中性值。 */
    fun neutralOutcome(): BlankOutcome {
        return BlankOutcome(
            kind = BlankKind.EMPTY,
            safeDensity = FALLBACK_DENSITY,
            safeTension = FALLBACK_TENSION,
            recovered = true,
            message = BlankKind.EMPTY.note
        )
    }

    companion object {
        /** 中性兜底值：取区间中点量级，既不偏密也不偏疏。 */
        const val FALLBACK_DENSITY = 0.5
        const val FALLBACK_TENSION = 0.5
    }
}

/** 批量巡检用的轻量输入条目：三个字段与单条 inspect 口径一致，不额外引入平台类型。 */
data class BlankSample(
    val sampleSize: Int,
    val density: Double,
    val tension: Double
)
