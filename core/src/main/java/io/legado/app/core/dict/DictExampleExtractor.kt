package io.legado.app.core.dict

/**
 * 释义例句抽取纯 JVM 内核（A 段纯新增，只落本文件与对应单测）。
 *
 * 为什么存在：一条词条的释义正文常把训释与例句混排在一起，例句由封闭集引导符起头；
 * 本件把释义正文转为 [DictExampleResult] 三态结论：识别到引导符则逐条抽出、按出现顺序
 * 聚合，单句超长截断并回报截断位，条数超上限按序裁掉并回报总数；释义为空 / 超上限 /
 * 例句空串则整批拒绝、逐条带原因；无引导符落无例句态，不吐空列表让展示层自行猜。
 *
 * 〔口径〕
 * 1. 引导符封闭集见 [ExampleMarker]：`例：／例句：／例句·／→`；按原文做子串识别，
 *    同一起点最长写法优先；引导符后到行尾（或下一个引导符前）为一句；
 * 2. 多句按在释义中的出现顺序聚合，输出序号从 1 起、升序稳定排列，不依赖 hash 序；
 * 3. 单句超 [DictExampleLimits.MAX_EXAMPLE_LENGTH] 字 → 截断到上限前缀，标
 *    [DictExample.truncated]，原长与保留长度进事件留痕，不静默切尾；
 * 4. 例句超 [DictExampleLimits.MAX_EXAMPLE_COUNT] 条 → 按出现次序保留前 N 条，
 *    被裁条目进事件留痕，[DictExampleResult.Extracted.totalFound] 回报命中总数；
 * 5. 释义 `null` / 空串 / 全空白 → 拒绝（[ExampleOffense.Kind.EMPTY_DEFINITION]）；
 *    释义整段超 [DictExampleLimits.MAX_DEFINITION_LENGTH] → 拒绝
 *    （[ExampleOffense.Kind.DEFINITION_TOO_LONG]）；引导符后归一为空白 → 拒绝
 *    （[ExampleOffense.Kind.BLANK_EXAMPLE]）；
 * 6. 同一输入两次调用结论逐字段一致（幂等）；不联网、不读时钟、不持有可变状态，可并发调用。
 *
 * 〔分工边界〕本件只做释义文本内的例句识别、聚合与截断留痕；词性过滤在 [DictPosFilter]，
 * 义项档位排序与义项裁剪在 [DictSenseRanker]，缓存分域在 [DictCachePolicy]；本件不引用
 * 上述既有件的内部符号，不接查词链路与 ui 展示层。
 *
 * 纯函数、确定性：阈值集中在 [DictExampleLimits]，识别规则只认封闭集引导符。
 */
object DictExampleExtractor {

    /**
     * 抽取入口：把释义正文转为 sealed 结论。
     *
     * @param definition 释义正文；`null` 按空串处理，归一为空白走拒绝态
     * @return 三态之一：[DictExampleResult.Extracted] / [DictExampleResult.NoExample] /
     *         [DictExampleResult.Rejected]
     */
    fun extract(definition: String?): DictExampleResult {
        val raw = definition ?: ""

        // 闸一：释义为空。不猜默认例句，整批拒绝并带原因。
        if (raw.isBlank()) {
            return DictExampleResult.Rejected(
                reason = "释义为空：null / 空串 / 全空白，无文本可抽例句",
                offenses = listOf(
                    ExampleOffense(
                        kind = ExampleOffense.Kind.EMPTY_DEFINITION,
                        index = null,
                        marker = null,
                        reason = "释义长度 ${raw.length}，归一后为空白",
                    ),
                ),
            )
        }

        // 闸二：释义整段超上限。不静默截断，整批拒绝交上游核对脏数据。
        if (raw.length > DictExampleLimits.MAX_DEFINITION_LENGTH) {
            return DictExampleResult.Rejected(
                reason = "释义超上限：整段 ${raw.length} 字 > ${DictExampleLimits.MAX_DEFINITION_LENGTH} 字",
                offenses = listOf(
                    ExampleOffense(
                        kind = ExampleOffense.Kind.DEFINITION_TOO_LONG,
                        index = null,
                        marker = null,
                        reason = "释义长度 ${raw.length}，超上限 ${DictExampleLimits.MAX_DEFINITION_LENGTH} 字",
                    ),
                ),
            )
        }

        val hits = scanHits(raw)
        val submitted = DictExampleEvent.Submitted(
            definitionLength = raw.length,
            markerHits = hits.size,
        )

        // 闸三：无引导符。落无例句态，不挂空清单让展示层自行猜。
        if (hits.isEmpty()) {
            return DictExampleResult.NoExample(
                reason = "释义全文未出现封闭集内引导符（例：／例句：／例句·／→）",
                events = listOf(submitted),
            )
        }

        // 闸四：空白例句。任一引导符后归一为空白即整批拒绝，逐条留痕序号与引导符。
        val blankOffenses = hits.mapIndexedNotNull { position, hit ->
            if (hit.sentence.isBlank()) {
                ExampleOffense(
                    kind = ExampleOffense.Kind.BLANK_EXAMPLE,
                    index = position + 1,
                    marker = hit.marker,
                    reason = "引导符「${hit.marker.literal}」后为空白文本（原文 ${hit.sentence.length} 字符）",
                )
            } else {
                null
            }
        }
        if (blankOffenses.isNotEmpty()) {
            return DictExampleResult.Rejected(
                reason = "存在空白例句：${blankOffenses.size} 条引导符后无文本，整批拒绝",
                offenses = blankOffenses,
            )
        }

        // 单句归一与截断：去首尾空白；超长截到上限前缀，原长进留痕。
        val normalized = hits.mapIndexed { position, hit ->
            val text = hit.sentence.trim()
            if (text.length > DictExampleLimits.MAX_EXAMPLE_LENGTH) {
                NormalizedExample(
                    index = position + 1,
                    marker = hit.marker,
                    markerOffset = hit.markerOffset,
                    text = text.substring(0, DictExampleLimits.MAX_EXAMPLE_LENGTH),
                    truncated = true,
                    originalLength = text.length,
                )
            } else {
                NormalizedExample(
                    index = position + 1,
                    marker = hit.marker,
                    markerOffset = hit.markerOffset,
                    text = text,
                    truncated = false,
                    originalLength = text.length,
                )
            }
        }

        // 条数上限裁剪：按出现次序保留前 N 条，被裁条目进留痕，回报命中总数。
        val kept: List<NormalizedExample>
        val overflow: List<NormalizedExample>
        if (normalized.size > DictExampleLimits.MAX_EXAMPLE_COUNT) {
            kept = normalized.take(DictExampleLimits.MAX_EXAMPLE_COUNT)
            overflow = normalized.drop(DictExampleLimits.MAX_EXAMPLE_COUNT)
        } else {
            kept = normalized
            overflow = emptyList()
        }

        val events = mutableListOf<DictExampleEvent>(submitted)
        for (item in kept) {
            events += DictExampleEvent.Extracted(
                index = item.index,
                marker = item.marker,
                text = item.text,
            )
            if (item.truncated) {
                events += DictExampleEvent.SingleTruncated(
                    index = item.index,
                    originalLength = item.originalLength,
                    keptLength = item.text.length,
                )
            }
        }
        if (overflow.isNotEmpty()) {
            events += DictExampleEvent.CountOverflow(
                totalFound = normalized.size,
                keptCount = kept.size,
            )
        }

        val examples = kept.map {
            DictExample(
                index = it.index,
                text = it.text,
                marker = it.marker,
                truncated = it.truncated,
                markerOffset = it.markerOffset,
            )
        }

        return DictExampleResult.Extracted(
            examples = examples,
            keptCount = kept.size,
            totalFound = normalized.size,
            totalChars = examples.sumOf { it.text.length },
            overflowCount = overflow.size,
            events = events.toList(),
        )
    }

    /**
     * 逐行扫描引导符命中：行内从左到右取最早出现的引导符；一句取到下一个引导符前或行尾。
     * 跨行不拼接：引导符后到本行行尾为止，下一行重新起扫。
     */
    private fun scanHits(definition: String): List<Hit> {
        val hits = mutableListOf<Hit>()
        val lines = definition.split("\n")
        var lineOffset = 0
        for (line in lines) {
            var cursor = 0
            while (cursor < line.length) {
                val match = earliestMarker(line, cursor) ?: break
                val next = earliestMarker(line, match.end)
                val end = next?.start ?: line.length
                hits += Hit(
                    marker = match.marker,
                    markerOffset = lineOffset + match.start,
                    sentence = line.substring(match.end, end),
                )
                cursor = match.end
            }
            lineOffset += line.length + 1
        }
        return hits
    }

    /** 在 [line] 中从 [from] 起找最早出现的引导符；同一起点按最长写法优先；无命中返回 `null`。 */
    private fun earliestMarker(line: String, from: Int): MarkerMatch? {
        var best: MarkerMatch? = null
        for (marker in ExampleMarker.ordered()) {
            val pos = line.indexOf(marker.literal, from)
            if (pos < 0) continue
            val current = best
            if (current == null || pos < current.start ||
                (pos == current.start && marker.literal.length > current.marker.literal.length)
            ) {
                best = MarkerMatch(marker = marker, start = pos, end = pos + marker.literal.length)
            }
        }
        return best
    }

    /** 扫描命中的一条引导符：引导符、在原释义中的下标、其后到行尾的原始文本。 */
    private data class Hit(
        val marker: ExampleMarker,
        val markerOffset: Int,
        val sentence: String,
    )

    /** 引导符在一行内的匹配位置：起 / 止下标与命中写法。 */
    private data class MarkerMatch(
        val marker: ExampleMarker,
        val start: Int,
        val end: Int,
    )

    /** 归一 / 截断后的中间形态：仅本件内部使用，原始长度供截断留痕回源。 */
    private data class NormalizedExample(
        val index: Int,
        val marker: ExampleMarker,
        val markerOffset: Int,
        val text: String,
        val truncated: Boolean,
        val originalLength: Int,
    )
}
