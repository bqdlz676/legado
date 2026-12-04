package io.legado.app.core.text.layout.excerptstyle

/**
 * 单段引文的对账记录：规格、缩进结果、出处拆分结果与嵌套超限标记。
 * 统计件只读数、不复制正文；记录由上层装配，本件不做拆分与归一。
 *
 * @property spec 归一后的引文规格。
 * @property indent 缩进量算结果。
 * @property source 出处拆分结果。
 * @property tooManyLevels 该段嵌套层数超上限被压平的标记；来自 [NestResult.tooManyLevels]。
 * @property nestAssumed 嵌套字号不合规被降档兜底的标记；来自 [NestResult.assumed]。
 * @property nestInvalid 嵌套结果存在被兜底归一维度的标记；来自 [NestResult.invalid]。
 */
data class ExcerptRecord(
    val spec: QuoteSpec,
    val indent: IndentResult,
    val source: SourceSplit,
    val tooManyLevels: Boolean = false,
    val nestAssumed: Boolean = false,
    val nestInvalid: Boolean = false,
)

/**
 * 引文段级统计只读快照：段数、各留痕标记次数、缩进与层数均值极值、拆出出处的段数。
 * 纯计数器汇总，不回写记录；供自检与上层看板对账。
 */
data class ExcerptStats(
    val segmentCount: Int,
    val invalidCount: Int,
    val clampedCount: Int,
    val assumedCount: Int,
    val marksDroppedCount: Int,
    val tooDeepCount: Int,
    val noAttributionCount: Int,
    val partialAttributionCount: Int,
    val tooManyLevelsCount: Int,
    val averageIndentPx: Double,
    val maxIndentPx: Int,
    val attributedCount: Int,
    val averageNestedLevel: Double,
) {

    companion object {

        /** 空统计：全零、均值 0.0，避免 0 被误读成「第 0 段有内容」。 */
        val Empty: ExcerptStats = ExcerptStats(
            segmentCount = 0,
            invalidCount = 0,
            clampedCount = 0,
            assumedCount = 0,
            marksDroppedCount = 0,
            tooDeepCount = 0,
            noAttributionCount = 0,
            partialAttributionCount = 0,
            tooManyLevelsCount = 0,
            averageIndentPx = 0.0,
            maxIndentPx = 0,
            attributedCount = 0,
            averageNestedLevel = 0.0,
        )

        /** 单批汇总；各标记次数按记录逐项累加，均值按段数均分，空列表直出 [Empty]。 */
        fun ofMany(records: List<ExcerptRecord>): ExcerptStats {
            if (records.isEmpty()) return Empty

            var invalid = 0
            var clamped = 0
            var assumed = 0
            var marksDropped = 0
            var tooDeep = 0
            var noAttribution = 0
            var partialAttribution = 0
            var tooManyLevels = 0
            var attributed = 0
            var indentSum = 0
            var levelSum = 0
            var maxIndent = 0

            for (record in records) {
                if (record.spec.invalid || record.indent.invalid || record.nestInvalid) invalid += 1
                if (record.spec.clamped) clamped += 1
                if (record.spec.assumed || record.indent.assumed || record.nestAssumed) assumed += 1
                if (record.spec.marksDropped) marksDropped += 1
                if (record.indent.tooDeep) tooDeep += 1
                if (record.source.status == SourceStatus.NO_ATTRIBUTION) noAttribution += 1
                if (record.source.status == SourceStatus.PARTIAL_ATTRIBUTION) partialAttribution += 1
                if (record.tooManyLevels) tooManyLevels += 1
                if (record.source.attribution != null || record.source.work != null) attributed += 1

                indentSum += record.indent.indentPx
                levelSum += record.spec.nestedLevel
                maxIndent = maxOf(maxIndent, record.indent.indentPx)
            }

            val count = records.size
            return ExcerptStats(
                segmentCount = count,
                invalidCount = invalid,
                clampedCount = clamped,
                assumedCount = assumed,
                marksDroppedCount = marksDropped,
                tooDeepCount = tooDeep,
                noAttributionCount = noAttribution,
                partialAttributionCount = partialAttribution,
                tooManyLevelsCount = tooManyLevels,
                averageIndentPx = indentSum.toDouble() / count,
                maxIndentPx = maxIndent,
                attributedCount = attributed,
                averageNestedLevel = levelSum.toDouble() / count,
            )
        }
    }
}
