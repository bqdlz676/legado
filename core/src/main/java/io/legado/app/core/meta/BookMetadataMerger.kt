package io.legado.app.core.meta

/**
 * 书籍元数据「多源合并与冲突裁决」纯 JVM 内核件（零平台依赖）。
 *
 * 为什么归 core：多源元数据字段级（而非整源级）裁决，是不绑 Android、不读网络 / 时钟的
 * 纯规则；不 import `android.*`、`androidx.*` 与 `io.legado.app.ui.*`（纯度闸
 * `data_scripts/check-core-purity.py` 机械判红）。网络抓取、落库归接线层，本件只对已摘出的
 * 各源字段集合出封闭裁决结论。
 *
 * 〔裁决口径〕规格无逐字条文处数字均为兜底，理由写在对应常量 KDoc：字段级独立择优，无一源
 * 全胜；候选分 = 可信度权重 × 完整度 × 专项系数，并列按原序号、再按来源标识字典序决胜，
 * 单遍扫描可复现；简介长度达标前按长度加权，超长不截断只标记；作者 / 标签多值并集保序去重；
 * ISBN 校验位非法降权不剔除；出版年缺失 / 不可解析落未决，未来年降权保留，公元前与古籍年
 * 保留标记；残缺输入一律落封闭 [MergeOutcome] / [FieldValue] 分支，禁 `null`、禁抛异常、
 * 禁静默降级；纯函数，同输入同输出。
 */
object BookMetadataMerger {

    /** 来源可信度档位；权重兜底 High 3 / Medium 2 / Low 1，拉开梯度又不压垮字段系数。 */
    enum class Credibility(val weight: Int) { High(3), Medium(2), Low(1) }

    /** 字段裁决置信度：High 单候选或显著领先；Medium 多源接近；Low 并列冲突或赢家源 Low。 */
    enum class Confidence { High, Medium, Low }

    /** 落选候选留痕原因，可回源解释该候选为何没进合并结果。 */
    enum class DropReason {
        /** 分数低于胜者（含被专项系数降权后落选）。 */
        LowerScore,
        /** 归一后与胜者同值，重复去重留痕。 */
        DuplicateValue,
        /** ISBN 校验位不合法，降权后落选。 */
        InvalidChecksum,
        /** 出版年为未来年，降权后落选。 */
        FutureYear,
    }

    /** 简介达标长度（字）：兜底 120，覆盖完整梗概而不奖励灌水长文；短于此按比例给系数。 */
    const val DESC_IDEAL_LENGTH: Int = 120

    /** 简介硬上限（字）：兜底 2000，超过不截断不丢弃，仅在胜者备注标超限。 */
    const val DESC_HARD_MAX_LENGTH: Int = 2000

    /** ISBN 非法校验位分数系数：兜底 0.3，高可信非法件也压不过低可信合法件，不清零留待复核。 */
    const val ISBN_INVALID_FACTOR: Double = 0.3

    /** 未来年降权系数：兜底 0.5；未来年多为录入错年，保留原值但不压过正常年。 */
    const val FUTURE_YEAR_FACTOR: Double = 0.5

    /** 领先比值：胜者分 ≥ 次高分 × 该比值才记 High；兜底 1.5，留一档分差缓冲。 */
    const val LEAD_RATIO: Double = 1.5

    /** 并列容差：分差小于此值视为并列，置信度压 Low。 */
    private const val TIE_EPSILON: Double = 1e-9

    /** 古籍年下限：公元 1000 年以前（含公元前）标 [YearInfo.isAncient]，对应古籍题材边界。 */
    const val ANCIENT_YEAR_LIMIT: Int = 1000

    /** 多值拆分分隔符：顿号、逗号、斜杠、分号、间隔号与空白。 */
    private val AUTHOR_SPLIT_REGEX: Regex = Regex("[、,，/;；·\\s]+")

    /**
     * 单源元数据记录（不可变纯数据；裁决函数只读它）。空串与 `null` 同视为未填；
     * [sourceId] 同批内重复落 [MergeOutcome.DuplicateSourceId]；[author] 可含分隔符，
     * 合并时拆分去重；[isbn] 允许带连字符 / 空格，校验位本件自算；[coverUrl] 不做 URL 校验。
     */
    data class SourceRecord(
        val sourceId: String,
        val credibility: Credibility,
        val title: String? = null,
        val author: String? = null,
        val translator: String? = null,
        val publisher: String? = null,
        val year: String? = null,
        val isbn: String? = null,
        val pages: String? = null,
        val description: String? = null,
        val coverUrl: String? = null,
        val tags: List<String> = emptyList(),
    )

    /** 落选候选留痕：来源、原值、原因、当时分数，供接线层回源核对。 */
    data class DroppedCandidate(
        val sourceId: String,
        val raw: String,
        val reason: DropReason,
        val score: Double,
    )

    /** 单值字段胜者：取值、胜出源、置信度、落选留痕、可选备注（如简介超限）。 */
    data class FieldWinner<T>(
        val value: T,
        val sourceId: String,
        val sourceIndex: Int,
        val confidence: Confidence,
        val dropped: List<DroppedCandidate>,
        val note: String? = null,
    )

    /** 字段值封闭结果：已裁决 / 未决两态；未决带原因，不返 `null`。 */
    sealed class FieldValue<out T> {
        /** 已裁决：胜者见 [winner]。 */
        data class Resolved<T>(val winner: FieldWinner<T>) : FieldValue<T>()
        /** 未决：所有来源都未填或不可用，[reason] 说明缺哪一类。 */
        data class Unresolved(val reason: String) : FieldValue<Nothing>()
    }

    /** 出版年解析结果；[year] 为 `null` 表示不可解析；负数表示公元前。 */
    data class YearInfo(
        val raw: String,
        val year: Int?,
        val isBc: Boolean,
        val isAncient: Boolean,
        val isFuture: Boolean,
        val parseState: YearParseState,
    )

    /** 年解析状态：可解析 / 不可解析 / 缺失。 */
    enum class YearParseState { PARSED, UNPARSEABLE, MISSING }

    /** ISBN 解析结果；[format] 为 [IsbnFormat.UNKNOWN] 时 [valid] 恒 false。 */
    data class IsbnInfo(
        val raw: String,
        val normalized: String,
        val format: IsbnFormat,
        val valid: Boolean,
    )

    /** ISBN 形态：10 位 / 13 位 / 无法识别。 */
    enum class IsbnFormat { ISBN10, ISBN13, UNKNOWN }

    /** 页数解析结果；[pageCount] 为 `null` 表示非纯数字不可解析，原文仍保留。 */
    data class PagesInfo(val raw: String, val pageCount: Int?, val parseable: Boolean)

    /** 多值合并条目：值与首次贡献该值的来源。 */
    data class MergedEntry(val name: String, val sourceId: String)

    /** 多值字段结果：合并条目、置信度、贡献过新值的来源、重复 / 空源留痕。 */
    data class ListFieldValue(
        val entries: List<MergedEntry>,
        val confidence: Confidence,
        val contributors: List<String>,
        val dropped: List<DroppedCandidate>,
    )

    /** 合并后的整书元数据；每个字段独立成态，互不牵连。 */
    data class MergedMetadata(
        val title: FieldValue<String>,
        val author: ListFieldValue,
        val translator: FieldValue<String>,
        val publisher: FieldValue<String>,
        val year: FieldValue<YearInfo>,
        val isbn: FieldValue<IsbnInfo>,
        val pages: FieldValue<PagesInfo>,
        val description: FieldValue<String>,
        val coverUrl: FieldValue<String>,
        val tags: ListFieldValue,
    )

    /** 合并裁决封闭结果：成功 / 零来源 / 来源标识重复三态，穷尽无遗漏，禁抛异常。 */
    sealed class MergeOutcome {
        /** 成功：合并结果见 [metadata]（含全字段空的合法空书，各字段落未决态）。 */
        data class Success(val metadata: MergedMetadata) : MergeOutcome()
        /** 零来源：入参列表为空，无可裁决对象。 */
        data class EmptyInput(val reason: String) : MergeOutcome()
        /** 来源标识重复：无法按源回源，整批拒绝交接线层先去重。 */
        data class DuplicateSourceId(val duplicatedIds: List<String>, val reason: String) : MergeOutcome()
    }

    /** 内部候选：单值字段择优中间态；分数、原序号、归一值齐全，决胜与留痕都从它派生。 */
    private data class Candidate(
        val sourceIndex: Int,
        val sourceId: String,
        val credibility: Credibility,
        val raw: String,
        val normalized: String,
        val score: Double,
    )

    /** 单值字段择优结果：胜者、置信度、落选留痕；无候选时为 `null`。 */
    private data class ScalarPick(
        val winner: Candidate,
        val confidence: Confidence,
        val dropped: List<DroppedCandidate>,
    )

    /**
     * 多源合并主入口。纯函数：不读网络 / 存储、不改入参；同入参两次调用结论逐字段一致。
     *
     * @param sources 各源记录；顺序即原序号，并列时先出现者优先。
     * @param referenceYear 判定未来年的参照公元年（如 2026）；本件不读时钟，由接线层传入。
     */
    fun merge(sources: List<SourceRecord>, referenceYear: Int): MergeOutcome {
        if (sources.isEmpty()) {
            return MergeOutcome.EmptyInput("来源列表为空，无可裁决的元数据对象")
        }

        val duplicatedIds = sources.groupingBy { it.sourceId }.eachCount()
            .filterValues { it > 1 }.keys.sorted()
        if (duplicatedIds.isNotEmpty()) {
            return MergeOutcome.DuplicateSourceId(
                duplicatedIds = duplicatedIds,
                reason = "来源标识重复：$duplicatedIds；请接线层先按源去重再合并",
            )
        }

        val title = pickScalar(sources, extract = { it.title })
            ?.toFieldValue { c -> c.normalized }
            ?: FieldValue.Unresolved("标题无有效候选")
        val translator = pickScalar(sources, extract = { it.translator })
            ?.toFieldValue { c -> c.normalized }
            ?: FieldValue.Unresolved("译者无有效候选")
        val publisher = pickScalar(sources, extract = { it.publisher })
            ?.toFieldValue { c -> c.normalized }
            ?: FieldValue.Unresolved("出版社无有效候选")
        val coverUrl = pickScalar(sources, extract = { it.coverUrl })
            ?.toFieldValue { c -> c.normalized }
            ?: FieldValue.Unresolved("封面地址无有效候选")

        val yearPick = pickScalar(
            sources,
            extract = { it.year },
            factor = { _, raw -> if (parseYear(raw, referenceYear).isFuture) FUTURE_YEAR_FACTOR else 1.0 },
            reasonOf = { c ->
                if (parseYear(c.raw, referenceYear).isFuture) DropReason.FutureYear else DropReason.LowerScore
            },
        )
        val year = yearPick?.toFieldValue { c -> parseYear(c.raw, referenceYear) }
            ?: FieldValue.Unresolved("出版年无有效候选")

        val isbnPick = pickScalar(
            sources,
            extract = { it.isbn },
            factor = { _, raw -> if (analyzeIsbn(raw).valid) 1.0 else ISBN_INVALID_FACTOR },
            reasonOf = { c ->
                if (!analyzeIsbn(c.raw).valid) DropReason.InvalidChecksum else DropReason.LowerScore
            },
        )
        val isbn = isbnPick?.toFieldValue { c -> analyzeIsbn(c.raw) }
            ?: FieldValue.Unresolved("ISBN 无有效候选")

        val pages = pickScalar(sources, extract = { it.pages })
            ?.toFieldValue { c -> parsePages(c.raw) }
            ?: FieldValue.Unresolved("页数无有效候选")

        val description = pickScalar(
            sources,
            extract = { it.description },
            factor = { _, raw -> minOf(raw.trim().length.toDouble() / DESC_IDEAL_LENGTH, 1.0) },
        )?.let { pick ->
            val overLimit = pick.winner.raw.trim().length > DESC_HARD_MAX_LENGTH
            val note = if (overLimit) "简介超过硬上限 $DESC_HARD_MAX_LENGTH 字，已保留原文并标记超限" else null
            pick.toFieldValue(note) { c -> c.normalized }
        } ?: FieldValue.Unresolved("简介无有效候选")

        val author = mergeList(sources) { it.author?.let { a -> splitMulti(a) } ?: emptyList() }
        val tags = mergeList(sources) { it.tags.map { t -> t.trim() }.filter { t -> t.isNotEmpty() } }

        return MergeOutcome.Success(
            MergedMetadata(title, author, translator, publisher, year, isbn, pages, description, coverUrl, tags),
        )
    }

    /**
     * 单值字段择优：收集非空候选、计分、单遍决胜；无候选返 `null` 由调用方落未决态。
     * [reasonOf] 给落选候选定专用原因（未来年 / 非法校验位），默认分数落败。
     */
    private fun pickScalar(
        sources: List<SourceRecord>,
        extract: (SourceRecord) -> String?,
        factor: (SourceRecord, String) -> Double = { _, _ -> 1.0 },
        reasonOf: (Candidate) -> DropReason = { DropReason.LowerScore },
    ): ScalarPick? {
        val candidates = sources.withIndex().mapNotNull { (index, src) ->
            val raw = extract(src)
            if (raw.isNullOrBlank()) return@mapNotNull null
            Candidate(
                sourceIndex = index,
                sourceId = src.sourceId,
                credibility = src.credibility,
                raw = raw.trim(),
                normalized = normalizeText(raw),
                score = src.credibility.weight.toDouble() * factor(src, raw),
            )
        }
        if (candidates.isEmpty()) return null

        val winner = chooseWinner(candidates)
        val runnerUp = candidates.firstOrNull { it.sourceIndex != winner.sourceIndex }
        val confidence = confidenceFor(winner, runnerUp)
        val dropped = candidates.filter { it.sourceIndex != winner.sourceIndex }.map { c ->
            val reason = if (winner.normalized == c.normalized) DropReason.DuplicateValue else reasonOf(c)
            DroppedCandidate(c.sourceId, c.raw, reason, c.score)
        }
        return ScalarPick(winner, confidence, dropped)
    }

    /** 决胜：分数高者；容差内并列取原序号小者；再并列取来源标识字典序小者。 */
    private fun chooseWinner(candidates: List<Candidate>): Candidate {
        return candidates.reduce { best, next ->
            when {
                next.score > best.score + TIE_EPSILON -> next
                next.score < best.score - TIE_EPSILON -> best
                next.sourceIndex < best.sourceIndex -> next
                next.sourceIndex == best.sourceIndex && next.sourceId < best.sourceId -> next
                else -> best
            }
        }
    }

    /** 置信度：赢家源 Low 恒 Low；单候选 High；并列压 Low；显著领先 High；其余 Medium。 */
    private fun confidenceFor(winner: Candidate, runnerUp: Candidate?): Confidence {
        if (winner.credibility == Credibility.Low) return Confidence.Low
        if (runnerUp == null) return Confidence.High
        if (winner.score - runnerUp.score <= TIE_EPSILON) return Confidence.Low
        if (winner.score >= LEAD_RATIO * runnerUp.score) return Confidence.High
        return Confidence.Medium
    }

    /** 择优结果转字段态：有胜者映射已裁决，无候选落未决；[transform] 把胜者原值转类型化结果。 */
    private inline fun <T> ScalarPick?.map(transform: (Candidate) -> T): FieldValue<T> {
        return if (this == null) {
            FieldValue.Unresolved("本字段所有来源均未填写")
        } else {
            FieldValue.Resolved(
                FieldWinner(
                    value = transform(winner),
                    sourceId = winner.sourceId,
                    sourceIndex = winner.sourceIndex,
                    confidence = confidence,
                    dropped = dropped,
                ),
            )
        }
    }

    /** 择优结果转字符串字段态；备注透传（如简介超限）。 */
    private fun <T> ScalarPick.toFieldValue(note: String? = null, mapValue: (Candidate) -> T): FieldValue<T> {
        return FieldValue.Resolved(
            FieldWinner(
                value = mapValue(winner),
                sourceId = winner.sourceId,
                sourceIndex = winner.sourceIndex,
                confidence = confidence,
                dropped = dropped,
                note = note,
            ),
        )
    }

    /** 多值合并：按入参顺序遍历，新值首现入列；重复值源级留痕；贡献者按首现登记。 */
    private fun mergeList(
        sources: List<SourceRecord>,
        extract: (SourceRecord) -> List<String>,
    ): ListFieldValue {
        val entries = mutableListOf<MergedEntry>()
        val seen = mutableSetOf<String>()
        val contributors = mutableListOf<String>()
        val dropped = mutableListOf<DroppedCandidate>()

        sources.forEach { src ->
            val items = extract(src).map { normalizeText(it) }.filter { it.isNotEmpty() }
            if (items.isEmpty()) return@forEach
            val fresh = items.filterNot { it in seen }
            val weight = src.credibility.weight.toDouble()
            if (fresh.isEmpty()) {
                dropped.add(DroppedCandidate(src.sourceId, items.joinToString("、"), DropReason.DuplicateValue, weight))
                return@forEach
            }
            fresh.forEach { value ->
                seen.add(value)
                entries.add(MergedEntry(value, src.sourceId))
            }
            if (src.sourceId !in contributors) contributors.add(src.sourceId)
            val duplicates = items.filter { it in seen && it !in fresh }
            if (duplicates.isNotEmpty()) {
                dropped.add(DroppedCandidate(src.sourceId, duplicates.joinToString("、"), DropReason.DuplicateValue, weight))
            }
        }

        val confidence = when {
            entries.isEmpty() -> Confidence.Low
            contributors.size == 1 && sources.first { it.sourceId == contributors.first() }.credibility != Credibility.Low ->
                Confidence.High
            contributors.size == 1 -> Confidence.Low
            else -> Confidence.Medium
        }
        return ListFieldValue(entries, confidence, contributors, dropped)
    }

    /** 文本归一：去首尾空白、内部连续空白压单空格；用于同值去重与相等比较，不改胜者原值。 */
    private fun normalizeText(raw: String): String = raw.trim().replace(Regex("\\s+"), " ")

    /** 多值字段拆分：按分隔符切分后逐项归一去空。 */
    private fun splitMulti(raw: String): List<String> =
        raw.split(AUTHOR_SPLIT_REGEX).map { normalizeText(it) }.filter { it.isNotEmpty() }

    /**
     * 出版年解析：支持 "2023"、"1950年"、"前722"、"-722"、"公元前722"；不可解析返
     * [YearParseState.UNPARSEABLE] 且年为 `null`；未来 / 古籍 / BC 标记独立可叠加。
     */
    private fun parseYear(raw: String, referenceYear: Int): YearInfo {
        val trimmed = raw.trim()
        val bcMarker = trimmed.startsWith("前") || trimmed.startsWith("-") || trimmed.startsWith("公元前")
        val numeric = trimmed.filter { it.isDigit() }.toIntOrNull()
        if (trimmed.isEmpty()) return YearInfo(trimmed, null, false, false, false, YearParseState.MISSING)
        if (numeric == null) return YearInfo(trimmed, null, false, false, false, YearParseState.UNPARSEABLE)
        val year = if (bcMarker) -numeric else numeric
        return YearInfo(trimmed, year, bcMarker, year < ANCIENT_YEAR_LIMIT, !bcMarker && year > referenceYear,
            YearParseState.PARSED)
    }

    /** ISBN 解析：剥连字符 / 空格、X 大写；13 位与 10 位各算校验位，其余判 UNKNOWN 非法。 */
    private fun analyzeIsbn(raw: String): IsbnInfo {
        val normalized = raw.filter { it.isDigit() || it == 'X' || it == 'x' }.uppercase()
        val format = when (normalized.length) {
            13 -> IsbnFormat.ISBN13
            10 -> IsbnFormat.ISBN10
            else -> IsbnFormat.UNKNOWN
        }
        val valid = when (format) {
            IsbnFormat.ISBN13 -> isValidIsbn13(normalized)
            IsbnFormat.ISBN10 -> isValidIsbn10(normalized)
            IsbnFormat.UNKNOWN -> false
        }
        return IsbnInfo(raw.trim(), normalized, format, valid)
    }

    /** ISBN-13 校验位：奇数位权 1、偶数位权 3，总和模 10 为 0。 */
    private fun isValidIsbn13(code: String): Boolean {
        if (!code.all { it.isDigit() }) return false
        val sum = code.mapIndexed { i, ch -> (ch.code - '0'.code) * if (i % 2 == 0) 1 else 3 }.sum()
        return sum % 10 == 0
    }

    /** ISBN-10 校验位：位权 10..1，末位 X 记 10，总和模 11 为 0。 */
    private fun isValidIsbn10(code: String): Boolean {
        if (code.length != 10) return false
        val digits = code.mapIndexed { i, ch ->
            when {
                ch.isDigit() -> ch.code - '0'.code
                i == 9 && ch == 'X' -> 10
                else -> return false
            }
        }
        return digits.mapIndexed { i, d -> d * (10 - i) }.sum() % 11 == 0
    }

    /** 页数解析：纯数字转 Int；带单位 / 非数字原文保留、标记不可解析。 */
    private fun parsePages(raw: String): PagesInfo {
        val trimmed = raw.trim()
        val number = trimmed.filter { it.isDigit() }.toIntOrNull()
        val parseable = number != null && trimmed.all { it.isDigit() }
        return PagesInfo(trimmed, number, parseable)
    }
}
