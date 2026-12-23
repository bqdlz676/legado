package io.legado.app.core.map3ddeepen.heightfield

/**
 * 高度场采样计数画像：按留痕类别归集本轮采样命中了几条边界口径（纯 JVM 不可变快照）。
 *
 * 为什么计数与单次采样分开：采样是逐点纯函数，计数是帧级汇总；画面上只展示汇总，回查
 * 才翻单次留痕，两者解耦后计数重构不会动到采样口径。时间戳由调用方入参带入，本件不读
 * 系统时钟、不造随机数。
 *
 * @param sampled 本轮采样总次数。
 * @param fellBack 回落 0.0 的次数（坐标非有限 + 网格退化）。
 * @param clampedEdges 触发越界钳边的采样次数。
 * @param nonFiniteCoords 坐标非有限的采样次数；包含在 [fellBack] 内，单列便于排查输入。
 * @param recordedAtMs 画像生成时间戳（毫秒）；不允许为负。
 */
data class HeightFieldReport(
    val sampled: Int,
    val fellBack: Int,
    val clampedEdges: Int,
    val nonFiniteCoords: Int,
    val recordedAtMs: Long,
) {
    init {
        require(recordedAtMs >= 0) { "时间戳不得为负: $recordedAtMs" }
        require(sampled >= 0 && fellBack >= 0 && clampedEdges >= 0 && nonFiniteCoords >= 0) {
            "计数不得为负"
        }
    }

    companion object {

        /** 空基线：未发生任何采样；时间戳由入参带入。 */
        fun empty(nowMs: Long): HeightFieldReport =
            HeightFieldReport(sampled = 0, fellBack = 0, clampedEdges = 0, nonFiniteCoords = 0, recordedAtMs = nowMs)
    }

    /** 归集一次采样结果，返回新画像；原画像不被修改。 */
    fun record(sample: HeightFieldSampler.Sample): HeightFieldReport {
        var fellBack = this.fellBack
        var clamped = this.clampedEdges
        var nonFinite = this.nonFiniteCoords
        sample.traces.forEach { trace ->
            when (trace) {
                is HeightFieldTrace.CoordNonFinite -> {
                    fellBack += 1
                    nonFinite += 1
                }
                is HeightFieldTrace.DegenerateGrid -> fellBack += 1
                is HeightFieldTrace.ClampedToEdge -> clamped += 1
                // 建场期留痕（KnotReplaced / RaggedRowTrimmed）不计入采样计数。
                is HeightFieldTrace.KnotReplaced, is HeightFieldTrace.RaggedRowTrimmed -> Unit
            }
        }
        return copy(
            sampled = sampled + 1,
            fellBack = fellBack,
            clampedEdges = clamped,
            nonFiniteCoords = nonFinite,
        )
    }

    /** 批量归集：按给定顺序逐条 [record]，返回汇总画像。 */
    fun summarize(samples: List<HeightFieldSampler.Sample>, nowMs: Long): HeightFieldReport {
        var report = empty(nowMs)
        samples.forEach { report = report.record(it) }
        return report
    }
}
