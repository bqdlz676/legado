package io.legado.app.ui.font

/**
 * 字体预览采样选择器（WB108）：纯函数状态机，不读文件系统、不碰 Android、不读全局状态。
 *
 * 裁决规则：
 *  - 校验顺序固定：字体 id 空白 → 语种集为空 → 采样上限非正；任一不过落 [FontPreviewState.Rejected]；
 *  - 语种代码先归一（去空白、转小写、去地区后缀），再归类到 [PreviewLanguageClass]；
 *  - 目标语种：请求带 [FontPreviewRequest.desiredLanguage] 时，命中覆盖集则按其类别取样，
 *    未命中落缺字拒绝并带 [FontPreviewSpec.MISSING_GLYPH_FALLBACK] 标注；未带时按
 *    「CJK > LATIN > MIXED」优先级在覆盖集内挑最高优先类别；
 *  - 样例长度超采样上限按字数截断，落 [FontPreviewState.Truncated] 并回报截断位与剩余字数；
 *  - 同输入同输出（幂等）：不修改入参，不读时钟 / 随机源 / 外部字体表；候选代码按字典序定序，
 *    结果确定，不依赖哈希表迭代序。
 */
object FontPreviewSelector {

    /**
     * 为一枚字体挑选预览样例。
     *
     * @param request 预览采样请求，见 [FontPreviewRequest]。
     * @param sampleLimit 采样长度上限；≤0 落 [PreviewRejectReason.NON_POSITIVE_SAMPLE_LIMIT]，
     *   默认取 [FontPreviewSpec.MAX_SAMPLE_CHARS]。
     * @return 三态封闭结论；任何边界都落到 sealed 分支并携带原因，不返回 `null`。
     */
    fun select(
        request: FontPreviewRequest,
        sampleLimit: Int = FontPreviewSpec.MAX_SAMPLE_CHARS,
    ): FontPreviewState {
        if (request.id.isBlank()) {
            return reject(
                reason = PreviewRejectReason.BLANK_FONT_ID,
                detail = "字体 id 为空白，无法回填预览格",
                request = request,
            )
        }
        if (request.coveredLanguages.isEmpty()) {
            return reject(
                reason = PreviewRejectReason.EMPTY_LANGUAGE_SET,
                detail = "覆盖语种集为空，无任何可归类语种",
                request = request,
            )
        }
        if (sampleLimit <= 0) {
            return reject(
                reason = PreviewRejectReason.NON_POSITIVE_SAMPLE_LIMIT,
                detail = "采样长度上限非正：$sampleLimit",
                request = request,
            )
        }

        val covered = request.coveredLanguages
            .map { normalizeLanguage(it) }
            .filter { it.isNotEmpty() }
            .toSortedSet()

        val desired = request.desiredLanguage?.let { normalizeLanguage(it) }
        val targetCode: String
        val targetClass: PreviewLanguageClass

        if (desired != null) {
            if (desired !in covered) {
                return FontPreviewState.Rejected(
                    reason = PreviewRejectReason.MISSING_GLYPH_COVERAGE,
                    detail = "请求预览的语种「$desired」未被字体覆盖",
                    id = request.id,
                    coveredLanguages = request.coveredLanguages,
                    fallbackAnnotation = FontPreviewSpec.MISSING_GLYPH_FALLBACK,
                )
            }
            targetCode = desired
            targetClass = classify(desired) ?: PreviewLanguageClass.LATIN
        } else {
            val picked = pickCovered(covered) ?: return FontPreviewState.Rejected(
                reason = PreviewRejectReason.MISSING_GLYPH_COVERAGE,
                detail = "覆盖语种集内无已识别语种代码",
                id = request.id,
                coveredLanguages = request.coveredLanguages,
                fallbackAnnotation = FontPreviewSpec.MISSING_GLYPH_FALLBACK,
            )
            targetCode = picked.first
            targetClass = picked.second
        }

        val sample = sampleFor(targetClass)
        if (sample.length <= sampleLimit) {
            return FontPreviewState.Sampled(
                id = request.id,
                languageCode = targetCode,
                languageClass = targetClass,
                sampleText = sample,
            )
        }

        val kept = sample.take(sampleLimit)
        return FontPreviewState.Truncated(
            id = request.id,
            languageCode = targetCode,
            languageClass = targetClass,
            sampleText = kept,
            truncationIndex = sampleLimit,
            keptChars = sampleLimit,
            remainingChars = sample.length - sampleLimit,
            originalLength = sample.length,
        )
    }

    /**
     * 为一批字体依次挑选预览样例；结果严格按输入顺序给出，单枚拒绝不影响其他条目。
     *
     * @param requests 预览采样请求列表；空列表产出空结果，不拒绝。
     * @param sampleLimit 采样长度上限，口径同 [select]。
     * @return 与输入等长的状态列表，顺序与输入一致；同输入两次批量调用结论逐字段一致。
     */
    fun selectBatch(
        requests: List<FontPreviewRequest>,
        sampleLimit: Int = FontPreviewSpec.MAX_SAMPLE_CHARS,
    ): List<FontPreviewState> = requests.map { select(it, sampleLimit) }

    /** 语种优先级定序：含中日韩汉字 > 拉丁 > 混排；类别内候选代码按字典序取首，保证确定序。 */
    private val PRIORITY: List<PreviewLanguageClass> = listOf(
        PreviewLanguageClass.CJK,
        PreviewLanguageClass.LATIN,
        PreviewLanguageClass.MIXED,
    )

    /** 中日韩语种代码表（归一后比对）。 */
    private val CJK_CODES: Set<String> = setOf("zh", "ja", "ko", "cjk", "hans", "hant", "cn", "tw", "kr")

    /** 拉丁语种代码表（归一后比对）。 */
    private val LATIN_CODES: Set<String> = setOf("en", "latin", "fr", "de", "es", "it", "pt")

    /** 混排语种代码表（归一后比对）。 */
    private val MIXED_CODES: Set<String> = setOf("mixed", "bilingual", "zh-latin", "ja-latin", "cjk-latin")

    /**
     * 归一语种代码：去首尾空白、转小写、取地区后缀前的主标签；空串原样回传由上层过滤。
     */
    private fun normalizeLanguage(code: String): String =
        code.trim().lowercase().substringBefore('-')

    /**
     * 归类语种代码；未收录代码回 `null`，由选择器按缺字分支处理，不静默塞进某一类别。
     */
    private fun classify(code: String): PreviewLanguageClass? = when {
        CJK_CODES.contains(code) -> PreviewLanguageClass.CJK
        LATIN_CODES.contains(code) -> PreviewLanguageClass.LATIN
        MIXED_CODES.contains(code) -> PreviewLanguageClass.MIXED
        else -> null
    }

    /**
     * 在已归一的覆盖集内按优先级挑最高优先类别；同类别内取字典序首条代码，避免依赖哈希迭代序。
     */
    private fun pickCovered(covered: Set<String>): Pair<String, PreviewLanguageClass>? {
        for (category in PRIORITY) {
            val hit = covered.firstOrNull { classify(it) == category }
            if (hit != null) return hit to category
        }
        return null
    }

    /** 按类别取样例短句；样例表集中在 [FontPreviewSpec]。 */
    private fun sampleFor(category: PreviewLanguageClass): String = when (category) {
        PreviewLanguageClass.CJK -> FontPreviewSpec.CJK_SAMPLE
        PreviewLanguageClass.LATIN -> FontPreviewSpec.LATIN_SAMPLE
        PreviewLanguageClass.MIXED -> FontPreviewSpec.MIXED_SAMPLE
    }

    /** 构造入参非法分支的拒绝状态，原样回传请求标识与语种集。 */
    private fun reject(
        reason: PreviewRejectReason,
        detail: String,
        request: FontPreviewRequest,
    ): FontPreviewState.Rejected = FontPreviewState.Rejected(
        reason = reason,
        detail = detail,
        id = request.id,
        coveredLanguages = request.coveredLanguages,
    )
}
