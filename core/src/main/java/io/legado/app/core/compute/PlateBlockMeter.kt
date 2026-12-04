package io.legado.app.core.compute

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * 正文图版块识别与块高量算（PlateBlockMeter，纯 JVM 内核，零平台依赖）。
 *
 * 〔定位〕排版引擎柱的图版前置件：切段产物里的图版候选块，先由本件判「这是什么块、该占多
 * 少格高」，再交混排裁决与分页预算。本件只做**识别 + 等价比高 / 占位数量算**：不排版、
 * 不断页、不解码位图、不做实际缩放渲染、不读时钟 / 网络 / 随机 / 平台图形栈，只出数学结果
 * 与不可变结论。
 *
 * 〔规格锚定〕
 * - 切片-09:7「正文 18sp，行距 = 字号 × 1.8，列间距 = 字号 × 2.5」：字身基准像素与正文行高
 *   口径由此来；本件不读密度，字身像素基准由接线层折算后经 [MeterFrame.bodySizePx] 传入。
 * - 切片-09:12「保留 Legado 文本解析/分章/分页/翻页能力」：本件承接切段产物，只补旧排版层
 *   丢掉的「图版块识别 + 占位高度」一环，不重造解析 / 分章。
 * - 落文-原文-04:187「阅读页排版时（分页阶段），逐字扫描正文」：块高是分页阶段逐字扫描的
 *   几何输入；本件结论供分页估算，不反推页号落点。
 *
 * 〔与既有件划界〕
 * - [ParagraphSegmenter]：只切段并把图版占位段标 `PLATE_PLACEHOLDER`、留 `marker`；本件消费
 *   其段清单做识别与量高，不重做切分。切段缺位时可走 [measureLines] 退化纯文本行入口。
 * - [PlateTextFlowArbiter]（W299）：消费本件给出的块类型与可绘格高，裁决行内 / 独占 / 跨页 /
 *   图注落位；本件不判摆放档位、不产跨页接缝、不提交换页切点。
 * - `core/caption/FigureCaptionResolver`：识别哪一段是图注、归属哪张图；本件只按已归属的图注
 *   文本量图注带高与同带 / 分离规则，不重做归属配对。
 * - [SealStampLayout] / [BookPlateLayout]：印章字面落位、书封题签版式归其件；本件只把小块
 *   识别为 [BlockKind.SEAL] 并给占格高，不推演印文布局。
 * - [LayoutPipelineDirector]：页级流水与失败态路由归其件；本件出的块高供 `ImageBlock` 预留
 *   版位估算，不遍历章内块序列分页。
 *
 * 〔单位口径〕格（一字身 = 1 格），与 [LineBreakPolicy] / [PlateTextFlowArbiter] 同口径；
 * px ↔ 格的换算基准是 [MeterFrame.bodySizePx]（一字身像素），dp / sp ↔ px 的密度换算归接线层。
 * 决策数据不可变；同一输入两次量算逐项相等；禁 `null` 兜底、禁静默降级、禁负高 / NaN、
 * 禁裸抛运行时异常；量不出高度时走保守估值分支并显式标 [PlateBlockReading.estimated]。
 */
object PlateBlockMeter {

    // ─────────────────────────── 常量区（阈值 / 系数集中一处，分支不散落魔法数） ───────────────────────────

    /**
     * 缺省 DPI：资源未给有效 DPI 时的兜底值。兜底理由：规格切片未给电子书图版 DPI 口径；
     * 取屏幕常见 96 dpi 作留痕基准。本件 px → 格换算以 [MeterFrame.bodySizePx] 为基准，DPI
     * 仅作物理尺寸留痕与后续密度校准，缺失不阻断量算，标 [EstimateReason.DPI_MISSING]。
     */
    const val DEFAULT_DPI: Int = 96

    /** 缺省字身基准像素（px）：接线层未传时按切片-09:7 正文 18sp 取值；纯内核不读屏密度。 */
    const val DEFAULT_BODY_SIZE_PX: Float = 18f

    /**
     * 最小可读块高（格）：任何非丢弃块量算结果不得低于一字身；低于此值按本值收口，避免
     * 碎块占不出版位。兜底理由：规格未给插图最小占位；参照行内字身一格为可读下限。
     */
    const val MIN_READABLE_HEIGHT_CELLS: Float = 1.0f

    /**
     * 内联小图标尺寸上限（格）：折算后宽、高均不超过此值才判 [BlockKind.INLINE_ICON]。
     * 口径对齐 [PlateTextFlowArbiter.INLINE_BAND_MAX_CELLS]（两行字身内骑进行内带）。
     */
    const val INLINE_ICON_MAX_CELLS: Float = 2.0f

    /**
     * 印章小块尺寸上限（格）：近方形且边长不超过此值才判 [BlockKind.SEAL]。
     * 口径对齐 [BookPlateLayout.DEFAULT_SEAL_WIDTH_CELLS]（一字半见方）。
     */
    const val SEAL_MAX_CELLS: Float = 1.5f

    /** 印章近方形比例下沿（宽 / 高）：低于此值视为竖长条，不按印章判。兜底取值，规格未给。 */
    const val SEAL_RATIO_MIN: Float = 0.6f

    /** 印章近方形比例上沿（宽 / 高）：高于此值视为横长条，不按印章判。兜底取值，规格未给。 */
    const val SEAL_RATIO_MAX: Float = 1.67f

    /**
     * 极端宽高比阈值（长边 / 短边）：超过此值判极端比例，夹回可读比例带并标
     * [EstimateReason.EXTREME_RATIO]。兜底理由：派单口径 1:16 / 16:1；更极端的长条在版心内
     * 等比缩图会细成线，不继续压小，按比例带夹取留痕。
     */
    const val EXTREME_RATIO: Float = 16.0f

    /** 图版与图注气口（格）：口径对齐 [PlateTextFlowArbiter.CAPTION_PLATE_GAP_CELLS]。 */
    const val CAPTION_PLATE_GAP_CELLS: Float = 0.5f

    /** 图注单行带高（格）：图注为小字档，一行一字身内；口径对齐 Arbiter 缺省图注行高。 */
    const val DEFAULT_CAPTION_LINE_CELLS: Float = 1.0f

    /**
     * 正文 / 题跋文字行高（格）：切片-09:7「行距 = 字号 × 1.8」，一字身 × 1.8 行高。
     */
    const val BODY_LINE_HEIGHT_CELLS: Float = 1.8f

    /**
     * 单块最大高占可用叠放轴比例：图版加图注带超过可用叠放轴 × 此比例即触发图注分离评估。
     * 兜底理由：规格未给单图占页上限；留 15% 气口给相邻正文与页边，取 0.85。
     */
    const val MAX_BLOCK_HEIGHT_RATIO: Float = 0.85f

    /**
     * 尺寸缺失时的兜底版宽（格）：原始像素宽 / 高为 0 或缺省时按此保守预算宽。兜底理由：
     * 规格未给无尺寸图版占位；参照古籍半幅插图常见横宽，取 8 格，宁宽勿窄避免后续压字。
     */
    const val FALLBACK_PLATE_WIDTH_CELLS: Float = 8.0f

    /** 尺寸缺失时的兜底版高（格）：与兜底宽配成 4:3 常规插图比例；同 [FALLBACK_PLATE_WIDTH_CELLS]。 */
    const val FALLBACK_PLATE_HEIGHT_CELLS: Float = 6.0f

    /** 浮点比较容差（格）：与 Arbiter 同口径 1e-6，避免「恰好塞下」被误判溢出。 */
    private const val SQUEEZE_EPSILON: Float = 1e-6f

    // ─────────────────────────── 枚举与输入密封类型 ───────────────────────────

    /**
     * 图版块识别结论（五类互斥）。
     * 与 W299 [PlateTextFlowArbiter] 的对应：[REAL_PLATE] 走段落 / 页首尾独占档；[INLINE_ICON]
     * 走行内嵌入档；[SEAL] 按小块随文避让；[COLOPHON_TEXT] 回文字流不走图版流；
     * [DISCARDED_MARKER] 不占位、不进流。
     */
    enum class BlockKind {
        /** 真图版：有有效位图尺寸、比例正常，独立占版位。 */ REAL_PLATE,

        /** 内联小图标：折算后两维均在内联限内，可骑进行内带。 */ INLINE_ICON,

        /** 印章：近方形小块（或上游明示印章信号），按印章避让口径占格。 */ SEAL,

        /** 题跋文字块：无可排位图资源，块体是题跋 / 题记纯文字，按文字行高量算。 */ COLOPHON_TEXT,

        /** 伪图版标记：占位标记无对应资源且无文字可排，丢弃不占位。 */ DISCARDED_MARKER,
    }

    /** 保守估值成因枚举；[estimated] = (reason != [EstimateReason.NONE])。 */
    enum class EstimateReason {
        /** 量算口径完整，无兜底。 */ NONE,

        /** 图版 id 缺失：资源未挂上稳定标识，结论按降级口径留痕。 */ ID_MISSING,

        /** 原始像素尺寸缺失或为 0：按兜底版尺寸保守预算。 */ SIZE_MISSING,

        /** 宽高比极端（长边 / 短边 > [EXTREME_RATIO]）：已夹回可读比例带。 */ EXTREME_RATIO,

        /** DPI 缺失或非正：按缺省 DPI 留痕，换算基准仍取字身像素。 */ DPI_MISSING,

        /** 版心 / 几何输入非法：已夹到最小可用带，结论待上层补数据复核。 */ GEOMETRY_FALLBACK,
    }

    /** 上游资源索引给的块类信号；UNKNOWN 时由本件按几何 + 标记独立判定。 */
    enum class BlockHint {
        /** 未给信号：纯几何判定。 */ UNKNOWN,

        /** 上游明示图版。 */ PLATE,

        /** 上游明示行内小图标。 */ ICON,

        /** 上游明示印章 / 封泥。 */ SEAL,

        /** 上游明示题跋 / 题记文字块。 */ TEXT,
    }

    /**
     * 章内资源索引条目（不可变纯数据；量算函数只读它）。
     *
     * @param plateId 图版稳定标识；空串 / 空白按 id 缺失降级，不阻断量算。
     * @param pixelWidth 原始像素宽；`null` / 非正表示未给有效宽尺寸。
     * @param pixelHeight 原始像素高；`null` / 非正表示未给有效高尺寸。
     * @param dpi 图版 DPI；`null` / 非正表示 DPI 缺失，标 [EstimateReason.DPI_MISSING]。
     * @param canCrop 是否可裁切；本件只留痕，裁切执行归渲染层 / W299 裁决。
     * @param captionText 已归属图注文本；`null` / 空白表示本块无图注层。归属识别归图注件。
     * @param hint 上游块类信号；`UNKNOWN` 由本件几何判定。
     * @param marker 与切段占位标记串对应的原文标记；用于按标记挂接资源。
     */
    data class PlateResourceEntry(
        val plateId: String,
        val pixelWidth: Int?,
        val pixelHeight: Int?,
        val dpi: Int?,
        val canCrop: Boolean,
        val captionText: String? = null,
        val hint: BlockHint = BlockHint.UNKNOWN,
        val marker: String? = null,
    )

    /**
     * 量算版心框架（不可变）。
     *
     * @param direction 排版方向：VERTICAL 竖排（叠放轴为列高）；HORIZONTAL 横排（叠放轴为行高）。
     * @param availableWidthCells 可用横截轴长（格）：横排行宽 / 竖排列宽；非正按最小带收口并标估。
     * @param availableStackCells 可用叠放轴长（格）：横排行高 / 竖排列高；非正同上。
     * @param bodySizePx 一字身基准像素（px）；非正按 [DEFAULT_BODY_SIZE_PX] 收口。
     */
    data class MeterFrame(
        val direction: FlowDirection,
        val availableWidthCells: Float,
        val availableStackCells: Float,
        val bodySizePx: Float = DEFAULT_BODY_SIZE_PX,
    )

    /**
     * 缩放 / 兜底策略参数（不可变）。
     *
     * @param dpiFallback DPI 缺失时的兜底值；默认 [DEFAULT_DPI]。
     * @param allowCaptionSeparation 图注超高时是否允许分离顺延；`false` 则图注并入块带、超高留痕。
     * @param maxBlockHeightRatio 单块最大高占叠放轴比例；默认 [MAX_BLOCK_HEIGHT_RATIO]。
     */
    data class MeterStrategy(
        val dpiFallback: Int = DEFAULT_DPI,
        val allowCaptionSeparation: Boolean = true,
        val maxBlockHeightRatio: Float = MAX_BLOCK_HEIGHT_RATIO,
    )

    /**
     * 退化纯文本行描述（切段件缺位时的输入口径；不可变）。
     *
     * @param index 行序（章内 0 起）。
     * @param text 行文本；空白按无文字层处理。
     * @param hasImage 是否含图标记；`true` 即候选块。
     * @param marker 图版占位标记串；无标记为 `null`。
     * @param fontSizeLevel 字号级别（小字档信号参考）；`null` 记中性。
     * @param centered 是否居中标记；留痕给后续版面层，本件不改几何。
     */
    data class TextLine(
        val index: Int,
        val text: String,
        val hasImage: Boolean,
        val marker: String? = null,
        val fontSizeLevel: Float? = null,
        val centered: Boolean = false,
    )

    /**
     * 图注量算结论（不可变）。
     *
     * @param text 图注原文。
     * @param lineCount 折算行数（按横截轴长逐行折行，≥0）。
     * @param lineHeightCells 图注单行带高（格）。
     * @param includedInBlock 图注是否并入本块带高；`false` 表示分离顺延。
     * @param deferred 是否顺延到下一图版带（分离降级标记）。
     * @param gapCells 图注与图版气口（格）。
     */
    data class CaptionReading(
        val text: String,
        val lineCount: Int,
        val lineHeightCells: Float,
        val includedInBlock: Boolean,
        val deferred: Boolean,
        val gapCells: Float,
    )

    /**
     * 单图版块量算结论（不可变；分页估算与 W299 裁决逐块消费）。
     *
     * @param blockIndex 候选块在输入清单中的序数（0 起）。
     * @param segmentOffset 回源段首字符下标（纯文本行入口取行序值）。
     * @param kind 五类识别结论。
     * @param plateId 图版标识；缺失为空串。
     * @param measuredWidthCells 折算后横截轴占位宽（格）；丢弃块为 0。
     * @param measuredHeightCells 折算后叠放轴占位高（格）；丢弃块为 0，其余 ≥ [MIN_READABLE_HEIGHT_CELLS]。
     * @param occupancyCells 分页估算占位数（叠放轴格数；含并入图注带）。
     * @param estimated 是否保守估值；`true` 时 [estimateReason] 非 [EstimateReason.NONE]。
     * @param estimateReason 估值成因；无兜底为 [EstimateReason.NONE]。
     * @param caption 图注量算结论；无图注为 `null`。
     * @param canCrop 是否可裁切（资源索引留痕）。
     * @param scaleRatio 等比缩放比（1f = 未放大；小图不放大）。
     * @param note 判定口径短句（中文，可直接展示核对）。
     */
    data class PlateBlockReading(
        val blockIndex: Int,
        val segmentOffset: Int,
        val kind: BlockKind,
        val plateId: String,
        val measuredWidthCells: Float,
        val measuredHeightCells: Float,
        val occupancyCells: Float,
        val estimated: Boolean,
        val estimateReason: EstimateReason,
        val caption: CaptionReading?,
        val canCrop: Boolean,
        val scaleRatio: Float,
        val note: String,
    )

    // ─────────────────────────── 主入口 ───────────────────────────

    /**
     * 按切段产物量算章内全部图版候选块。
     *
     * 候选筛选：段类型为 `PLATE_PLACEHOLDER` 或带占位标记；正文 / 诗行 / 引文 / 注释 / 空行
     * 不进入本件结论。校验顺序：框架收口 → 资源挂接 → 块类识别 → 几何折算 → 图注带规则 →
     * 兜底收口。纯函数：同入参两次逐字段一致，不抛运行时异常。
     *
     * @param segments [ParagraphSegmenter] 输出段清单；缺位时改走 [measureLines]。
     * @param resources 章内资源索引（图版 id / 像素尺寸 / DPI / 可否裁切 / 图注）。
     * @param frame 可用横截轴 / 叠放轴长与字身基准。
     * @param strategy 缩放与图注分离策略。
     * @return 有序块量算清单；无候选返回空清单。
     */
    fun measure(
        segments: List<ParagraphSegmenter.ParagraphSegment>,
        resources: List<PlateResourceEntry>,
        frame: MeterFrame,
        strategy: MeterStrategy = MeterStrategy(),
    ): List<PlateBlockReading> {
        val candidates = segments.mapIndexedNotNull { index, seg ->
            val isPlate = seg.kind == ParagraphSegmenter.SegmentKind.PLATE_PLACEHOLDER
            if (isPlate || seg.marker != null) {
                Candidate(index, seg.offset, seg.text, seg.marker, BlockHint.UNKNOWN)
            } else {
                null
            }
        }
        return measureCandidates(candidates, resources, frame, strategy)
    }

    /**
     * 退化入口：切段件缺位时按纯文本行清单量算。口径与 [measure] 一致，行文本 / 图标记直接
     * 从 [TextLine] 取；不反推段偏移，[PlateBlockReading.segmentOffset] 回落行序值。
     */
    fun measureLines(
        lines: List<TextLine>,
        resources: List<PlateResourceEntry>,
        frame: MeterFrame,
        strategy: MeterStrategy = MeterStrategy(),
    ): List<PlateBlockReading> {
        val candidates = lines.mapNotNull { line ->
            if (line.hasImage || line.marker != null) {
                Candidate(line.index, line.index, line.text, line.marker, BlockHint.UNKNOWN)
            } else {
                null
            }
        }
        return measureCandidates(candidates, resources, frame, strategy)
    }

    // ─────────────────────────── 内部实现 ───────────────────────────

    /** 候选中转条目（不可变）：统一切段入口与纯文本行入口的输入形状。 */
    private data class Candidate(
        val blockIndex: Int,
        val segmentOffset: Int,
        val text: String,
        val marker: String?,
        val hint: BlockHint,
    )

    /** 资源挂接结果：命中条目 + 未命中留痕口径。 */
    private data class Match(
        val entry: PlateResourceEntry?,
        val matchedBy: String,
    )

    private fun measureCandidates(
        candidates: List<Candidate>,
        resources: List<PlateResourceEntry>,
        frame: MeterFrame,
        strategy: MeterStrategy,
    ): List<PlateBlockReading> {
        val byMarker = resources.filter { !it.marker.isNullOrBlank() }.associateBy { it.marker!! }
        val byId = resources.filter { it.plateId.isNotBlank() }.associateBy { it.plateId }
        return candidates.mapIndexed { ordinal, candidate ->
            val match = matchResource(candidate, ordinal, resources, byMarker, byId)
            measureOne(candidate, match.entry, frame, strategy, match.matchedBy)
        }
    }

    /**
     * 资源挂接优先级：标记串精确相等 → 标记串当作 id 相等 → 同序兜底（第 n 个候选挂第 n 条
     * 资源）。挂不上记 unmatched，走无资源降级分支；同序兜底保证缺位索引下结论仍确定。
     */
    private fun matchResource(
        candidate: Candidate,
        ordinal: Int,
        resources: List<PlateResourceEntry>,
        byMarker: Map<String, PlateResourceEntry>,
        byId: Map<String, PlateResourceEntry>,
    ): Match {
        val marker = candidate.marker?.takeIf { it.isNotBlank() }
        if (marker != null) {
            byMarker[marker]?.let { return Match(it, "marker") }
            byId[marker]?.let { return Match(it, "id") }
        }
        resources.getOrNull(ordinal)?.let { return Match(it, "ordinal") }
        return Match(null, "unmatched")
    }

    private fun measureOne(
        candidate: Candidate,
        entry: PlateResourceEntry?,
        frame: MeterFrame,
        strategy: MeterStrategy,
        matchedBy: String,
    ): PlateBlockReading {
        // ① 框架收口：版心两轴非正夹到最小带，标几何兜底；字身像素非正取缺省值。
        val frameDegraded = frame.availableWidthCells <= 0f || frame.availableStackCells <= 0f
        val availW = max(frame.availableWidthCells, MIN_READABLE_HEIGHT_CELLS)
        val availH = max(frame.availableStackCells, MIN_READABLE_HEIGHT_CELLS)
        val bodyPx = if (frame.bodySizePx > 0f) frame.bodySizePx else DEFAULT_BODY_SIZE_PX

        // ② 无资源挂接：有文字按题跋文字块；无文字即伪标记丢弃。
        if (entry == null) {
            val prose = candidate.text.placeholderStripped()
            if (prose.isBlank()) {
                return PlateBlockReading(
                    blockIndex = candidate.blockIndex,
                    segmentOffset = candidate.segmentOffset,
                    kind = BlockKind.DISCARDED_MARKER,
                    plateId = "",
                    measuredWidthCells = 0f,
                    measuredHeightCells = 0f,
                    occupancyCells = 0f,
                    estimated = true,
                    estimateReason = EstimateReason.ID_MISSING,
                    caption = null,
                    canCrop = false,
                    scaleRatio = 0f,
                    note = "占位标记无对应资源且无文字可排（挂接：$matchedBy），按伪图版标记丢弃，不占位",
                )
            }
            return colophonReading(candidate, prose, availW, frameDegraded)
        }

        // ③ id 缺失降级：资源挂上了但标识为空，结论照量，标 ID_MISSING 留痕。
        val idMissing = entry.plateId.isBlank()
        val dpiValid = entry.dpi != null && entry.dpi > 0

        // ④ 像素尺寸闸：宽 / 高任一缺失或非正，走兜底版尺寸，标 SIZE_MISSING。
        val pw = entry.pixelWidth
        val ph = entry.pixelHeight
        val sizeValid = pw != null && ph != null && pw > 0 && ph > 0

        var rawW: Float
        var rawH: Float
        var reason = if (idMissing) EstimateReason.ID_MISSING else EstimateReason.NONE
        if (!sizeValid) {
            rawW = FALLBACK_PLATE_WIDTH_CELLS
            rawH = FALLBACK_PLATE_HEIGHT_CELLS
            reason = stronger(reason, EstimateReason.SIZE_MISSING)
        } else {
            rawW = pw!!.toFloat() / bodyPx
            rawH = ph!!.toFloat() / bodyPx
            // ⑤ 极端比例夹取：长边 / 短边超阈值时压回 16:1 可读带，标 EXTREME_RATIO。
            val ratio = max(rawW, rawH) / min(rawW, rawH)
            if (ratio > EXTREME_RATIO + SQUEEZE_EPSILON) {
                if (rawW >= rawH) {
                    rawW = rawH * EXTREME_RATIO
                } else {
                    rawH = rawW * EXTREME_RATIO
                }
                reason = stronger(reason, EstimateReason.EXTREME_RATIO)
            }
            if (!dpiValid) {
                reason = stronger(reason, EstimateReason.DPI_MISSING)
            }
        }
        if (frameDegraded) {
            reason = stronger(reason, EstimateReason.GEOMETRY_FALLBACK)
        }

        // ⑥ 等比折算：先收进横截轴宽（小图不放大，缩放比封顶 1f），再压到叠放轴上限内。
        val maxBlockH = availH * strategy.maxBlockHeightRatio.coerceIn(0f, 1f)
        var scale = min(1f, availW / rawW)
        var fitW = rawW * scale
        var fitH = rawH * scale
        if (fitH > maxBlockH + SQUEEZE_EPSILON) {
            val hScale = maxBlockH / fitH
            fitW *= hScale
            fitH = maxBlockH
            scale *= hScale
        }
        fitW = fitW.coerceAtLeast(MIN_READABLE_HEIGHT_CELLS)
        fitH = fitH.coerceAtLeast(MIN_READABLE_HEIGHT_CELLS)

        // ⑦ 块类判定：上游信号优先，其次几何尺寸档；印章近方且小，图标两维皆小。
        val kind = classify(entry.hint, fitW, fitH)

        // ⑧ 图注带规则：同带宽内并入；超高且允许分离则顺延，否则并入带留痕。
        val caption = captionReading(entry.captionText, availW, fitH, maxBlockH, strategy)

        val blockH = if (caption != null && caption.includedInBlock) {
            fitH + caption.gapCells + caption.lineCount * caption.lineHeightCells
        } else {
            fitH
        }

        return PlateBlockReading(
            blockIndex = candidate.blockIndex,
            segmentOffset = candidate.segmentOffset,
            kind = kind,
            plateId = entry.plateId,
            measuredWidthCells = fitW,
            measuredHeightCells = blockH,
            occupancyCells = blockH,
            estimated = reason != EstimateReason.NONE,
            estimateReason = reason,
            caption = caption,
            canCrop = entry.canCrop,
            scaleRatio = scale.coerceAtLeast(0f),
            note = describe(kind, matchedBy, sizeValid, dpiValid, reason),
        )
    }

    /** 题跋文字块量算：按横截轴宽逐行折行，行高取正文行距口径；无位图尺寸可估。 */
    private fun colophonReading(
        candidate: Candidate,
        prose: String,
        availW: Float,
        frameDegraded: Boolean,
    ): PlateBlockReading {
        val charsPerLine = max(1, floor(availW).toInt())
        val lineCount = ceil(prose.length.toFloat() / charsPerLine).toInt().coerceAtLeast(1)
        val height = lineCount * BODY_LINE_HEIGHT_CELLS
        val reason = if (frameDegraded) EstimateReason.GEOMETRY_FALLBACK else EstimateReason.NONE
        return PlateBlockReading(
            blockIndex = candidate.blockIndex,
            segmentOffset = candidate.segmentOffset,
            kind = BlockKind.COLOPHON_TEXT,
            plateId = "",
            measuredWidthCells = availW,
            measuredHeightCells = height,
            occupancyCells = height,
            estimated = reason != EstimateReason.NONE,
            estimateReason = reason,
            caption = null,
            canCrop = false,
            scaleRatio = 1f,
            note = "无位图资源，按题跋 / 题记纯文字块折 $lineCount 行量高（行高 ×$BODY_LINE_HEIGHT_CELLS）",
        )
    }

    /**
     * 块类判定：上游 `SEAL` / `ICON` / `TEXT` 信号直接落档；`UNKNOWN` 按几何——近方形且边长
     * 不超印章限判印章，两维皆内联限内判图标，其余为真图版。`TEXT` 信号无可排位图时由上层
     * 资源口径保证，本件仍按文字块口径出小占位。
     */
    private fun classify(hint: BlockHint, w: Float, h: Float): BlockKind = when (hint) {
        BlockHint.SEAL -> BlockKind.SEAL
        BlockHint.ICON -> BlockKind.INLINE_ICON
        BlockHint.TEXT -> BlockKind.COLOPHON_TEXT
        BlockHint.PLATE, BlockHint.UNKNOWN -> when {
            isSealShape(w, h) -> BlockKind.SEAL
            w <= INLINE_ICON_MAX_CELLS + SQUEEZE_EPSILON &&
                h <= INLINE_ICON_MAX_CELLS + SQUEEZE_EPSILON -> BlockKind.INLINE_ICON
            else -> BlockKind.REAL_PLATE
        }
    }

    /** 印章近方形判定：比例落近方带且边长不超印章限。 */
    private fun isSealShape(w: Float, h: Float): Boolean {
        if (w > SEAL_MAX_CELLS + SQUEEZE_EPSILON || h > SEAL_MAX_CELLS + SQUEEZE_EPSILON) return false
        if (w <= SQUEEZE_EPSILON || h <= SQUEEZE_EPSILON) return false
        val ratio = w / h
        return ratio in SEAL_RATIO_MIN..SEAL_RATIO_MAX
    }

    /**
     * 图注带量算。规则一（同带并入）：图版高 + 气口 + 图注行高不超单块上限，图注并入块高；
     * 规则二（分离顺延）：超高且策略允许分离，图注不占本块高，标 `deferred` 交 W299 落下一
     * 图版带；策略禁分离时图注仍并入带，超高留痕由裁决件跨页处理。
     */
    private fun captionReading(
        captionText: String?,
        availW: Float,
        plateH: Float,
        maxBlockH: Float,
        strategy: MeterStrategy,
    ): CaptionReading? {
        val text = captionText?.takeIf { it.isNotBlank() } ?: return null
        val charsPerLine = max(1, floor(availW).toInt())
        val lineCount = ceil(text.length.toFloat() / charsPerLine).toInt().coerceAtLeast(1)
        val captionH = lineCount * DEFAULT_CAPTION_LINE_CELLS
        val together = plateH + CAPTION_PLATE_GAP_CELLS + captionH <= maxBlockH + SQUEEZE_EPSILON
        val deferred = !together && strategy.allowCaptionSeparation
        val included = together || !strategy.allowCaptionSeparation
        return CaptionReading(
            text = text,
            lineCount = lineCount,
            lineHeightCells = DEFAULT_CAPTION_LINE_CELLS,
            includedInBlock = included,
            deferred = deferred,
            gapCells = CAPTION_PLATE_GAP_CELLS,
        )
    }

    /** 估值成因优先级表：越靠前越强；取强时保留优先级更高的成因。 */
    private val REASON_PRIORITY: List<EstimateReason> = listOf(
        EstimateReason.ID_MISSING,
        EstimateReason.SIZE_MISSING,
        EstimateReason.EXTREME_RATIO,
        EstimateReason.DPI_MISSING,
        EstimateReason.GEOMETRY_FALLBACK,
        EstimateReason.NONE,
    )

    /** 估值成因取强：ID_MISSING > SIZE_MISSING > EXTREME_RATIO > DPI_MISSING > GEOMETRY_FALLBACK > NONE。 */
    private fun stronger(current: EstimateReason, next: EstimateReason): EstimateReason {
        return if (REASON_PRIORITY.indexOf(next) < REASON_PRIORITY.indexOf(current)) next else current
    }

    /** 判定口径留痕短句。 */
    private fun describe(
        kind: BlockKind,
        matchedBy: String,
        sizeValid: Boolean,
        dpiValid: Boolean,
        reason: EstimateReason,
    ): String {
        val sizeTag = if (sizeValid) "尺寸有效" else "尺寸缺失走兜底版"
        val dpiTag = if (dpiValid) "DPI 有效" else "DPI 缺失走缺省"
        val reasonTag = if (reason == EstimateReason.NONE) "无兜底" else reason.name
        return "识别为 ${kind.name}（挂接：$matchedBy，$sizeTag，$dpiTag，估值：$reasonTag）"
    }

    /** 序号字符集：占位标记尾部的图次编号（阿拉伯数字 / 中文数词），不算可排文字。 */
    private val INDEX_CHARS: Set<Char> =
        setOf('0', '1', '2', '3', '4', '5', '6', '7', '8', '9',
            '一', '二', '三', '四', '五', '六', '七', '八', '九', '十', '百', '千')

    /** 剥掉占位括号前缀与图次编号，取块内可排文字；纯标记串返回空串。 */
    private fun String.placeholderStripped(): String {
        val open = indexOfFirst { it == '【' || it == '〔' || it == '[' }
        val close = indexOfLast { it == '】' || it == '〕' || it == ']' }
        var body = if (open >= 0 && close > open) substring(open + 1, close) else this
        body = body.trim().removePrefix("图版").removePrefix("插图").removePrefix("图").trim()
        while (body.isNotEmpty() && body.last() in INDEX_CHARS) {
            body = body.dropLast(1).trim()
        }
        return body
    }
}
