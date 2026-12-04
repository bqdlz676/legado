package io.legado.app.core.a2.charset

/**
 * 编码嗅探统计快照（纯 JVM 内核，只读不可变）。
 * 为什么统计与决策分开：决策回执是单次结果，统计是跨多次嗅探的累计回显（哪个编码命中多、
 * 多少回低置信 / BOM 冲突 / 空样本、平均把握几成）。累计过程放在 [Recorder]，出账时落成
 * [Snapshot] 拷贝，外部拿不到可变状态，避免回显层改脏计数。
 */
object CharsetStats {

    /**
     * 只读统计快照（不可变纯数据）。
     * @param hitCount 计入的决策条数。
     * @param perEncoding 各编码命中次数（编码名 → 次数）；无记录为空表。
     * @param lowConfidenceCount 低置信决策条数。
     * @param bomsConflictCount BOM 与声明冲突条数。
     * @param noSampleCount 空样本兜底条数。
     * @param averageConfidence 平均置信度 0..100（取整）；无记录记 0，不除零。
     */
    data class Snapshot(
        val hitCount: Int,
        val perEncoding: Map<String, Int>,
        val lowConfidenceCount: Int,
        val bomsConflictCount: Int,
        val noSampleCount: Int,
        val averageConfidence: Int,
    )

    /** 全零口径：空批次出账用，禁在兜底之外猜一个平均把握。 */
    val Empty: Snapshot = Snapshot(
        hitCount = 0,
        perEncoding = emptyMap(),
        lowConfidenceCount = 0,
        bomsConflictCount = 0,
        noSampleCount = 0,
        averageConfidence = 0,
    )

    /**
     * 累计记录器：逐条吃 [Decide.Decision]，出账时拷成 [Snapshot]。
     * 为什么不用可变全局单例：会话级累计应可随一本书 / 一次导入独立起止，多份记录互不串账。
     */
    class Recorder {

        private var hits = 0
        private val perEncoding = HashMap<String, Int>()
        private var lowConfidence = 0
        private var bomsConflict = 0
        private var noSample = 0
        private var confidenceSum = 0

        /** 计入一条决策；同一条重复记录会重复计数，去重归调用方。 */
        fun record(decision: Decide.Decision) {
            hits++
            perEncoding[decision.encoding] = (perEncoding[decision.encoding] ?: 0) + 1
            if (decision.lowConfidence) lowConfidence++
            if (decision.bomsConflict) bomsConflict++
            if (decision.noSample) noSample++
            confidenceSum += decision.confidence.coerceIn(0, 100)
        }

        /** 出只读快照；平均置信度在无记录时记 0，避免除零出 NaN。 */
        fun snapshot(): Snapshot {
            val average = if (hits == 0) 0 else confidenceSum / hits
            return Snapshot(
                hitCount = hits,
                perEncoding = perEncoding.toMap(),
                lowConfidenceCount = lowConfidence,
                bomsConflictCount = bomsConflict,
                noSampleCount = noSample,
                averageConfidence = average,
            )
        }
    }
}
