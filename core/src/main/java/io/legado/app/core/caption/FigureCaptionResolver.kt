package io.legado.app.core.caption

import kotlin.math.abs

/**
 * 章节正文「插图说明文字（图注）」识别、归属与位置裁决纯 JVM 内核（零平台依赖）。
 *
 * 为什么归 core：给定一章文本块序列（序号 / 文本 / 是否含图 / 图占位尺寸 / 缩进 / 字号级别 /
 * 居中 / 所属章）与正文字号基准，「是不是图注、属于哪张图、放在图哪一侧、置信度、哪条无图
 * 可挂」是不依赖绘制、不读时钟、不取网的规则决策；沉 core 可纯 JVM 单测，接线层只按结论
 * 调排版。不引入平台包与 ui 反向依赖（纯度闸
 * `data_scripts/check-core-purity.py` 机械判红），不引入任何渲染或平台类型。
 *
 * 识别依据（逐条可回源 / 兜底，误判边界见常量 KDoc）：短句长度超限判正文；前缀
 * 「插图 / 示意图 / 示意 / 图 / 注：」为信号，其中「注：」是弱前缀（可能是页末脚注，无邻近
 * 图或为句号长句时归正文 / 脚注域）；邻近图限前后 [NEARBY_IMAGE_WINDOW] 块同章；字号 ≤
 * 正文 × [CAPTION_FONT_RATIO_MAX] 为小字档；居中 / 缩进参与侧注判定；句末标点长句判正文。
 *
 * 归属口径：一注只挂一图；一图多注按块序合并，第二条起标 `merged` 留痕；无图可挂进孤立
 * 清单不丢弃；跨章不许归属；多图同距夹注歧义不替选，带回候选图块序数。空输入 / 基准字号
 * 非法 / 空注 / 超长注 / 十万块级规模 / 重复序号全部落封闭 [CaptionReport] 分支或显式降级
 * 留痕，禁 `null` 兜底、禁静默降级、禁抛异常；纯函数确定性：同入参两次逐字段一致。
 */
object FigureCaptionResolver {

    /** 图注短句长度上限（字符，含本值可判图注）。兜底：规格未给字数上限，60 字以上按正文长句处置，前缀不救回。 */
    const val MAX_CAPTION_LENGTH: Int = 60

    /** 句末标点长句判正文的字数下限（含本值）。兜底：达到本长度且带 。！？ 结尾按正文叙述句处置。 */
    const val PERIOD_SENTENCE_MIN_LENGTH: Int = 20

    /**
     * 图注小字档字号相对正文的最大比例：≤ 正文 × 此比例才算小字信号。
     * 回源：`docs/落文-规格切片/切片-09-阅读页竖排.md:7` 正文 18sp、注音小字 10sp（10/18≈0.556）；
     * 0.75 为兜底上沿；P2 同屏字号不超过 3 档（正文 / 图注小字 / 标题）。
     */
    const val CAPTION_FONT_RATIO_MAX: Double = 0.75

    /** 归属搜索窗：注前后各 N 块内的同章图才作候选；超窗即孤立。兜底：2 块容得下「图—短说明—注」。 */
    const val NEARBY_IMAGE_WINDOW: Int = 2

    /** 图注前缀表（长到短匹配，避免「图」先吃掉「插图 / 示意图」）；全半角冒号并列。 */
    private val CAPTION_PREFIXES: List<String> = listOf("插图", "示意图", "示意", "图", "注：", "注:")

    /** 句末标点集合：命中即参与「句号长句判正文」判定。 */
    private val SENTENCE_END_PUNCTUATION: CharArray = charArrayOf('。', '！', '？', '!', '?')

    /**
     * 章节文本块快照（只读入参，本件不回写）。
     *
     * @param sequenceNo 原始序号；允许重复，定位以列表序数 [blockIndex] 为准。
     * @param text 块文本；空串 / 纯空白走空注降级留痕，不抛异常。
     * @param hasImage 是否含图标记；`true` 为图块，不参与图注识别。
     * @param imageWidthCells 图占位宽（格）；`null` / 非正表示未给宽尺寸。
     * @param imageHeightCells 图占位高（格）；`null` / 非正表示未给高尺寸。
     * @param indent 缩进（格，可为负侧偏移）；`null` 未给缩进。
     * @param fontSizeLevel 字号级别；`null` 记中性，不参与小字信号。
     * @param centered 是否居中标记；侧注 / 居中信号依据之一。
     * @param chapterId 所属章标识；空串继承入口 [resolve] 的 chapterId；跨章不归属。
     */
    data class CaptionBlock(
        val sequenceNo: Int,
        val text: String,
        val hasImage: Boolean,
        val imageWidthCells: Double? = null,
        val imageHeightCells: Double? = null,
        val indent: Double? = null,
        val fontSizeLevel: Double? = null,
        val centered: Boolean = false,
        val chapterId: String = "",
    )

    /** 放置位置封闭三态：图上 / 图下 / 侧注；侧注左右栏方向由上层版面层裁决。 */
    enum class Placement {
        /** 注块在图块之前。 */
        ABOVE,
        /** 注块在图块之后；最常见图注位。 */
        BELOW,
        /** 缩进呈侧带偏移的侧注；左右归属不在本件裁决。 */
        SIDE,
    }

    /** 置信度三档：信号越多越高；LOW 仍判图注但提示接线层复核。 */
    enum class Confidence {
        /** 三条及以上信号齐备。 */
        HIGH,
        /** 两条信号支撑。 */
        MEDIUM,
        /** 单条弱信号支撑，须复核。 */
        LOW,
    }

    /** 孤立图注原因封闭枚举：超窗 / 跨章 / 歧义 / 空注四类，接线层按码回源处置。 */
    enum class OrphanReason {
        /** 窗内无同章图可挂（含全章无图）。 */
        NO_IMAGE_IN_WINDOW,

        /** 候选图与注分属不同章；跨章不许归属。 */
        CROSS_CHAPTER,

        /** 多图同距夹注，歧义不替选，候选见图块序数清单。 */
        AMBIGUOUS_MULTI_IMAGE,

        /** 空串 / 纯空白注：留痕不丢弃，待上层补文本。 */
        BLANK_OR_EMPTY,
    }

    /**
     * 一张图的归属结果：图块定位 + 挂到它名下的全部图注（按块序）。
     *
     * @param figureId 章内图序编号 `fig-1` 起，按图块出现序稳定编号。
     * @param imageBlockIndex 图块在入参列表中的序数（0 起）。
     * @param imageSequenceNo 图块原始序号（可能重复，仅留痕对照）。
     * @param captions 挂本图下的图注；一图多注第二条起 [AttachedCaption.merged] = true。
     */
    data class ResolvedFigure(
        val figureId: String,
        val imageBlockIndex: Int,
        val imageSequenceNo: Int,
        val captions: List<AttachedCaption>,
    )

    /**
     * 已归属图注：定位、文本、放置位置、置信度、命中信号与合并标记。
     *
     * @param blockIndex 注块列表序数（0 起，稳定定位键）。
     * @param sequenceNo 注块原始序号（留痕对照，可能重复）。
     * @param imageBlockIndex 所挂图块序数；归属在识别阶段定死，归并阶段不再反推。
     * @param text 注文本（原样保留，不改写字符）。
     * @param signals 命中信号名（prefix / small-font / centered / near-image），供回源核对。
     * @param merged 一图多注时是否为合并进同一图的后续注。
     */
    data class AttachedCaption(
        val blockIndex: Int,
        val sequenceNo: Int,
        val imageBlockIndex: Int,
        val text: String,
        val placement: Placement,
        val confidence: Confidence,
        val signals: List<String>,
        val merged: Boolean,
    )

    /**
     * 未归属（孤立）图注：不丢弃，带原因与候选图块序数留痕。
     *
     * @param candidateBlockIndices 歧义 / 超窗候选图块序数；无候选为空表。
     * @param detail 人类可读明细（距离、章标识、候选序数等）。
     */
    data class OrphanCaption(
        val blockIndex: Int,
        val sequenceNo: Int,
        val text: String,
        val reason: OrphanReason,
        val candidateBlockIndices: List<Int>,
        val confidence: Confidence,
        val detail: String,
    )

    /** 单条处置留痕：块序数 + 动作 + 细节；排版不是黑盒，接线层按此回源核对。 */
    data class CaptionTrace(
        val blockIndex: Int,
        val action: String,
        val detail: String,
    )

    /** 解析封闭结论：正常解析 / 空输入 / 基准字号非法三态，穷尽无遗漏。 */
    sealed class CaptionReport {

        /** 解析完成：图归属清单 + 孤立图注清单 + 留痕；两清单均可为空（无图无注）。 */
        data class Resolved(
            val figures: List<ResolvedFigure>,
            val orphanCaptions: List<OrphanCaption>,
            val traces: List<CaptionTrace>,
        ) : CaptionReport()

        /** 空输入：块序列为空；不进入逐项识别。 */
        data class EmptyInput(val reason: String) : CaptionReport()

        /** 基准字号非法：正文字号 ≤ 0 或非有限值；小字比例无参照，整版拒绝交接线层修值。 */
        data class InvalidBaseline(val bodyFontSize: Double, val reason: String) : CaptionReport()
    }

    /** 识别中间态：是否判图注、命中信号、置信度、拒判原因。 */
    private data class Classification(
        val isCaption: Boolean,
        val signals: List<String>,
        val confidence: Confidence,
        val rejectReason: String?,
    )

    /**
     * 章节图注解析入口：块序列 + 正文字号基准 → 封闭结论。
     * 分支顺序：空输入 → 基准字号校验 → 建图块索引 → 逐块识别 → 归属 / 合并 / 孤立留痕。
     * 纯函数：不改入参、不读时钟与网络；同入参两次调用逐字段一致。
     */
    fun resolve(
        blocks: List<CaptionBlock>,
        bodyFontSize: Double,
        chapterId: String = "",
    ): CaptionReport {
        if (blocks.isEmpty()) {
            return CaptionReport.EmptyInput("块序列为空：共 0 块，不进入逐项图注识别。")
        }
        if (!bodyFontSize.isFinite() || bodyFontSize <= 0.0) {
            return CaptionReport.InvalidBaseline(
                bodyFontSize = bodyFontSize,
                reason = "正文字号基准 $bodyFontSize 非法（须 > 0 且为有限值），小字比例无参照。",
            )
        }

        val traces = ArrayList<CaptionTrace>()
        recordDuplicateSequenceNos(blocks, traces)

        val imageIndices = blocks.indices.filter { blocks[it].hasImage }
        val captions = ArrayList<AttachedCaption>()
        val orphans = ArrayList<OrphanCaption>()

        for (index in blocks.indices) {
            val block = blocks[index]
            if (block.hasImage) continue

            val effectiveChapter = block.chapterId.ifBlank { chapterId }
            val trimmed = block.text.trim()

            // 空串 / 纯空白：留痕进孤立清单，不抛异常、不静默丢弃。
            if (trimmed.isEmpty()) {
                orphans += OrphanCaption(
                    blockIndex = index,
                    sequenceNo = block.sequenceNo,
                    text = block.text,
                    reason = OrphanReason.BLANK_OR_EMPTY,
                    candidateBlockIndices = emptyList(),
                    confidence = Confidence.LOW,
                    detail = "文本为空串或纯空白，待上层补注文。",
                )
                traces += CaptionTrace(index, "orphan-blank", "空注留痕，未挂任何图。")
                continue
            }

            val classification = classify(index, block, trimmed, bodyFontSize, blocks, effectiveChapter)
            if (!classification.isCaption) {
                traces += CaptionTrace(index, "reject-body", classification.rejectReason ?: "未命中图注信号")
                continue
            }
            traces += CaptionTrace(index, "recognize", "判为图注；信号：${classification.signals.joinToString("、")}")

            attachOrOrphan(index, block, trimmed, effectiveChapter, classification, imageIndices, blocks, captions, orphans, traces)
        }

        val figures = mergeByFigure(imageIndices, blocks, captions)
        figures.forEach { figure ->
            figure.captions.forEach { caption ->
                traces += CaptionTrace(
                    caption.blockIndex,
                    if (caption.merged) "merge" else "attach",
                    "挂到 ${figure.figureId}（图块序数 ${figure.imageBlockIndex}），位置 ${caption.placement}，置信度 ${caption.confidence}。",
                )
            }
        }

        return CaptionReport.Resolved(
            figures = figures,
            orphanCaptions = orphans.sortedBy { it.blockIndex },
            traces = traces.toList(),
        )
    }

    /**
     * 逐块识别：先过硬否定（超长 / 句号长句），再按信号打分定置信度。
     * 信号名：prefix / small-font / centered / near-image；邻域直扫，十万块级仍为 O(N)。
     */
    private fun classify(
        index: Int,
        block: CaptionBlock,
        trimmed: String,
        bodyFontSize: Double,
        blocks: List<CaptionBlock>,
        effectiveChapter: String,
    ): Classification {
        if (trimmed.length > MAX_CAPTION_LENGTH) {
            return Classification(false, emptyList(), Confidence.LOW,
                "长度 ${trimmed.length} 超图注短句上限 $MAX_CAPTION_LENGTH，判正文。")
        }
        if (trimmed.last() in SENTENCE_END_PUNCTUATION && trimmed.length >= PERIOD_SENTENCE_MIN_LENGTH) {
            return Classification(false, emptyList(), Confidence.LOW,
                "句末标点长句（${trimmed.length} 字 ≥ $PERIOD_SENTENCE_MIN_LENGTH），按正文叙述句处置。")
        }

        val hasPrefix = matchesPrefix(trimmed)
        val smallFont = block.fontSizeLevel != null &&
            block.fontSizeLevel!!.isFinite() &&
            block.fontSizeLevel!! <= bodyFontSize * CAPTION_FONT_RATIO_MAX
        val nearImage = neighborImages(index, blocks, effectiveChapter).isNotEmpty()

        val signals = ArrayList<String>()
        if (hasPrefix) signals += "prefix"
        if (smallFont) signals += "small-font"
        if (block.centered) signals += "centered"
        if (nearImage) signals += "near-image"

        // 判图注：前缀命中；或小字 +（居中 / 邻近图）；或居中 + 邻近图。其余信号不足判正文。
        val recognized = hasPrefix || (smallFont && (block.centered || nearImage)) || (block.centered && nearImage)
        if (!recognized) {
            return Classification(false, signals.toList(), Confidence.LOW,
                "信号不足（${signals.ifEmpty { "无" }}），判正文。")
        }

        val confidence = when {
            signals.size >= 3 -> Confidence.HIGH
            signals.size == 2 -> Confidence.MEDIUM
            else -> Confidence.LOW
        }
        return Classification(true, signals.toList(), confidence, null)
    }

    /** 前缀匹配：长前缀优先；「注：」弱前缀只记信号，归属仍受邻近图与章口径约束。 */
    private fun matchesPrefix(text: String): Boolean = CAPTION_PREFIXES.any { text.startsWith(it) }

    /** 章标识相等：两侧皆空视为同章（未给章标识的兜底口径）。 */
    private fun sameChapter(imageChapter: String, captionChapter: String): Boolean =
        imageChapter.ifBlank { "" } == captionChapter.ifBlank { "" }

    /** 邻域窗内同章图块序数；只扫 ±[NEARBY_IMAGE_WINDOW]，不遍历全表。 */
    private fun neighborImages(index: Int, blocks: List<CaptionBlock>, chapter: String): List<Int> {
        val lo = maxOf(0, index - NEARBY_IMAGE_WINDOW)
        val hi = minOf(blocks.lastIndex, index + NEARBY_IMAGE_WINDOW)
        return (lo..hi).filter { blocks[it].hasImage && sameChapter(blocks[it].chapterId, chapter) }
    }

    /**
     * 归属裁决：窗内同章候选图 → 唯一候选挂图；同距多图歧义落孤立；跨章 / 超窗落孤立。
     */
    private fun attachOrOrphan(
        index: Int,
        block: CaptionBlock,
        trimmed: String,
        effectiveChapter: String,
        classification: Classification,
        imageIndices: List<Int>,
        blocks: List<CaptionBlock>,
        captions: ArrayList<AttachedCaption>,
        orphans: ArrayList<OrphanCaption>,
        traces: ArrayList<CaptionTrace>,
    ) {
        val candidates = neighborImages(index, blocks, effectiveChapter)
        val sameChapterImages = imageIndices.filter { sameChapter(blocks[it].chapterId, effectiveChapter) }

        if (candidates.isEmpty()) {
            // 全表无图 → 窗内无图；表内有图但同章一张都没有 → 候选图属跨章；
            // 同章有图却不在邻域窗内 → 窗内无同章图。
            val reason = when {
                imageIndices.isEmpty() -> OrphanReason.NO_IMAGE_IN_WINDOW
                sameChapterImages.isEmpty() -> OrphanReason.CROSS_CHAPTER
                else -> OrphanReason.NO_IMAGE_IN_WINDOW
            }
            orphans += OrphanCaption(
                blockIndex = index,
                sequenceNo = block.sequenceNo,
                text = trimmed,
                reason = reason,
                candidateBlockIndices = imageIndices,
                confidence = classification.confidence,
                detail = when (reason) {
                    OrphanReason.CROSS_CHAPTER -> "候选图分属别章（本注章「$effectiveChapter」）；跨章不许归属。"
                    OrphanReason.NO_IMAGE_IN_WINDOW ->
                        if (imageIndices.isEmpty()) "全章无图，注无图可挂。"
                        else "窗内（前后各 $NEARBY_IMAGE_WINDOW 块）无同章图，注孤立。"
                    else -> "无图可挂。"
                },
            )
            traces += CaptionTrace(index, "orphan", "孤立：$reason")
            return
        }

        val distances = candidates.map { it to abs(it - index) }
        val minDistance = distances.minOf { it.second }
        val tied = distances.filter { it.second == minDistance }.map { it.first }

        if (tied.size >= 2) {
            orphans += OrphanCaption(
                blockIndex = index,
                sequenceNo = block.sequenceNo,
                text = trimmed,
                reason = OrphanReason.AMBIGUOUS_MULTI_IMAGE,
                candidateBlockIndices = tied,
                confidence = Confidence.LOW,
                detail = "多图同距夹注（候选图块序数 ${tied.joinToString("、")}，距离 $minDistance），歧义不替选。",
            )
            traces += CaptionTrace(index, "orphan-ambiguous", "歧义候选：${tied.joinToString("、")}")
            return
        }

        val target = tied.first()
        captions += AttachedCaption(
            blockIndex = index,
            sequenceNo = block.sequenceNo,
            imageBlockIndex = target,
            text = trimmed,
            placement = resolvePlacement(block, index, target),
            confidence = classification.confidence,
            signals = classification.signals,
            merged = false,
        )
    }

    /**
     * 位置裁决：显式非零缩进判侧注；否则按块序——注在图前为图上，注在图后为图下。
     * 侧注左右栏方向不在本件裁决，归上层版面层。
     */
    private fun resolvePlacement(block: CaptionBlock, captionIndex: Int, imageIndex: Int): Placement {
        val indent = block.indent
        if (indent != null && indent.isFinite() && indent != 0.0) return Placement.SIDE
        return if (captionIndex < imageIndex) Placement.ABOVE else Placement.BELOW
    }

    /**
     * 按图块归并一图多注：归属图索引已在 [attachOrOrphan] 定死，分组直取；同图下注按块序
     * 排列，第二条起标 merged；图序编号按图块出现序稳定。
     */
    private fun mergeByFigure(
        imageIndices: List<Int>,
        blocks: List<CaptionBlock>,
        captions: List<AttachedCaption>,
    ): List<ResolvedFigure> {
        val grouped = captions.groupBy { it.imageBlockIndex }
        val figures = ArrayList<ResolvedFigure>()
        imageIndices.forEachIndexed { seq, imageIndex ->
            val list = grouped[imageIndex].orEmpty().sortedBy { it.blockIndex }
            if (list.isEmpty()) return@forEachIndexed
            val mergedList = list.mapIndexed { pos, caption ->
                if (pos > 0 && !caption.merged) caption.copy(merged = true) else caption
            }
            figures += ResolvedFigure(
                figureId = "fig-${seq + 1}",
                imageBlockIndex = imageIndex,
                imageSequenceNo = blocks[imageIndex].sequenceNo,
                captions = mergedList,
            )
        }
        return figures.sortedBy { it.imageBlockIndex }
    }

    /** 重复序号留痕：同一原始序号第二次起记 trace；不阻止解析，定位仍以列表序数为准。 */
    private fun recordDuplicateSequenceNos(blocks: List<CaptionBlock>, traces: ArrayList<CaptionTrace>) {
        val seen = HashSet<Int>()
        for ((index, block) in blocks.withIndex()) {
            if (!seen.add(block.sequenceNo)) {
                traces += CaptionTrace(index, "duplicate-seq",
                    "原始序号 ${block.sequenceNo} 重复出现；定位以列表序数 $index 为准。")
            }
        }
    }
}
