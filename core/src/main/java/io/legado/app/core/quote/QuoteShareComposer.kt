package io.legado.app.core.quote

import io.legado.app.core.quote.QuoteShareRejectReason.BODY_TOO_LONG
import io.legado.app.core.quote.QuoteShareRejectReason.BUDGET_NON_POSITIVE
import io.legado.app.core.quote.QuoteShareRejectReason.EMPTY_BODY
import io.legado.app.core.quote.QuoteShareRejectReason.RESERVATION_EXCEEDS_TOTAL
import io.legado.app.core.quote.QuoteShareRejectReason.SOURCE_TOO_LONG
import io.legado.app.core.quote.QuoteShareResult.Assembled
import io.legado.app.core.quote.QuoteShareResult.Degraded
import io.legado.app.core.quote.QuoteShareResult.Rejected
import io.legado.app.core.quote.QuoteShareSegment.ATTRIBUTION
import io.legado.app.core.quote.QuoteShareSegment.SOURCE

/**
 * 引文分享文案拼装纯函数内核：把已定稿的正文 / 出处 / 署名三段按固定顺序拼成分享文案，
 * 先扣出处与署名预留再装正文；正文超预算时优先在句末标点后落刀，找不到句末才在字上限
 * 硬切并补省略号；缺出处 / 署名省略该段并显式降级留痕；预算非法 / 正文空白 / 正文超硬
 * 上限 / 出处超长一律走 [QuoteShareResult] 封闭分支。
 *
 * 为什么存在：分享卡对外文案需要受控长度与完整句读；本件把「预算怎么扣、句子在哪切、
 * 缺段怎么留痕」封进纯 JVM 内核，不读平台类型、不起线程、不写文件系统，接线层只消费
 * 成品文案贴到卡片 / 分享面板。
 *
 * 〔口径冻结〕
 * - 段序固定：正文 → 出处 → 署名；段间用 [QuoteShareBudget.segmentSeparator] 连接，
 *   不依赖哈希序或集合遍历序。
 * - 预留先扣：出处 / 署名按预留槽位保留，剩余额度全归正文；两段预留之和不得超过总预算。
 * - 截断：额度内取最后一个句末标点之后为切点（保留完整句，不加省略号）；无句末标点则
 *   硬切到额度内并补 [SHARE_ELLIPSIS]，省略号占一个码元额度。
 * - 缺段降级：出处 / 署名纯空白，或署名超长，省略该段并记入降级留痕；出处超长整单拒绝。
 * - 校验顺序固定：正文空白 → 预算非正 → 预留超总预算 → 正文超硬上限 → 出处超长；首个
 *   失败即返回，保证同输入两次拼装走同一分支、结果确定且幂等。
 */
object QuoteShareComposer {

    /**
     * 拼装入口（事件口径）：把 [QuoteShareEvent.Assemble] 拆给主入口，复用同一校验与
     * 拼装口径。
     *
     * @param event 拼装请求事件
     */
    fun compose(event: QuoteShareEvent.Assemble): QuoteShareResult =
        compose(event.quote, event.budget)

    /**
     * 拼装入口（模型口径）：三段输入 + 预算模型一次拼装。
     *
     * @param quote 正文 / 出处 / 署名三段输入
     * @param budget 字符预算
     */
    fun compose(quote: QuoteShareQuote, budget: QuoteShareBudget): QuoteShareResult =
        compose(
            body = quote.body,
            source = quote.source,
            attribution = quote.attribution,
            totalChars = budget.totalChars,
            sourceReserve = budget.sourceReserve,
            attributionReserve = budget.attributionReserve,
            segmentSeparator = budget.segmentSeparator,
            sentenceEnders = budget.sentenceEnders,
        )

    /**
     * 拼装入口（散参口径）：调用方直接给三段文本与预算阈值；预留 / 分隔符 / 句末集取
     * 预算默认值，便于单测逐参数夹具。
     */
    fun compose(
        body: String,
        source: String = "",
        attribution: String = "",
        totalChars: Int = SHARE_DEFAULT_TOTAL_CHARS,
        sourceReserve: Int = SHARE_DEFAULT_SOURCE_RESERVE,
        attributionReserve: Int = SHARE_DEFAULT_ATTRIBUTION_RESERVE,
        segmentSeparator: String = SHARE_DEFAULT_SEGMENT_SEPARATOR,
        sentenceEnders: Set<Char> = SHARE_DEFAULT_SENTENCE_ENDERS,
    ): QuoteShareResult {
        if (body.isBlank()) {
            return Rejected(EMPTY_BODY, "正文为空：纯空白无文案可拼装")
        }
        if (totalChars <= 0) {
            return Rejected(
                BUDGET_NON_POSITIVE,
                "预算非正：总字符上限 totalChars=$totalChars（须 > 0）",
                requested = totalChars,
            )
        }
        if (sourceReserve < 0 || attributionReserve < 0 ||
            sourceReserve + attributionReserve > totalChars
        ) {
            return Rejected(
                RESERVATION_EXCEEDS_TOTAL,
                "预留超总预算：出处预留 $sourceReserve + 署名预留 $attributionReserve " +
                    "> 总上限 $totalChars",
                requested = sourceReserve + attributionReserve,
                limit = totalChars,
            )
        }
        if (body.length > SHARE_HARD_MAX_BODY_CHARS) {
            return Rejected(
                BODY_TOO_LONG,
                "正文超长：${body.length} 码元超过硬上限 $SHARE_HARD_MAX_BODY_CHARS，整段拒绝不裁剪",
                requested = body.length,
                limit = SHARE_HARD_MAX_BODY_CHARS,
            )
        }

        val keptSource = source.trim()
        if (keptSource.isNotEmpty() && keptSource.length > sourceReserve) {
            return Rejected(
                SOURCE_TOO_LONG,
                "出处超长：${keptSource.length} 码元超过出处预留 $sourceReserve，整段拒绝不软裁",
                requested = keptSource.length,
                limit = sourceReserve,
            )
        }
        val keptAttribution = attribution.trim()

        val omitted = mutableListOf<QuoteShareSegment>()
        val sourceKept = if (keptSource.isEmpty()) {
            omitted += SOURCE
            ""
        } else {
            keptSource
        }
        val attributionKept = when {
            keptAttribution.isEmpty() -> {
                omitted += ATTRIBUTION
                ""
            }
            keptAttribution.length > attributionReserve -> {
                // 署名超长当前口径：省略该段并降级留痕；是否补拒绝分支见报告交接节。
                omitted += ATTRIBUTION
                ""
            }
            else -> keptAttribution
        }

        val keptCount = listOf(sourceKept, attributionKept).count { it.isNotEmpty() }
        val separatorLen = segmentSeparator.length
        val fixedLength = sourceKept.length + attributionKept.length + keptCount * separatorLen
        val bodyAllowance = totalChars - fixedLength
        if (bodyAllowance < 1) {
            return Rejected(
                RESERVATION_EXCEEDS_TOTAL,
                "预留占满总预算：固定段长 $fixedLength 已占满 $totalChars 额度，正文无字符额度",
                requested = fixedLength,
                limit = totalChars,
            )
        }

        val (fittedBody, truncated) = fitBody(body.trim(), bodyAllowance, sentenceEnders)
        val parts = buildList {
            add(fittedBody)
            if (sourceKept.isNotEmpty()) add(sourceKept)
            if (attributionKept.isNotEmpty()) add(attributionKept)
        }
        val text = parts.joinToString(segmentSeparator)
        val actualLength = text.length

        return if (omitted.isEmpty()) {
            Assembled(text = text, truncated = truncated, actualLength = actualLength)
        } else {
            Degraded(
                text = text,
                truncated = truncated,
                actualLength = actualLength,
                omittedSegments = omitted.toList(),
            )
        }
    }

    /**
     * 正文落额度内：未超额度原样返回；超额度先找额度内最后一个句末标点之后落刀，找不到
     * 再硬切并补省略号。返回（落串正文, 是否被截断）。
     */
    private fun fitBody(
        body: String,
        allowance: Int,
        enders: Set<Char>,
    ): Pair<String, Boolean> {
        if (body.length <= allowance) return body to false

        val sentenceCut = cutAtSentenceEnd(body, allowance, enders)
        if (sentenceCut != null) return sentenceCut to true

        val ellipsisLen = SHARE_ELLIPSIS.length
        val hardLen = (allowance - ellipsisLen).coerceAtLeast(1)
        return body.substring(0, hardLen) + SHARE_ELLIPSIS to true
    }

    /**
     * 句末优先落刀：在 `[0, allowance)` 内从后向前找最后一个句末标点，返回含该标点的
     * 前缀；找不到可落刀的完整句返回 null（交硬切分支）。前缀须非空且短于原文。
     */
    private fun cutAtSentenceEnd(
        body: String,
        allowance: Int,
        enders: Set<Char>,
    ): String? {
        var i = allowance - 1
        while (i >= 0) {
            if (body[i] in enders) {
                val prefix = body.substring(0, i + 1)
                if (prefix.isNotEmpty() && prefix.length < body.length) return prefix
                return null
            }
            i -= 1
        }
        return null
    }
}
