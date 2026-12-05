package io.legado.app.core.compute

import kotlin.math.min

/**
 * 图版块与正文混排裁决（PlateTextFlowArbiter，纯 JVM 内核，零平台依赖）。
 *
 * 〔定位〕古籍正文里的图版、插图、题跋附图、印章配图等非纯文字块，必须与竖排 / 横排正文
 * 共存且不破坏分页连续性。本件只判「图版块在行内怎么摆、跨页怎么断、图注落在哪、编号怎么
 * 续」：给定图版原始尺寸、目标宽高比、可否裁切、所在段行区间、排版方向、当前页剩余空间与
 * 跨页策略，输出密封裁决结论 + 最终占位矩形 + 与正文最小气口 + 图注落位 + 编号延续。
 * 不做渲染、不做缩放绘制、不解码位图、不读时钟 / 网络 / 随机、不绑平台图形栈。
 *
 * 〔与调度层的边界——谁决定换页只有一个来源〕本件是裁决建议方：结论里的 [ForceBreak] 与
 * [SeamPlan] 只是「需要换页 / 可以跨页断开」的几何依据；真正提交分页切点、重排到哪一级，
 * 唯一归正文排版总调度 [LayoutPipelineDirector]（W295）及其指派的分页预算件
 * （[HorizontalPaginationBudget] / [VerticalPaginationBudget]）。本件不实现调度阶段序列、
 * 不产页序、不反推正文分页落点；调度层消费本件结论后自行决定是否落切点。
 *
 * 〔与既有件划界〕
 * - [HorizontalPaginationBudget]（W55）：整章块序列分页，决策单位是「页 + 块 + 跨页切点」，
 *   含绕排窄栏与寡行孤行；本件只裁决单个图版块相对正文流的摆放档位与断开规则，不遍历章内
 *   块序列、不算标点省格池。
 * - [VerticalPaginationBudget]：竖排按插图占格计入列高，不出图版摆放档位 / 气口 / 图注位。
 * - [PrefaceLayoutContract]：卷首题解 / 题跋附图在题解页内同页落位；本件管正文流中图版与
 *   正文的混排裁决，跨页策略、编号延续、分离降级不在其口径内。
 * - `core/caption/FigureCaptionResolver`：识别哪一块是图注、归属哪张图、置信度；本件消费
 *   已归属的图注规格，只裁决图注相对图版的页位与同页 / 降级落位，不重做归属识别。
 * - `core/render/MaterialComposite`：书页五层质感合成序与混合参数；本件不出颜色、辉光、
 *   纹理与绘制指令，占位矩形仅供渲染层逐块消费。
 *
 * 〔单位口径〕格（一字身 = 1 格），与 [LineBreakPolicy] / [HorizontalPaginationBudget] 同
 * 口径，不做 px / dp / sp 换算；dp ↔ 格的密度换算归接线层。规格切片未给图文气口数值，下列
 * 气口常量为本件兜底，取值理由逐条写在常量 KDoc。决策数据不可变；同一输入两次裁决逐项相等，
 * 禁 `null` 兜底、禁静默降级、禁空白态、禁裸抛运行时异常。
 */
object PlateTextFlowArbiter {

    // ─────────────────────────── 常量区（阈值 / 系数集中一处，禁散落魔法数） ───────────────────────────

    /** 浮点比较容差（格）：浮点累计误差约 1e-6，留此容差避免「恰好塞下」被误判溢出；与 W55 同口径。 */
    const val SQUEEZE_EPSILON: Float = 1e-6f

    /**
     * 行内嵌入高限（格）：图版竖向占高不超过两行字身时可骑进行内带，不另起独占块。
     * 兜底理由：规格切片未给行内图尺寸档；参照切片-09「行距 = 字号 × 1.8」口径，取两行字身
     * 内不跳行为上沿，超出即按独占块裁决。
     */
    const val INLINE_BAND_MAX_CELLS: Float = 2.0f

    /**
     * 图版与正文最小气口（格）：图版外轮廓与相邻文字行 / 列之间的净留白。
     * 兜底理由：规格未给图文气口；参照 [PrefaceLayoutContract] 印章避字清退 0.5 格口径，
     * 取半格透气余白，不压字、不贴边。
     */
    const val PLATE_BODY_CLEARANCE_CELLS: Float = 0.5f

    /**
     * 图注与图版气口（格）：图注带与图版矩形之间的纵向净留白。兜底同 [PLATE_BODY_CLEARANCE_CELLS]。
     */
    const val CAPTION_PLATE_GAP_CELLS: Float = 0.5f

    /**
     * 连续两图之间气口（格）：相邻图版块之间的净留白，且只计本气口一次，不与段间距 /
     * [PLATE_BODY_CLEARANCE_CELLS] 叠加。兜底理由：规格未给多图间距；取一格字身为图版
     * 之间的最小透气间隔，避免连续插图粘成一块。
     */
    const val INTER_PLATE_GAP_CELLS: Float = 1.0f

    /**
     * 跨页分段最小片段（格）：图版跨页切开时，上 / 下两段各自不得低于此值；不足则整条顺延
     * 下一页，不切薄片。兜底理由：参照脚注续排「最小片段一行」口径，放大到图版取两格，
     * 防止跨页只剩一条窄边。
     */
    const val MIN_SEGMENT_CELLS: Float = 2.0f

    /**
     * 等比缩放可读下限比例：图版大于整页时等比缩图，低于此比例细节不可读，走兜底分支而非
     * 继续缩小。口径同 W55 [HorizontalPaginationBudget.MIN_IMAGE_SCALE_RATIO]（0.30）。
     */
    const val MIN_SCALE_RATIO: Float = 0.3f

    /** 图注缺省带高（格）：调用方未给有效图注行高时按一行字身计；规格未单列图注行高。 */
    const val DEFAULT_CAPTION_LINE_CELLS: Float = 1.0f

    /**
     * 对一个图版块出混排裁决。
     *
     * 校验顺序：版心 / 剩余空间闸 → 图版尺寸闸 → 行区间闸 → 图注规格闸 → 整页可行性 / 缩放
     * 下限闸 → 当前页容纳判定 → 摆放档位（行内 / 独占 / 页首页尾）→ 跨页策略（整体换页 /
     * 跨页分割 / 同页图注）→ 图注落位与编号延续。任一非法维度落 [UnplaceableFallback] 显式
     * 分支，不抛裸异常、不补默认图版。
     *
     * @param spec 图版规格：原始尺寸、目标宽高比、可否裁切、行区间、方向、图注。
     * @param context 版心与当前页剩余空间、前序图号、跨页策略、锚点与对齐基准。
     * @return 六态互斥裁决：行内嵌入 / 段落独占 / 页首页尾独占 / 强制换页 / 图注分离降级 / 无法安置兜底。
     */
    fun arbitrate(spec: PlateSpec, context: FlowContext): PlateFlowVerdict {
        // ① 版心与剩余空间闸：版心宽高非正没有可落格的坐标系；剩余空间为负属口径错误。
        if (context.contentWidthCells <= 0f || context.contentHeightCells <= 0f) {
            return fallback(FallbackReason.INVALID_FRAME, "版心宽 ${context.contentWidthCells} 格、" +
                "高 ${context.contentHeightCells} 格（须 > 0），几何非法；须上层回传有效版心")
        }
        if (context.remainingWidthCells < 0f || context.remainingHeightCells < 0f) {
            return fallback(FallbackReason.INVALID_FRAME, "当前页剩余宽 ${context.remainingWidthCells} 格、" +
                "高 ${context.remainingHeightCells} 格（负），口径非法；须上层回传非负剩余空间")
        }
        if (context.precedingPlateNo < 0) {
            return fallback(FallbackReason.INVALID_FRAME, "前序图号 ${context.precedingPlateNo} 为负（越界）；" +
                "须上层按正文出现顺序回填非负图号")
        }

        // ② 图版尺寸闸：原始宽高非正没有可缩放的几何基准。
        if (spec.origWidthCells <= 0f || spec.origHeightCells <= 0f) {
            return fallback(FallbackReason.PLATE_SIZE_NON_POSITIVE,
                "图版「${spec.plateId}」原始尺寸 ${spec.origWidthCells}×${spec.origHeightCells} 格非正；" +
                    "须上层回传有效尺寸")
        }
        if (spec.targetRatio != null && spec.targetRatio <= 0f) {
            return fallback(FallbackReason.PLATE_SIZE_NON_POSITIVE,
                "图版「${spec.plateId}」目标宽高比 ${spec.targetRatio}（须 > 0）；须上层回传有效比例")
        }

        // ③ 行区间闸：所在段行下标须 0 起且末行 ≥ 首行；越界锚行没有对应的正文行坐标。
        if (spec.bodyLineStart < 0 || spec.bodyLineEnd < spec.bodyLineStart) {
            return fallback(FallbackReason.LINE_RANGE_INVALID,
                "图版「${spec.plateId}」行区间 [${spec.bodyLineStart}, ${spec.bodyLineEnd}) 非法；" +
                    "须上层回填有效锚行区间")
        }

        // ④ 图注规格闸：图注存在但宽 / 行高非正，注文无落格空间；注文空白按无图注层处理。
        val caption = spec.caption?.takeIf { it.text.isNotBlank() }
        if (caption != null) {
            if (caption.widthCells <= 0f || caption.lineHeightCells <= 0f) {
                return fallback(FallbackReason.CAPTION_SIZE_INVALID,
                    "图注「${caption.text.take(MAX_CAPTION_PREVIEW)}」宽 ${caption.widthCells} 格、" +
                        "行高 ${caption.lineHeightCells} 格非正；须上层回传有效图注尺寸")
            }
        }

        // ⑤ 不可裁切超宽闸：原图有一维超整页又不许裁切，不靠缩图硬塞（缩到可读下限以下即
        // 辨识失败），直接兜底交上层换图 / 放宽版心 / 开放裁切。
        if (!spec.canCrop && (
            spec.origWidthCells > context.contentWidthCells + SQUEEZE_EPSILON ||
                spec.origHeightCells > context.contentHeightCells + SQUEEZE_EPSILON
            )
        ) {
            return fallback(FallbackReason.NON_CROPPABLE_OVERFLOW,
                "不可裁切图版「${spec.plateId}」原始 ${spec.origWidthCells}×${spec.origHeightCells} 格超整页 " +
                    "${context.contentWidthCells}×${context.contentHeightCells} 格；须上层换图 / 放宽版心 / 开放裁切")
        }

        // ⑥ 整页折算：按整页版心折算图版尺寸；缩放低于可读下限或折算后仍超整页即兜底。
        val fit = fitPlateToBox(
            origW = spec.origWidthCells,
            origH = spec.origHeightCells,
            targetRatio = spec.targetRatio,
            canCrop = spec.canCrop,
            boxW = context.contentWidthCells,
            boxH = context.contentHeightCells,
        )
        if (fit.scaleRatio < MIN_SCALE_RATIO - SQUEEZE_EPSILON) {
            return fallback(FallbackReason.BELOW_MIN_SCALE,
                "图版「${spec.plateId}」等比缩放比 ${"%.2f".format(fit.scaleRatio)} 低于可读下限 " +
                    "$MIN_SCALE_RATIO；须上层换图 / 放宽版心，本件不继续压小")
        }
        if (fit.widthCells > context.contentWidthCells + SQUEEZE_EPSILON ||
            fit.heightCells > context.contentHeightCells + SQUEEZE_EPSILON
        ) {
            return fallback(FallbackReason.NON_CROPPABLE_OVERFLOW,
                "图版「${spec.plateId}」${fit.widthCells}×${fit.heightCells} 格超整页 " +
                    "${context.contentWidthCells}×${context.contentHeightCells} 格；缩到下限仍放不下，" +
                    "须上层换图 / 改跨页插图")
        }

        val plateNo = context.precedingPlateNo + 1
        val captionBand = captionBand(caption, fit.widthCells)
        val captionGap = if (caption != null) CAPTION_PLATE_GAP_CELLS else 0f
        val requiredW = maxOf(fit.widthCells, captionBand.widthCells)
        val requiredH = fit.heightCells + captionGap + captionBand.heightCells

        val fitsCurrent = requiredW <= context.remainingWidthCells + SQUEEZE_EPSILON &&
            requiredH <= context.remainingHeightCells + SQUEEZE_EPSILON
        val plateOnlyFitsFresh = fit.widthCells <= context.contentWidthCells + SQUEEZE_EPSILON &&
            fit.heightCells <= context.contentHeightCells + SQUEEZE_EPSILON
        val togetherFitsFresh = plateOnlyFitsFresh &&
            fit.heightCells + CAPTION_PLATE_GAP_CELLS + captionBand.heightCells <=
            context.contentHeightCells + SQUEEZE_EPSILON

        // ⑦ 当前页放得下：按行内 / 页首页尾 / 段落独占三档落位，图注同页跟随。
        if (fitsCurrent) {
            val placement = buildPlacement(
                plateNo = plateNo,
                fit = fit,
                bandW = context.remainingWidthCells,
                bandH = context.remainingHeightCells,
                align = context.baseline,
                direction = spec.direction,
            )
            val captionSlot = buildCaptionSlot(
                caption = caption,
                plateNo = plateNo,
                plateRect = placement.rect,
                bandW = context.remainingWidthCells,
                samePage = true,
                deferred = false,
                direction = spec.direction,
            )
            return when {
                fit.heightCells <= INLINE_BAND_MAX_CELLS + SQUEEZE_EPSILON ->
                    PlateFlowVerdict.InlineEmbed(placement, captionSlot)
                context.anchor == PageAnchor.PAGE_TOP || context.anchor == PageAnchor.PAGE_BOTTOM ->
                    PlateFlowVerdict.PageStandalone(context.anchor, placement, captionSlot)
                else -> PlateFlowVerdict.ParagraphStandalone(placement, captionSlot)
            }
        }

        // ⑧ 当前页放不下：先看跨页分割是否合法——上下两段均不低于最小片段才切。
        if (context.policy == CrossPagePolicy.SPLIT_ALLOWED) {
            val seam = buildSeam(
                fit = fit,
                plateNo = plateNo,
                bandW = context.remainingWidthCells,
                bandH = context.remainingHeightCells,
                freshW = context.contentWidthCells,
                freshH = context.contentHeightCells,
                direction = spec.direction,
            )
            if (seam != null) {
                val placement = buildPlacement(
                    plateNo = plateNo,
                    fit = fit,
                    bandW = context.remainingWidthCells,
                    bandH = seam.upper.rect.heightCells,
                    align = context.baseline,
                    direction = spec.direction,
                ).copy(rect = seam.upper.rect)
                val captionSlot = buildCaptionSlot(
                    caption = caption,
                    plateNo = plateNo,
                    plateRect = seam.lower.rect,
                    bandW = context.contentWidthCells,
                    samePage = false,
                    deferred = false,
                    direction = spec.direction,
                )
                return PlateFlowVerdict.ParagraphStandalone(placement, captionSlot, seam)
            }
        }

        // ⑨ 整页放得下图版（或图注同页）：整体换页，结论只给换页依据，切点提交归调度层。
        if (togetherFitsFresh || (caption == null && plateOnlyFitsFresh)) {
            val placement = buildPlacement(
                plateNo = plateNo,
                fit = fit,
                bandW = context.contentWidthCells,
                bandH = context.contentHeightCells,
                align = context.baseline,
                direction = spec.direction,
            )
            val reason = when (context.policy) {
                CrossPagePolicy.SPLIT_ALLOWED -> BreakReason.SPLIT_DISALLOWED
                CrossPagePolicy.SAME_PAGE_AS_CAPTION -> BreakReason.CAPTION_PLATE_TOO_TALL
                CrossPagePolicy.WHOLE_ONLY -> BreakReason.NO_ROOM_CURRENT_PAGE
            }
            val captionSlot = if (caption == null) {
                null
            } else {
                buildCaptionSlot(
                    caption = caption,
                    plateNo = plateNo,
                    plateRect = placement.rect,
                    bandW = context.contentWidthCells,
                    samePage = true,
                    deferred = false,
                    direction = spec.direction,
                )
            }
            return PlateFlowVerdict.ForceBreak(
                plate = placement,
                caption = captionSlot,
                reason = reason,
                nextPageBand = RectCells(0f, 0f, context.contentWidthCells, context.contentHeightCells),
            )
        }

        // ⑩ 图版单独可落整页，但图注无法同页：分离降级——图版先落，图注顺延下一带，显式留痕。
        if (plateOnlyFitsFresh && caption != null) {
            val placement = buildPlacement(
                plateNo = plateNo,
                fit = fit,
                bandW = context.contentWidthCells,
                bandH = context.contentHeightCells,
                align = context.baseline,
                direction = spec.direction,
            )
            val deferredCaption = CaptionSlot(
                plateNo = plateNo,
                text = caption.text,
                rect = null,
                samePage = false,
                deferred = true,
                gapCells = CAPTION_PLATE_GAP_CELLS,
            )
            return PlateFlowVerdict.CaptionSeparatedDegraded(
                plate = placement,
                deferredCaption = deferredCaption,
                reason = "图注与图版无法同页：图版 ${fit.widthCells}×${fit.heightCells} 格 + 图注带 " +
                    "${captionBand.heightCells} 格超整页高 ${context.contentHeightCells} 格；图版先落整页，" +
                    "图注顺延下一图版带，编号仍续图版 $plateNo",
            )
        }

        // ⑪ 规则内无解：兜底分支交上层换图 / 扩页 / 人工回排，不静默丢块。
        return fallback(FallbackReason.NON_CROPPABLE_OVERFLOW,
            "图版「${spec.plateId}」在整页版心内无可落档位；须上层换图、放宽版心或改跨页插图后再排")
    }

    // ─────────────────────────── 内部实现 ───────────────────────────

    /** 图版折算结果（不可变）。 */
    private data class Fit(
        val widthCells: Float,
        val heightCells: Float,
        val scaleRatio: Float,
        val mode: FitMode,
    )

    /**
     * 按框折算图版尺寸。可裁切且给目标比例时按目标比例裁入框；不可裁切（或未给比例）保持
     * 原始比例等比缩入框，留白边记 [FitMode.LETTERBOXED]。
     */
    private fun fitPlateToBox(
        origW: Float,
        origH: Float,
        targetRatio: Float?,
        canCrop: Boolean,
        boxW: Float,
        boxH: Float,
    ): Fit {
        if (canCrop && targetRatio != null) {
            // 按目标宽高比先满宽，超高再压到满高；裁去原图超出比例的部分，裁切归渲染层执行。
            var w = boxW
            var h = w / targetRatio
            if (h > boxH + SQUEEZE_EPSILON) {
                h = boxH
                w = h * targetRatio
            }
            val scale = minOf(1f, w / origW, h / origH)
            return Fit(w, h, scale, FitMode.CROPPED)
        }
        // 不溢出不放大小图：缩放比封顶 1f，小图保持原始格尺寸，放大归渲染层按需处理。
        val scale = minOf(1f, boxW / origW, boxH / origH)
        val w = origW * scale
        val h = origH * scale
        val mode = if (targetRatio == null) FitMode.PRESERVED_RATIO else FitMode.LETTERBOXED
        return Fit(w, h, scale, mode)
    }

    /** 图注带尺寸：宽不超过图版宽，高为单行注文高；无图注记零宽零高。 */
    private fun captionBand(caption: CaptionSpec?, plateWidth: Float): CaptionBand {
        if (caption == null) return CaptionBand(0f, 0f)
        val w = minOf(caption.widthCells, plateWidth)
        return CaptionBand(w, caption.lineHeightCells)
    }

    /** 图注带中转尺寸（不可变）。 */
    private data class CaptionBand(val widthCells: Float, val heightCells: Float)

    /**
     * 组装图版落位矩形。横排水平居中；竖排矩形落列带起点（列序右起归接线层）。对齐基准
     * [AlignBaseline] 控制纵向位置：顶贴带顶、中居带中、底贴带底；横 / 竖两向同此规则。
     */
    private fun buildPlacement(
        plateNo: Int,
        fit: Fit,
        bandW: Float,
        bandH: Float,
        align: AlignBaseline,
        direction: FlowDirection,
    ): PlatePlacement {
        val x = when (direction) {
            FlowDirection.HORIZONTAL -> (bandW - fit.widthCells) / 2f
            FlowDirection.VERTICAL -> 0f
        }
        val y = when (align) {
            AlignBaseline.TOP -> 0f
            AlignBaseline.MIDDLE -> (bandH - fit.heightCells) / 2f
            AlignBaseline.BOTTOM -> bandH - fit.heightCells
        }.coerceAtLeast(0f)
        val rect = RectCells(x, y, fit.widthCells, fit.heightCells)
        return PlatePlacement(
            plateNo = plateNo,
            rect = rect,
            clearanceCells = PLATE_BODY_CLEARANCE_CELLS,
            fit = fit.mode,
            scaleRatio = fit.scaleRatio,
            align = align,
        )
    }

    /**
     * 组装图注落位槽。横排图注居图下方水平居中；竖排图注沿列向落图下、宽收在图版宽内。
     * 同页给矩形；顺延 / 分离降级时矩形为 `null`，编号仍与图版一致。
     */
    private fun buildCaptionSlot(
        caption: CaptionSpec?,
        plateNo: Int,
        plateRect: RectCells,
        bandW: Float,
        samePage: Boolean,
        deferred: Boolean,
        direction: FlowDirection,
    ): CaptionSlot? {
        if (caption == null) return null
        val captionW = minOf(caption.widthCells, plateRect.widthCells)
        val captionH = caption.lineHeightCells
        val x = when (direction) {
            FlowDirection.HORIZONTAL -> (bandW - captionW) / 2f
            FlowDirection.VERTICAL -> plateRect.xCells
        }
        val y = plateRect.yCells + plateRect.heightCells + CAPTION_PLATE_GAP_CELLS
        val rect = RectCells(x, y, captionW, captionH)
        return CaptionSlot(
            plateNo = plateNo,
            text = caption.text,
            rect = rect,
            samePage = samePage,
            deferred = deferred,
            gapCells = CAPTION_PLATE_GAP_CELLS,
        )
    }

    /**
     * 构造跨页接缝计划。横排按高切（上段落当前页余下高度，下段续下一页）；竖排按宽切
     * （右段落当前列带，左段续下一纵列）。任一段低于 [MIN_SEGMENT_CELLS] 返回 `null`，
     * 调用方改走整体换页，不切薄片。图注固定随末段（下段）落位。
     */
    private fun buildSeam(
        fit: Fit,
        plateNo: Int,
        bandW: Float,
        bandH: Float,
        freshW: Float,
        freshH: Float,
        direction: FlowDirection,
    ): SeamPlan? {
        val axis = if (direction == FlowDirection.HORIZONTAL) SeamAxis.HEIGHT_SEAM else SeamAxis.WIDTH_SEAM
        return when (axis) {
            SeamAxis.HEIGHT_SEAM -> {
                val upperH = minOf(fit.heightCells, bandH)
                val lowerH = fit.heightCells - upperH
                if (upperH < MIN_SEGMENT_CELLS || lowerH < MIN_SEGMENT_CELLS) return null
                val upperRect = RectCells((bandW - fit.widthCells) / 2f, 0f, fit.widthCells, upperH)
                val lowerRect = RectCells((freshW - fit.widthCells) / 2f, 0f, fit.widthCells, lowerH)
                SeamPlan(
                    axis = axis,
                    upper = SegmentPlan(segmentIndex = 0, rect = upperRect, continues = false),
                    lower = SegmentPlan(segmentIndex = 1, rect = lowerRect, continues = true),
                    sharedPlateNo = plateNo,
                    captionOnLower = true,
                )
            }
            SeamAxis.WIDTH_SEAM -> {
                val upperW = minOf(fit.widthCells, bandW)
                val lowerW = fit.widthCells - upperW
                if (upperW < MIN_SEGMENT_CELLS || lowerW < MIN_SEGMENT_CELLS) return null
                val upperRect = RectCells(bandW - upperW, 0f, upperW, fit.heightCells)
                // 竖排续段：下一纵列在新版心右侧的列向基准取版心高（列沿纵列方向堆叠），
                // 与横排高缝取版心宽居中的口径分开；断言口径见竖排宽缝单测。
                val lowerRect = RectCells(freshH - lowerW, 0f, lowerW, fit.heightCells)
                SeamPlan(
                    axis = axis,
                    upper = SegmentPlan(segmentIndex = 0, rect = upperRect, continues = false),
                    lower = SegmentPlan(segmentIndex = 1, rect = lowerRect, continues = true),
                    sharedPlateNo = plateNo,
                    captionOnLower = true,
                )
            }
        }
    }

    /** 兜底分支收口：统一构造 [UnplaceableFallback]，原因与详情非空。 */
    private fun fallback(reason: FallbackReason, detail: String): PlateFlowVerdict.UnplaceableFallback =
        PlateFlowVerdict.UnplaceableFallback(reason, detail)

    /** 图注文案预览截断长度：详情串里只留前缀，避免长注文撑爆留痕消息。 */
    private const val MAX_CAPTION_PREVIEW: Int = 12
}

// ─────────────────────────── 输入密封类型（不可变纯数据） ───────────────────────────

/** 排版方向：VERTICAL 竖排（列自右向左）；HORIZONTAL 横排（行自上而下）。 */
enum class FlowDirection {
    /** 竖排：文字沿纵列下行，列序右起左行。 */ VERTICAL,

    /** 横排：文字沿横行右行，行序自上而下。 */ HORIZONTAL,
}

/** 跨页策略：整体换页 / 允许跨页分割 / 图注必须与图同页。 */
enum class CrossPagePolicy {
    /** 只允许整体换页：图版不切开，当前页放不下就整块顺延。 */ WHOLE_ONLY,

    /** 允许跨页分割：图版可沿接缝切成上下（横排）或左右（竖排）两段续排。 */ SPLIT_ALLOWED,

    /** 图注必须与图同页：图版与图注作为一个整体带安置；无法同页走分离降级。 */ SAME_PAGE_AS_CAPTION,
}

/** 对齐基准：图版在落位带内的纵向对齐（顶 / 中 / 底）；横排水平居中，竖排落列带起点。 */
enum class AlignBaseline {
    /** 顶对齐：图版顶边贴落位带顶边。 */ TOP,

    /** 中对齐：图版纵向居中于落位带（默认）。 */ MIDDLE,

    /** 底对齐：图版底边贴落位带底边。 */ BOTTOM,
}

/** 图版块所在段的页位上下文提示：流内 / 页首 / 页尾；只影响独占档位归类，不改几何。 */
enum class PageAnchor {
    /** 流内：图版段在正文流中间，按段落独占处理。 */ FLOW,

    /** 页首：图版段起于页首带，判页首独占。 */ PAGE_TOP,

    /** 页尾：图版段止于页尾带，判页尾独占。 */ PAGE_BOTTOM,
}

/** 图版折算模式：保持原始比例 / 按目标比例裁切 / 留边信箱适配。 */
enum class FitMode {
    /** 未给目标比例，保持原始宽高比等比缩入。 */ PRESERVED_RATIO,

    /** 可裁切：按目标宽高比裁入框，裁去部分由渲染层执行。 */ CROPPED,

    /** 不可裁切但给了目标比例：保持原始比例缩入框，余白留边。 */ LETTERBOXED,
}

/** 跨页接缝轴：横排沿高切段；竖排沿宽切段。 */
enum class SeamAxis {
    /** 高缝：横排图版按高度切上下两段。 */ HEIGHT_SEAM,

    /** 宽缝：竖排图版按宽度切左右两段。 */ WIDTH_SEAM,
}

/** 兜底原因枚举；每条对应一条独立校验 / 不可解分支。 */
enum class FallbackReason {
    /** 版心 / 剩余空间 / 前序图号非法（非正或为负）。 */ INVALID_FRAME,

    /** 图版原始尺寸或目标比例非正。 */ PLATE_SIZE_NON_POSITIVE,

    /** 所在段行区间越界（首行 < 0 或末行 < 首行）。 */ LINE_RANGE_INVALID,

    /** 不可裁切图版超整页且缩到下限仍放不下。 */ NON_CROPPABLE_OVERFLOW,

    /** 等比缩放比例低于可读下限，继续压小影响辨识。 */ BELOW_MIN_SCALE,

    /** 图注宽 / 行高非正，注文无落格空间。 */ CAPTION_SIZE_INVALID,
}

/** 强制换页成因：当前页无余量 / 分割被策略禁止 / 图版加图注整带超高。 */
enum class BreakReason {
    /** 当前页剩余空间放不下整块，整体顺延下一页。 */ NO_ROOM_CURRENT_PAGE,

    /** 策略允许分割但片段低于最小尺寸，退回整体换页。 */ SPLIT_DISALLOWED,

    /** 图版与图注整带超高，须整体带到下一页同页安置。 */ CAPTION_PLATE_TOO_TALL,
}

/**
 * 图版规格（不可变纯数据；裁决函数只读它）。
 *
 * @param plateId 图版稳定标识；仅用于留痕文案，空串不阻断裁决。
 * @param origWidthCells 原始宽（格）；非正数属几何非法。
 * @param origHeightCells 原始高（格）；非正数属几何非法。
 * @param targetRatio 目标宽高比（宽 / 高）；`null` 表示保持原始比例。
 * @param canCrop 是否可裁切；不可裁切时保持原始比例，超出整页走兜底。
 * @param bodyLineStart 所在段首行下标（0 起）。
 * @param bodyLineEnd 所在段末行下标（不含）；须 ≥ [bodyLineStart]。
 * @param direction 正文排版方向（竖排 / 横排）。
 * @param caption 图注规格；`null` 或注文空白表示本块无图注层。
 */
data class PlateSpec(
    val plateId: String,
    val origWidthCells: Float,
    val origHeightCells: Float,
    val targetRatio: Float?,
    val canCrop: Boolean,
    val bodyLineStart: Int,
    val bodyLineEnd: Int,
    val direction: FlowDirection,
    val caption: CaptionSpec? = null,
)

/**
 * 图注规格（不可变纯数据；裁决函数只读它）。
 *
 * @param text 图注原文；空白按无图注层处理，字符不改写。
 * @param requiredSamePage 是否要求与图版同页；与策略 [CrossPagePolicy.SAME_PAGE_AS_CAPTION] 共同约束。
 * @param widthCells 图注单行宽（格）；非正数属规格非法。
 * @param lineHeightCells 图注带高（格）；缺省走 [PlateTextFlowArbiter.DEFAULT_CAPTION_LINE_CELLS]。
 */
data class CaptionSpec(
    val text: String,
    val requiredSamePage: Boolean,
    val widthCells: Float,
    val lineHeightCells: Float = PlateTextFlowArbiter.DEFAULT_CAPTION_LINE_CELLS,
)

/**
 * 混排上下文（不可变纯数据；裁决函数只读它）。
 *
 * @param contentWidthCells 整页版心宽（格）；非正数属几何非法。
 * @param contentHeightCells 整页版心高（格）；非正数属几何非法。
 * @param remainingWidthCells 当前页剩余宽（格）；负值属口径错误。
 * @param remainingHeightCells 当前页剩余高（格）；负值属口径错误。
 * @param precedingPlateNo 前一图编号（0 起）；本图编号 = 前序 + 1。
 * @param interPlateGapCells 连续两图气口（格）；只计一次，不与段间距叠加。
 * @param policy 跨页策略要求。
 * @param anchor 图版段页位上下文提示。
 * @param baseline 图版与行的对齐基准（顶 / 中 / 底）。
 */
data class FlowContext(
    val contentWidthCells: Float,
    val contentHeightCells: Float,
    val remainingWidthCells: Float,
    val remainingHeightCells: Float,
    val precedingPlateNo: Int,
    val interPlateGapCells: Float = PlateTextFlowArbiter.INTER_PLATE_GAP_CELLS,
    val policy: CrossPagePolicy = CrossPagePolicy.WHOLE_ONLY,
    val anchor: PageAnchor = PageAnchor.FLOW,
    val baseline: AlignBaseline = AlignBaseline.MIDDLE,
)

/**
 * 图版落位快照（不可变；渲染层逐块消费，拿不到内核可变状态）。
 *
 * @param plateNo 本图编号（前序 + 1）；跨页两段共用同一编号。
 * @param rect 最终占位矩形（格坐标，落位带局部原点左上）。
 * @param clearanceCells 与正文的最小气口（格）。
 * @param fit 折算模式（保持比例 / 裁切 / 留边）。
 * @param scaleRatio 等比缩放比例（1f = 未缩）。
 * @param align 对齐基准。
 */
data class PlatePlacement(
    val plateNo: Int,
    val rect: RectCells,
    val clearanceCells: Float,
    val fit: FitMode,
    val scaleRatio: Float,
    val align: AlignBaseline,
)

/**
 * 图注落位槽（不可变）。
 *
 * @param plateNo 归属图版编号；分离降级时仍与图版同号。
 * @param text 图注原文。
 * @param rect 图注矩形；顺延 / 降级未给位置时为 `null`。
 * @param samePage 是否与图版同页。
 * @param deferred 是否顺延到下一图版带（分离降级标记）。
 * @param gapCells 图注与图版气口（格）。
 */
data class CaptionSlot(
    val plateNo: Int,
    val text: String,
    val rect: RectCells?,
    val samePage: Boolean,
    val deferred: Boolean,
    val gapCells: Float,
)

/**
 * 跨页单段计划（不可变）。
 *
 * @param segmentIndex 段序：0 = 当前页首段，1 = 续下页末段。
 * @param rect 本段占位矩形（格坐标）。
 * @param continues 是否续上段；首段 `false`，末段 `true`。
 */
data class SegmentPlan(
    val segmentIndex: Int,
    val rect: RectCells,
    val continues: Boolean,
)

/**
 * 跨页接缝计划（不可变）。上下两段共用 [sharedPlateNo]；图注固定随末段
 * ([captionOnLower] = true)，不在接缝处重复编号。
 *
 * @param axis 接缝轴（横排高缝 / 竖排宽缝）。
 * @param upper 当前页首段矩形。
 * @param lower 续下页末段矩形。
 * @param sharedPlateNo 两段共用图版编号。
 * @param captionOnLower 图注是否随末段落位。
 */
data class SeamPlan(
    val axis: SeamAxis,
    val upper: SegmentPlan,
    val lower: SegmentPlan,
    val sharedPlateNo: Int,
    val captionOnLower: Boolean,
)

/**
 * 混排裁决封闭结果：六态互斥，禁 `null`。
 *
 * 视觉样式不在本件：图版墨色、底纹、辉光、裁切实际像素与绘制归后置皮肤 / 渲染层按裁决
 * 类型取值；本件只出几何落位与断开依据。
 */
sealed interface PlateFlowVerdict {

    /**
     * 行内嵌入：图版占高在行内带限内，骑进行内流，不另起独占块。
     *
     * @param seam 跨页接缝；行内嵌入恒为 `null`。
     */
    data class InlineEmbed(
        val plate: PlatePlacement,
        val caption: CaptionSlot?,
        val seam: SeamPlan? = null,
    ) : PlateFlowVerdict

    /**
     * 段落独占：图版超出行内带限，在所在段内独占一带，正文只在图版上下（竖排为左右列）流过。
     *
     * @param seam 跨页接缝计划；非空表示图版沿接缝两段续排。
     */
    data class ParagraphStandalone(
        val plate: PlatePlacement,
        val caption: CaptionSlot?,
        val seam: SeamPlan? = null,
    ) : PlateFlowVerdict

    /**
     * 页首页尾独占：图版段起于页首或止于页尾，独占页首 / 页尾带。
     *
     * @param anchor 页位锚点（页首 / 页尾）。
     * @param seam 跨页接缝；页首尾独占恒为 `null`。
     */
    data class PageStandalone(
        val anchor: PageAnchor,
        val plate: PlatePlacement,
        val caption: CaptionSlot?,
        val seam: SeamPlan? = null,
    ) : PlateFlowVerdict

    /**
     * 强制换页：当前页余量放不下整块，整体顺延下一页。本结论只给换页几何依据；
     * 切点提交与重排级别裁决归 [LayoutPipelineDirector] 及其分页预算件。
     *
     * @param nextPageBand 下一页整页版心带矩形。
     */
    data class ForceBreak(
        val plate: PlatePlacement,
        val caption: CaptionSlot?,
        val reason: BreakReason,
        val nextPageBand: RectCells,
    ) : PlateFlowVerdict

    /**
     * 图注与图分离降级：图版可单独落整页，但图注无法同页安置；图版先落，图注顺延下一图版带，
     * 编号仍续图版，显式留痕不静默丢注。
     */
    data class CaptionSeparatedDegraded(
        val plate: PlatePlacement,
        val deferredCaption: CaptionSlot,
        val reason: String,
    ) : PlateFlowVerdict

    /**
     * 无法安置兜底：输入非法 / 不可裁切超整页 / 缩到下限仍不可读；上层须先补数据、换图或
     * 扩页再排，不得把本态解释为「已安置」。
     */
    data class UnplaceableFallback(
        val reason: FallbackReason,
        val detail: String,
    ) : PlateFlowVerdict
}
