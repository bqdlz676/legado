package io.legado.app.ui.ocr

/**
 * WB324 · OCR 识别结果清洗归约器 · 纯函数（无状态、无平台依赖，普通 JVM 单测可直调）。
 *
 * 为什么存在：[OcrCleanState] 只钉出口形状与阈值；本件把可计算规则收成一组无状态纯
 * 函数——空白块先剔除并留痕，再按置信阈值丢低置信块，保留块按阅读序号升序拼接；整页
 * 全丢走显式 [OcrCleanState.EmptyPage]；非法输入走 [OcrCleanState.Rejected]。同一输入
 * 两次调用逐字段一致：不读时钟、不用随机数、不持有可变累积态；输出顺序由序号决定，
 * 不依赖输入插入序或集合 hash 序。
 *
 * 边界口径：丢弃计数 = 低置信条数 + 空白条数，不允许静默丢块；拒绝态不生成降级默认
 * 空态，改输入后可直接重试。
 *
 * 〔分工〕本件只做清洗与阈值判定；识别引擎调用、图像采集、视图渲染、段落排版归接线层
 * 与视觉层，本件不引用、不改写。
 */
object OcrCleanPlanner {

    /**
     * 纯函数计算：识别块列表 + 置信阈值 → 已清洗态 / 空页态 / 拒绝态；不碰平台、网络、
     * 视图与识别引擎，不抛业务异常。
     *
     * 闸门次序：① 块列表非空；② 阈值在 [0,1] 内；③ 阅读序号唯一；④ 各块置信度在 [0,1]
     * 内。任一闸门不过整批拒绝、不落半批；通过后先剔空白块、再丢低置信块，保留块按序号
     * 升序拼接。
     *
     * @param blocks 识别块清单。
     * @param threshold 置信阈值，口径 [OcrCleanLimits.CONFIDENCE_MIN]..[OcrCleanLimits.CONFIDENCE_MAX]；
     * 等于阈值的块保留（≥ 口径）。
     * @return 已清洗态、空页态或拒绝态；结果字段均非空。
     */
    fun clean(blocks: List<OcrBlock>, threshold: Float): OcrCleanState {
        // 闸门①：块列表为空。无底数可清洗，显式拒绝，不生成空页默认态。
        if (blocks.isEmpty()) {
            return OcrCleanState.Rejected(
                reason = OcrCleanRejectReason.EMPTY_BLOCK_LIST,
                detail = "识别块列表为空：无块可清洗，空页应先载入识别结果",
            )
        }

        // 闸门②：阈值越界。阈值口径 [0,1]；负阈值与超上限整批拒绝。
        if (threshold < OcrCleanLimits.CONFIDENCE_MIN) {
            return OcrCleanState.Rejected(
                reason = OcrCleanRejectReason.THRESHOLD_NEGATIVE,
                detail = "置信阈值 $threshold 为负；阈值口径应为 " +
                    "${OcrCleanLimits.CONFIDENCE_MIN}..${OcrCleanLimits.CONFIDENCE_MAX}",
            )
        }
        if (threshold > OcrCleanLimits.CONFIDENCE_MAX) {
            return OcrCleanState.Rejected(
                reason = OcrCleanRejectReason.THRESHOLD_ABOVE_MAX,
                detail = "置信阈值 $threshold 超过上限 ${OcrCleanLimits.CONFIDENCE_MAX}；阈值口径应为 " +
                    "${OcrCleanLimits.CONFIDENCE_MIN}..${OcrCleanLimits.CONFIDENCE_MAX}",
            )
        }

        // 闸门③：块序号重复。阅读顺序无法稳定建立，整批拒绝，不按首见序靠拢。
        val duplicateEntry = blocks
            .groupingBy { it.order }
            .eachCount()
            .entries
            .firstOrNull { entry -> entry.value > 1 }
        if (duplicateEntry != null) {
            return OcrCleanState.Rejected(
                reason = OcrCleanRejectReason.DUPLICATE_ORDER_INDEX,
                detail = "块阅读序号 ${duplicateEntry.key} 重复出现 ${duplicateEntry.value} 次；阅读顺序须唯一",
            )
        }

        // 闸门④：置信度越界。逐块显式判 [0,1]，命中第一条即拒。
        val outOfRange = blocks.firstOrNull { block ->
            block.confidence < OcrCleanLimits.CONFIDENCE_MIN ||
                block.confidence > OcrCleanLimits.CONFIDENCE_MAX
        }
        if (outOfRange != null) {
            return OcrCleanState.Rejected(
                reason = OcrCleanRejectReason.CONFIDENCE_OUT_OF_RANGE,
                detail = "序号 ${outOfRange.order} 置信度 ${outOfRange.confidence} 越界；口径应为 " +
                    "${OcrCleanLimits.CONFIDENCE_MIN}..${OcrCleanLimits.CONFIDENCE_MAX}",
            )
        }

        // 归约：先剔空白块，再按阈值丢低置信块；留痕逐条登记，不静默丢块。
        val kept = mutableListOf<OcrBlock>()
        val traces = mutableListOf<OcrDroppedTrace>()
        var droppedLowConfidence = 0
        var droppedBlank = 0

        for (block in blocks) {
            val trimmedText = block.text.trim()
            if (trimmedText.isEmpty()) {
                droppedBlank += 1
                traces.add(
                    OcrDroppedTrace(
                        order = block.order,
                        textPreview = trimmedText,
                        reason = OcrDropReason.BLANK_TEXT,
                    ),
                )
                continue
            }
            if (block.confidence < threshold) {
                droppedLowConfidence += 1
                traces.add(
                    OcrDroppedTrace(
                        order = block.order,
                        textPreview = trimmedText,
                        reason = OcrDropReason.LOW_CONFIDENCE,
                    ),
                )
                continue
            }
            kept.add(block.copy(text = trimmedText))
        }

        val ordered = kept.sortedBy { block -> block.order }
        val sortedTraces = traces.sortedBy { trace -> trace.order }

        // 整页全丢：显式空页态，附留痕与计数对账，不靠空清单歧义推断。
        if (ordered.isEmpty()) {
            return OcrCleanState.EmptyPage(
                traces = sortedTraces,
                totalCount = blocks.size,
                droppedLowConfidence = droppedLowConfidence,
                droppedBlank = droppedBlank,
                threshold = threshold,
            )
        }

        val joinedText = ordered.joinToString(separator = OcrCleanLimits.BLOCK_SEPARATOR) { block ->
            block.text
        }

        return OcrCleanState.Cleaned(
            blocks = ordered,
            joinedText = joinedText,
            droppedLowConfidence = droppedLowConfidence,
            droppedBlank = droppedBlank,
            traces = sortedTraces,
            totalCount = blocks.size,
            threshold = threshold,
        )
    }
}
