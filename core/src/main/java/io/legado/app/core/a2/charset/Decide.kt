package io.legado.app.core.a2.charset

/**
 * 编码综合决策（纯 JVM 内核，零平台依赖）。
 * 为什么三层汇流：BOM 是显式证据 → 字节统计是无 BOM 时的启发式 → 上层声明是兜底线索；
 * 优先级 BOM > 统计 > 声明。本件不自己算覆盖率（归 [Score]）、不自己认 BOM（归 [Bom]），
 * 只把两路结果按阈值收口成一个决策回执。
 *
 * 〔阈值口径〕[DEFAULT_THRESHOLD] 取 60：置信度 0..100，低于 60 表示不足六成字节能被同一套
 * 多字节规则吃成合法序列，GBK / BIG5 / UTF-8 之间区分不开；高于六成才认为规则模式站得住。
 * 不取 50 是因为 ASCII 样本三套规则都会满分，半数线挡不住「全是 ASCII 硬猜中文编码」；不取 80
 * 是因为真实正文混标点、数字、罕见字，合法率很难到八成，过严会把正常样本全打成低置信。
 */
object Decide {

    /** 采信阈值：置信度 ≥ 它才认为统计结论可直接采用；低于仍返回最优候选但标 [Decision.lowConfidence]。 */
    const val DEFAULT_THRESHOLD: Int = 60

    /** 结论依据三态：BOM 显式标记 / 字节统计 / 上层声明兜底。互斥。 */
    enum class Basis {

        /** 文件头 BOM 命中；编码以 BOM 为准，置信度记满分。 */
        BOM,

        /** 无 BOM，取字节统计排序第一的候选。 */
        SCORE,

        /** 统计区分不开且上层带声明，按声明兜底；无声明时退回统计首选。 */
        DECLARED,
    }

    /**
     * 决策回执（不可变纯数据）。
     * @param encoding 最终采用的编码名；低置信 / 兜底时仍给出最优候选，不返回空。
     * @param confidence 0..100；BOM 记 100，其余沿统计候选。
     * @param basis 结论依据三态。
     * @param lowConfidence 统计置信度低于阈值；true 时 [encoding] 仍是首选，但调用方应提示可手动改。
     * @param bomsConflict BOM 与上层声明冲突；冲突时编码仍以 BOM 为准。
     * @param noSample 空样本兜底；此时编码为 UTF-8，置信度记 0。
     * @param candidates 统计候选原样带回（降序）；BOM 命中或空样本时为空列表。
     */
    data class Decision(
        val encoding: String,
        val confidence: Int,
        val basis: Basis,
        val lowConfidence: Boolean,
        val bomsConflict: Boolean,
        val noSample: Boolean,
        val candidates: List<Score.Candidate>,
    )

    /**
     * 收口决策。
     * @param bytes 文件字节样本。
     * @param declared 上层声明编码（HTML meta / 配置）；空白视为未声明。
     * @param threshold 采信阈值；默认 [DEFAULT_THRESHOLD]，注入值越界时回落到默认阈值。
     */
    fun decide(bytes: ByteArray, declared: String? = null, threshold: Int = DEFAULT_THRESHOLD): Decision {
        val safeThreshold = if (threshold in 0..100) threshold else DEFAULT_THRESHOLD

        if (bytes.isEmpty()) {
            return Decision(
                encoding = Score.UTF8,
                confidence = 0,
                basis = Basis.DECLARED,
                lowConfidence = false,
                bomsConflict = false,
                noSample = true,
                candidates = emptyList(),
            )
        }

        val bom = Bom.detect(bytes, declared)
        if (bom.present) {
            return Decision(
                encoding = bom.encoding,
                confidence = 100,
                basis = Basis.BOM,
                lowConfidence = false,
                bomsConflict = bom.bomsConflict,
                noSample = false,
                candidates = emptyList(),
            )
        }

        val outcome = Score.score(bytes)
        if (outcome is Score.Outcome.NoSample) {
            return Decision(
                encoding = Score.UTF8,
                confidence = 0,
                basis = Basis.DECLARED,
                lowConfidence = false,
                bomsConflict = false,
                noSample = true,
                candidates = emptyList(),
            )
        }

        val scored = outcome as Score.Outcome.Scored
        val top = scored.candidates.first()
        val declaredName = declared?.trim().orEmpty()
        val lowConfidence = top.confidence < safeThreshold

        // 统计低于阈值且上层有声明：以声明兜底，依据记 DECLARED；无声明则仍回统计首选，依据记 SCORE。
        return if (lowConfidence && declaredName.isNotEmpty()) {
            Decision(
                encoding = declaredName.uppercase(),
                confidence = top.confidence,
                basis = Basis.DECLARED,
                lowConfidence = true,
                bomsConflict = false,
                noSample = false,
                candidates = scored.candidates,
            )
        } else {
            Decision(
                encoding = top.encoding,
                confidence = top.confidence,
                basis = Basis.SCORE,
                lowConfidence = lowConfidence,
                bomsConflict = false,
                noSample = false,
                candidates = scored.candidates,
            )
        }
    }
}
