package io.legado.app.core.render

import io.legado.app.core.compute.CoupletPair
import io.legado.app.core.compute.ProsoLevel
import io.legado.app.core.compute.ProsoMark
import io.legado.app.core.compute.RhymeFinal

/**
 * 句读停顿渲染分段内核（纯 JVM、确定性规则；零平台依赖、零绘制）。
 *
 * 〔分工〕W62 断句内核（`ProsodySentenceSplitter`）只出断句点 / 层级 / 对仗对 / 韵脚字
 * 决策数据；W39 笔锋内核（`InkStrokeSnapshot`）只出笔画形态；本件把断句点折成可渲染分段：
 * 起止字下标、停顿宽度（顿＜读＜句三档）、段首缩进、段末墨色浓度、朗读节拍毫秒区间、
 * 对仗上下句归属、韵脚高亮标记位。Canvas 绘制 / 墨色上色 / 动画 / 朗读发声归后置层另单。
 *
 * 〔下标口径〕区间与原文逐字对齐（0 起，endExclusive 排他上界）；闭段含标点本体，
 * 下段从断点后一位起；文末收束段按句级档。横排按行切、竖排按列切，差异只在行 / 列号语义，
 * 本件不解析页面像素，行 / 列字数由配置注入。
 *
 * 〔边界口径〕空正文 / 纯空白 / 断句点为空 → [ProsodySegmentResult.InsufficientData]；
 * 非单调 / 下标越界 / 停顿档未登记 / 排版单元非法 → [ProsodySegmentResult.Unsupported]；
 * 超上限 → [ProsodySegmentResult.Coarsened]（显式合并，原始 / 保留段数如实上报）；
 * 正常折叠 → [ProsodySegmentResult.Segmented]。禁 `null` 兜底、禁静默降级、禁空白态。
 */
object ProsodyRenderSegment {

    /**
     * 把断句点序列折叠为渲染分段序列。校验顺序：空正文 → 纯空白 → 断句点空 → 单调性 →
     * 下标越界 → 停顿档登记 → 排版单元 → 折叠 → 对仗归属 → 韵脚标记 → 节拍 / 行列号 → 粗化。
     * 任一非法维度落封闭 sealed 分支，不抛裸异常、不补默认分段。
     *
     * @param text 待排版原文（下标对齐基准）。
     * @param marks W62 断句点序列（须下标单调递增、同位已去重）。
     * @param pairs W62 对仗配对序列；空表表示无成对句。
     * @param rhymeFinals W62 韵脚字；空表表示本件不标韵脚。
     * @param layout 排版口径：横排按行切 / 竖排按列切。
     * @param config 三档宽度 / 缩进 / 墨色 / 节拍 / 行列字数 / 段数上限集中配置。
     */
    fun segment(
        text: String,
        marks: List<ProsoMark>,
        pairs: List<CoupletPair> = emptyList(),
        rhymeFinals: List<RhymeFinal> = emptyList(),
        layout: SegmentLayout = SegmentLayout.HORIZONTAL,
        config: ProsodySegmentConfig = ProsodySegmentConfig.Default,
    ): ProsodySegmentResult {
        // 空正文闸：连字符都没有，分段缺少对齐基准，不补默认分段。
        if (text.isEmpty()) {
            return ProsodySegmentResult.InsufficientData(
                ProsodySegmentInsufficientReason.EMPTY_TEXT,
                "正文为空：分段缺少可对齐字符，须上层回传段落正文",
            )
        }
        // 纯空白闸：仅有空白符与空正文同属数据缺失，行（列）切分无可排字符。
        if (text.all { it.isWhitespace() }) {
            return ProsodySegmentResult.InsufficientData(
                ProsodySegmentInsufficientReason.BLANK_TEXT,
                "正文为纯空白：无可排分段，须上层回传含正文的段落",
            )
        }
        // 断句点空闸：没有断点就没有停顿档位可折，本件不凭空造句读。
        if (marks.isEmpty()) {
            return ProsodySegmentResult.InsufficientData(
                ProsodySegmentInsufficientReason.EMPTY_MARKS,
                "断句点为空：停顿档位与分段边界无原料，须上层回传 W62 断句结果",
            )
        }
        // 单调性闸：断点下标必须严格递增；倒挂 / 同位重号会让区间互相咬合，入口即拒。
        for (i in 1 until marks.size) {
            if (marks[i].index <= marks[i - 1].index) {
                return ProsodySegmentResult.Unsupported(
                    UnsupportedReason.NON_MONOTONIC_MARKS,
                    "断句点非单调：第 ${i - 1} 点下标 ${marks[i - 1].index} 不小于第 $i 点下标 ${marks[i].index}",
                )
            }
        }
        // 下标越界闸：断点 / 对仗区间 / 韵脚字下标都必须落在原文内；越界不收敛、不猜。
        val markHit = marks.firstOrNull { it.index < 0 || it.index >= text.length }
        val pairHit = pairs.firstOrNull {
            it.leftStart < 0 || it.leftEndExclusive > text.length ||
                it.rightStart < 0 || it.rightEndExclusive > text.length
        }
        val rhymeHit = rhymeFinals.firstOrNull { it.index < 0 || it.index >= text.length }
        val outOfRange = markHit?.index ?: pairHit?.let { it.leftStart } ?: rhymeHit?.index
        if (outOfRange != null) {
            return ProsodySegmentResult.Unsupported(
                UnsupportedReason.INDEX_OUT_OF_RANGE,
                "下标 $outOfRange 越界（正文长度 ${text.length}）",
            )
        }
        // 停顿档登记闸：每个用到的层级都必须在配置里登记宽度 / 缩进 / 墨色 / 节拍；
        // 未登记说明配置口径残缺，不在函数体内补默认值兜底。
        val unregistered = marks.map { it.level }.firstOrNull { level ->
            level !in config.pauseWidthByLevel ||
                level !in config.indentUnitsByLevel ||
                level !in config.inkDensityByLevel ||
                level !in config.pauseExtraMs
        }
        if (unregistered != null) {
            return ProsodySegmentResult.Unsupported(
                UnsupportedReason.UNREGISTERED_PAUSE_LEVEL,
                "停顿档 ${unregistered} 未在配置登记宽度 / 缩进 / 墨色 / 节拍参数",
            )
        }
        // 排版单元闸：行（列）字数必须为正整数；≤0 无法归位行 / 列号，属配置非法。
        if (config.charsPerFlowUnit <= 0) {
            return ProsodySegmentResult.Unsupported(
                UnsupportedReason.INVALID_FLOW_UNIT,
                "行（列）字数 ${config.charsPerFlowUnit} 非法：须为正整数",
            )
        }

        val rhymeIndexSet = rhymeFinals.mapTo(HashSet()) { it.index }
        val raw = buildRawSegments(text, marks)
        val paired = attachCouplets(raw, pairs)
        val rhymed = attachRhyme(paired, rhymeIndexSet)
        val placed = placeFlowAndBeat(rhymed, layout, config)

        // 超上限粗化：合并相邻同档小段压到上限内；粗化是显式策略，原始 / 保留段数随结果上报。
        return if (placed.size > config.maxSegmentCount) {
            val coarsened = coarsen(placed, config.maxSegmentCount)
            ProsodySegmentResult.Coarsened(
                segments = coarsened,
                reason = CoarsenReason.OVER_LIMIT_MERGED,
                originalCount = placed.size,
                keptCount = coarsened.size,
            )
        } else {
            ProsodySegmentResult.Segmented(segments = placed, totalChars = text.length)
        }
    }

    /** 按断点折叠原始分段：闭段含标点本体，文末收束段按句级档；空尾段不入列。 */
    private fun buildRawSegments(text: String, marks: List<ProsoMark>): List<RawSegment> {
        val out = ArrayList<RawSegment>(marks.size + 1)
        var cursor = 0
        marks.forEach { mark ->
            val endExclusive = mark.index + 1
            if (endExclusive > cursor) {
                out += RawSegment(
                    start = cursor,
                    endExclusive = endExclusive,
                    pause = mark.level,
                )
            }
            cursor = endExclusive
        }
        if (cursor < text.length) {
            out += RawSegment(
                start = cursor,
                endExclusive = text.length,
                pause = ProsoLevel.SENTENCE,
            )
        }
        return out
    }

    /** 对仗归属：与配对左句区间相交记 UPPER、右句记 LOWER，同组号一致；未相交记 NONE。 */
    private fun attachCouplets(
        segments: List<RawSegment>,
        pairs: List<CoupletPair>,
    ): List<RawSegment> = segments.map { seg ->
        val hit = pairs.indexOfFirst { pair ->
            seg.start < pair.leftEndExclusive && seg.endExclusive > pair.leftStart ||
                seg.start < pair.rightEndExclusive && seg.endExclusive > pair.rightStart
        }
        if (hit < 0) {
            seg.copy(coupletSide = CoupletSide.NONE, coupletGroup = -1)
        } else {
            val pair = pairs[hit]
            val hitsLeft = seg.start < pair.leftEndExclusive && seg.endExclusive > pair.leftStart
            val side = if (hitsLeft) CoupletSide.UPPER else CoupletSide.LOWER
            seg.copy(coupletSide = side, coupletGroup = hit)
        }
    }

    /** 韵脚标记：段区间内命中韵脚集则登记该字下标，供后置高亮；未命中记 null。 */
    private fun attachRhyme(
        segments: List<RawSegment>,
        rhymeIndexSet: HashSet<Int>,
    ): List<RawSegment> = segments.map { seg ->
        val rhyme = rhymeIndexSet.firstOrNull { it in seg.start until seg.endExclusive }
        if (rhyme != null) seg.copy(rhymeFinalIndex = rhyme) else seg
    }

    /**
     * 行（列）号与朗读节拍归位：节拍按段内字数 × 单字节拍 + 停顿档附加毫秒累加；
     * 行（列）号按累计字数 / 每单元字数取整，横排行号、竖排列号同口径。
     */
    private fun placeFlowAndBeat(
        segments: List<RawSegment>,
        layout: SegmentLayout,
        config: ProsodySegmentConfig,
    ): List<RenderSegment> {
        val out = ArrayList<RenderSegment>(segments.size)
        var beatCursorMs = 0L
        var flowCursorChars = 0
        segments.forEach { seg ->
            val charCount = seg.endExclusive - seg.start
            val baseBeatMs = charCount * config.charBeatMs
            val extraBeatMs = config.pauseExtraMs.getValue(seg.pause)
            val beatEndMs = beatCursorMs + baseBeatMs + extraBeatMs
            val flowOrdinal = flowCursorChars / config.charsPerFlowUnit
            out += RenderSegment(
                start = seg.start,
                endExclusive = seg.endExclusive,
                pause = seg.pause,
                pauseWidth = config.pauseWidthByLevel.getValue(seg.pause),
                indentUnits = config.indentUnitsByLevel.getValue(seg.pause),
                tailInkDensity = config.inkDensityByLevel.getValue(seg.pause),
                beatStartMs = beatCursorMs,
                beatEndMs = beatEndMs,
                flowOrdinal = flowOrdinal,
                coupletSide = seg.coupletSide,
                coupletGroup = seg.coupletGroup,
                rhymeFinalIndex = seg.rhymeFinalIndex,
                layout = layout,
            )
            beatCursorMs = beatEndMs
            flowCursorChars += charCount
        }
        return out
    }

    /**
     * 超上限粗化：从左向右把相邻段并进同一组，直到组数 ≤ 上限；合并段取并集区间，
     * 停顿档取两档中较高者，节拍取首段起 / 末段止，对仗侧与韵脚标记保留首个非空值。
     * 粗化不删首尾段，不改下标口径。
     */
    private fun coarsen(segments: List<RenderSegment>, cap: Int): List<RenderSegment> {
        if (segments.size <= cap) return segments
        val groupSize = ceilDiv(segments.size, cap)
        val out = ArrayList<RenderSegment>(cap)
        var index = 0
        while (index < segments.size) {
            val group = segments.subList(index, minOf(index + groupSize, segments.size))
            out += mergeGroup(group)
            index += groupSize
        }
        return out
    }

    /** 合并一组相邻段：区间并集；停顿档取高；节拍首尾保留；侧别 / 组号 / 韵脚取首个非空。 */
    private fun mergeGroup(group: List<RenderSegment>): RenderSegment {
        val first = group.first()
        val last = group.last()
        val ranked = group.maxByOrNull { pauseRank(it.pause) }!!
        val side = group.firstOrNull { it.coupletSide != CoupletSide.NONE }?.coupletSide
            ?: CoupletSide.NONE
        val groupNo = group.firstOrNull { it.coupletGroup >= 0 }?.coupletGroup ?: -1
        val rhyme = group.firstOrNull { it.rhymeFinalIndex != null }?.rhymeFinalIndex
        return first.copy(
            endExclusive = last.endExclusive,
            pause = ranked.pause,
            pauseWidth = ranked.pauseWidth,
            indentUnits = ranked.indentUnits,
            tailInkDensity = ranked.tailInkDensity,
            beatEndMs = last.beatEndMs,
            coupletSide = side,
            coupletGroup = groupNo,
            rhymeFinalIndex = rhyme,
        )
    }

    /** 句读层级序数：数值越大层级越高，粗化取高档同口径。 */
    private fun pauseRank(level: ProsoLevel): Int = when (level) {
        ProsoLevel.SENTENCE -> 3
        ProsoLevel.READ -> 2
        ProsoLevel.PAUSE -> 1
    }

    /** 向上取整除法：分组数上限摊薄用，避免除零（调用方已保证 cap ≥ 1）。 */
    private fun ceilDiv(numerator: Int, denominator: Int): Int =
        (numerator + denominator - 1) / denominator

    /** 内部折叠中间态：先挂对仗 / 韵脚，节拍与行（列）号在归位环节补齐。 */
    private data class RawSegment(
        val start: Int,
        val endExclusive: Int,
        val pause: ProsoLevel,
        val coupletSide: CoupletSide = CoupletSide.NONE,
        val coupletGroup: Int = -1,
        val rhymeFinalIndex: Int? = null,
    )
}

/** 排版口径：横排按行切，竖排按列切；差异只体现在分段的行 / 列号语义。 */
enum class SegmentLayout {
    /** 横排：阅读顺序自左而右、自上而下；flowOrdinal 为行号。 */
    HORIZONTAL,
    /** 竖排：阅读顺序自右而左、自上而下；flowOrdinal 为列号（0 起，按阅读次序编号）。 */
    VERTICAL,
}

/** 对仗归属：上句 / 下句 / 非成对；NONE 表示该段未落入任何配对区间。 */
enum class CoupletSide {
    /** 对仗上句（配对左句区间）。 */
    UPPER,
    /** 对仗下句（配对右句区间）。 */
    LOWER,
    /** 非成对句。 */
    NONE,
}

/**
 * 单个渲染分段只读快照（下标对齐原文，endExclusive 排他上界）。
 * @param pause 段末停顿档（句 / 读 / 顿）。
 * @param pauseWidth 段末停顿宽度（逻辑单位；像素 / 磅换算归绘制层）。
 * @param indentUnits 段首缩进档位（0 不缩进；单位口径归排版层）。
 * @param tailInkDensity 段末墨色浓度 ∈ (0,1]，供墨色梯度上色；本件不出色值。
 * @param beatStartMs 朗读节拍起点（毫秒，相对首段）。
 * @param beatEndMs 朗读节拍终点（毫秒，含本段停顿附加时长）。
 * @param flowOrdinal 行号（横排）或列号（竖排），0 起按阅读次序编号。
 * @param coupletSide 对仗上下句归属。
 * @param coupletGroup 对仗组号（与 pairs 序号对齐）；-1 非成对。
 * @param rhymeFinalIndex 韵脚字下标；null 非韵脚，高亮层跳过。
 * @param layout 产出本分段的排版口径，供接线层核对行列号语义。
 */
data class RenderSegment(
    val start: Int,
    val endExclusive: Int,
    val pause: ProsoLevel,
    val pauseWidth: Int,
    val indentUnits: Int,
    val tailInkDensity: Double,
    val beatStartMs: Long,
    val beatEndMs: Long,
    val flowOrdinal: Int,
    val coupletSide: CoupletSide,
    val coupletGroup: Int,
    val rhymeFinalIndex: Int?,
    val layout: SegmentLayout,
)

/**
 * 分段参数与阈值集中配置；宽度 / 缩进 / 墨色 / 节拍系数钉在这一处，函数体内不散落魔法数，
 * 调参只动本类。三档映射缺任一档即触发 UNREGISTERED_PAUSE_LEVEL 分支，不补默认值。
 */
data class ProsodySegmentConfig(
    /** 各停顿档段末停顿宽度（逻辑单位）；须满足 顿＜读＜句。 */
    val pauseWidthByLevel: Map<ProsoLevel, Int>,
    /** 各停顿档段首缩进档位；句级缩进、读 / 顿级不缩进为默认口径。 */
    val indentUnitsByLevel: Map<ProsoLevel, Int>,
    /** 各停顿档段末墨色浓度 ∈ (0,1]；句末收笔最浓，顿歇最淡。 */
    val inkDensityByLevel: Map<ProsoLevel, Double>,
    /** 单字朗读节拍（毫秒）；段内字数 × 本值得基础节拍。 */
    val charBeatMs: Long,
    /** 各停顿档段末附加节拍（毫秒）；句末长于读、读长于顿。 */
    val pauseExtraMs: Map<ProsoLevel, Long>,
    /** 横排每行 / 竖排每列字数；行（列）号按累计字数除以本值取整。 */
    val charsPerFlowUnit: Int,
    /** 分段数上限；超出则显式粗化合并，原始 / 保留段数随结果上报。 */
    val maxSegmentCount: Int,
) {
    companion object {
        /** 默认配置实例；单测与接线层可调参 copy 后传入。 */
        val Default: ProsodySegmentConfig = ProsodySegmentConfig(
            pauseWidthByLevel = mapOf(
                ProsoLevel.PAUSE to DEFAULT_WIDTH_PAUSE,
                ProsoLevel.READ to DEFAULT_WIDTH_READ,
                ProsoLevel.SENTENCE to DEFAULT_WIDTH_SENTENCE,
            ),
            indentUnitsByLevel = mapOf(
                ProsoLevel.PAUSE to DEFAULT_INDENT_NONE,
                ProsoLevel.READ to DEFAULT_INDENT_NONE,
                ProsoLevel.SENTENCE to DEFAULT_INDENT_SENTENCE,
            ),
            inkDensityByLevel = mapOf(
                ProsoLevel.PAUSE to DEFAULT_DENSITY_PAUSE,
                ProsoLevel.READ to DEFAULT_DENSITY_READ,
                ProsoLevel.SENTENCE to DEFAULT_DENSITY_SENTENCE,
            ),
            charBeatMs = DEFAULT_CHAR_BEAT_MS,
            pauseExtraMs = mapOf(
                ProsoLevel.PAUSE to DEFAULT_EXTRA_PAUSE_MS,
                ProsoLevel.READ to DEFAULT_EXTRA_READ_MS,
                ProsoLevel.SENTENCE to DEFAULT_EXTRA_SENTENCE_MS,
            ),
            charsPerFlowUnit = DEFAULT_CHARS_PER_UNIT,
            maxSegmentCount = DEFAULT_MAX_SEGMENTS,
        )

        /** 顿级停顿宽度：词间顿歇，最窄一档。 */
        const val DEFAULT_WIDTH_PAUSE: Int = 3
        /** 读级停顿宽度：句中提顿，居中一档。 */
        const val DEFAULT_WIDTH_READ: Int = 7
        /** 句级停顿宽度：句末完足，最宽一档。 */
        const val DEFAULT_WIDTH_SENTENCE: Int = 12
        /** 非句级段首不缩进。 */
        const val DEFAULT_INDENT_NONE: Int = 0
        /** 句级段首缩进一档。 */
        const val DEFAULT_INDENT_SENTENCE: Int = 1
        /** 顿级段末墨色浓度：顿歇处收笔最轻。 */
        const val DEFAULT_DENSITY_PAUSE: Double = 0.62
        /** 读级段末墨色浓度：句中提顿居中。 */
        const val DEFAULT_DENSITY_READ: Double = 0.78
        /** 句级段末墨色浓度：句末收笔最浓。 */
        const val DEFAULT_DENSITY_SENTENCE: Double = 0.95
        /** 单字基础节拍（毫秒）；朗读速度口径归后置发声层，本件只出区间。 */
        const val DEFAULT_CHAR_BEAT_MS: Long = 240L
        /** 顿级附加节拍（毫秒）。 */
        const val DEFAULT_EXTRA_PAUSE_MS: Long = 80L
        /** 读级附加节拍（毫秒）。 */
        const val DEFAULT_EXTRA_READ_MS: Long = 180L
        /** 句级附加节拍（毫秒）。 */
        const val DEFAULT_EXTRA_SENTENCE_MS: Long = 320L
        /** 默认每行 / 每列字数；页面真实字宽由排版层注入。 */
        const val DEFAULT_CHARS_PER_UNIT: Int = 20
        /** 默认分段数上限；超出走 Coarsened 粗化分支。 */
        const val DEFAULT_MAX_SEGMENTS: Int = 64
    }
}

/** 分段折叠封闭结果：正常 / 已粗化 / 拒入（非法维度）/ 数据不足 四态互斥，禁 null。 */
sealed class ProsodySegmentResult {

    /** 正常折叠：分段数未超上限，附只读分段序列与原文总字数。 */
    data class Segmented(
        val segments: List<RenderSegment>,
        val totalChars: Int,
    ) : ProsodySegmentResult()

    /** 超上限已粗化：附合并后分段；reason 说明策略，原始 / 保留段数如实上报。 */
    data class Coarsened(
        val segments: List<RenderSegment>,
        val reason: CoarsenReason,
        val originalCount: Int,
        val keptCount: Int,
    ) : ProsodySegmentResult()

    /** 入口拒入：输入非法维度，未产出分段；reason 类别 + detail 中文短句可直接核对。 */
    data class Unsupported(
        val reason: UnsupportedReason,
        val detail: String,
    ) : ProsodySegmentResult()

    /** 数据不足：合法但原料缺失（空正文 / 纯空白 / 无断句点）；上层须回传补料，不得猜默认分段。 */
    data class InsufficientData(
        val reason: ProsodySegmentInsufficientReason,
        val detail: String,
    ) : ProsodySegmentResult()
}

/** 粗化原因枚举；每条对应一条独立策略分支。 */
enum class CoarsenReason {
    /** 分段数超上限，按相邻组合并压到上限内；首尾段保留，下标口径不变。 */
    OVER_LIMIT_MERGED,
}

/** 拒入原因枚举（纯 JVM，无平台类型）；每条对应一条独立校验分支。 */
enum class UnsupportedReason {
    /** 断句点下标倒挂或同位重号，非单调递增。 */
    NON_MONOTONIC_MARKS,

    /** 断点 / 对仗区间 / 韵脚字下标超出原文长度。 */
    INDEX_OUT_OF_RANGE,

    /** 用到的停顿档未在配置登记宽度 / 缩进 / 墨色 / 节拍参数。 */
    UNREGISTERED_PAUSE_LEVEL,

    /** 行（列）字数配置 ≤0，无法归位行 / 列号。 */
    INVALID_FLOW_UNIT,
}

/** 数据不足原因枚举；与拒入区分：输入合法但信息量不足以折叠分段。 */
enum class ProsodySegmentInsufficientReason {
    /** 正文为空串。 */
    EMPTY_TEXT,

    /** 正文仅含空白符。 */
    BLANK_TEXT,

    /** 断句点序列为空，无停顿档位可折。 */
    EMPTY_MARKS,
}
