package io.legado.app.ui.card

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min

/**
 * 三行槽位：标题 / 描述 / 出处；槽位决定行数上限与字号档。
 */
enum class LineKind {
    /** 标题槽：字号最大，行数上限取自令牌绑定。 */
    TITLE,

    /** 描述 / 副标题槽：次级信息，行数上限取自令牌绑定。 */
    DESC,

    /** 出处 / 标注槽：最次级信息，行数上限取自令牌绑定。 */
    SOURCE,
}

/**
 * 单槽折行决策（不可变纯数据）。
 *
 * @param kind 槽位类型。
 * @param tier 命中的字号档；该槽无字号档记 `null`，0 行 0 高。
 * @param charsPerLine 每行可容字数（按字身等宽估算）；无字号档记 0。
 * @param totalLines 文本自然折行总行数（截断前）。
 * @param shownLines 截断后实际展示行数，≤ 行数上限。
 * @param shownChars 实际排入字符数；截断时 = 展示行数 × 每行字数。
 * @param truncatedChars 被截字符数；未截断为 0。
 * @param truncated 是否触发行数上限截断。
 * @param heightDp 该槽纵向占高（dp），按展示行数 × 字号 × 行距系数。
 */
data class SlotFit(
    val kind: LineKind,
    val tier: CardFontTier?,
    val charsPerLine: Int,
    val totalLines: Int,
    val shownLines: Int,
    val shownChars: Int,
    val truncatedChars: Int,
    val truncated: Boolean,
    val heightDp: Float,
)

/**
 * 卡片落定布局（不可变纯数据；各成功 / 溢出态的载荷）。
 *
 * @param binding 命中的卡片令牌绑定。
 * @param title 标题槽折行决策。
 * @param desc 描述槽折行决策。
 * @param source 出处槽折行决策。
 * @param naturalHeightDp 自然高：各行高之和 + 上下内边距，未抬下限、未比上限前的值。
 */
data class CardFitLayout(
    val binding: CardKindTokenBinding,
    val title: SlotFit,
    val desc: SlotFit,
    val source: SlotFit,
    val naturalHeightDp: Float,
)

/**
 * 截断位置留痕：被截断发生在哪个槽、第几行、第几个字起被截。
 *
 * @param kind 被截槽位。
 * @param line 截断发生在第几行（1 起），即实际展示的末行。
 * @param charIndex 第一个被截掉的字在原文中的序号（1 起）；等于已排字符数 + 1。
 * @param truncatedChars 被截字符总数。
 */
data class TruncationPoint(
    val kind: LineKind,
    val line: Int,
    val charIndex: Int,
    val truncatedChars: Int,
)

/**
 * 拒绝态原因码：宽非法 / 未知类型 / 标题缺失 / 全文为空 / 版心宽非法；
 * 每个原因码对应一条 sealed 分支，禁 `null` 兜底、禁静默降级。
 */
enum class RejectCode {
    /** 可用宽 ≤ 0，几何非法。 */
    InvalidWidth,

    /** 类型键名未命中 12 类规格。 */
    UnknownKind,

    /** 标题空白但描述 / 出处仍有内容，缺主标题不能协商。 */
    EmptyTitle,

    /** 三行文本折叠后全部为空。 */
    EmptyText,

    /** 扣双边水平内边距后版心宽 ≤ 0。 */
    InnerWidthNonPositive,
}

/**
 * 卡片适配封闭结论：容纳 / 溢出 / 拒绝三族互斥，禁 `null`。
 * 视觉样式（省略号字形、底纹、墨色、金点）不在本件，归接线层另单。
 */
sealed class CardFitVerdict {

    /**
     * 容纳：自然高落在该类最小高与最大高之间（或该类无硬边界），且未超视口高。
     * @param layout 落定的布局决策。
     * @param finalHeightDp 落定高：未抬限 = 自然高；抬到下限 = 最小高。
     * @param raisedToFloor 是否因自然高低于最小高而抬到下限；多出的留白由接线层分配。
     */
    data class Fit(
        val layout: CardFitLayout,
        val finalHeightDp: Float,
        val raisedToFloor: Boolean,
    ) : CardFitVerdict()

    /**
     * 溢出：自然高超该类最大高，或超调用方给定的可用视口高；本件不缩字号、不裁高，
     * 只给超出量与首个截断位置，由上层缩短文本或放大卡面。
     * @param layout 落定的布局决策（[CardFitLayout.naturalHeightDp] 仍记自然高）。
     * @param boundDp 比对边界高（dp）：该类最大高或视口可用高。
     * @param excessDp 超出量（dp）= 自然高 - 边界高。
     * @param truncation 首个触发行数上限的截断位置；纯高度溢出、无槽位截断时记 `null`。
     * @param reason 溢出成因与数值（中文短句，可直接展示核对）。
     */
    data class Overflow(
        val layout: CardFitLayout,
        val boundDp: Float,
        val excessDp: Float,
        val truncation: TruncationPoint?,
        val reason: String,
    ) : CardFitVerdict()

    /**
     * 拒绝：输入几何 / 类型 / 文本不合法，不进入折行测算；原因码 + 中文短句成对给出。
     * @param code 拒绝原因码。
     * @param reason 拒绝成因与数值（中文短句，含处置方向）。
     */
    data class Rejected(
        val code: RejectCode,
        val reason: String,
    ) : CardFitVerdict()
}

/**
 * 卡片尺寸适配纯判定器：给定卡片类型键名、标题 / 描述 / 出处三行文本与可用宽高，
 * 算出是否容纳、溢出在哪个边界、截断在第几行第几字，输出 [CardFitVerdict] 封闭结论。
 *
 * 为什么归纯 JVM 数据面：折行字数、行高累加、上下限比对、截断留痕都是给定字号、宽与
 * 文本长度后的纯几何与文本流决策；不触碰平台 `Paint` / `View`、不读皮肤与色板。
 * 〔单位口径〕宽高 dp，字号 sp；CJK 单字按一字身等宽估算，实际字宽 / 字距由接线层度量端口校正。
 */
object CardFitEvaluator {

    /** 行距系数：单行高 = 字号(sp) × 本系数；规格未给行距，按宿主卡片 `lineHeight = fontSize * 1.25f`
     *  共识档（Category / Classic / EmptyState / SettingRow / Topic 五张宿主卡同值）折算，实际行高归度量端口。 */
    const val LINE_HEIGHT_RATIO: Float = 1.25f

    /** 卡片上下内边距合计（dp）：顶 + 底之和；规格通用 token 只定卡间距 12dp，垂直内边距按同值兜底。 */
    const val VERTICAL_PADDING_DP: Float = 12f

    /** 卡片单侧水平内边距（dp）：左右各一份；版心宽 = 可用宽 - 2 × 本值。 */
    const val HORIZONTAL_PADDING_DP: Float = 12f

    /** 浮点比较容差（dp）：宽高贴边除累计误差留 1e-6，避免「恰好贴边」被误判超上限。 */
    private const val HEIGHT_EPSILON: Float = 1e-6f

    /**
     * 对一张卡片做适配判定。
     * 校验顺序：宽非法闸 → 未知类型闸 → 空文本 / 缺标题闸 → 版心宽闸 → 三段折行测算 → 上下限与视口比对。
     * 任一非法维度落 [CardFitVerdict.Rejected] 分支，禁 `null` 兜底、禁静默降级。
     *
     * @param rawKindKey 卡片类型键名；须命中 [CardKindTokenBinding.kind] 的 specKey。
     * @param title 标题文本；空白折叠后无有效字符走 [RejectCode.EmptyTitle]。
     * @param desc 描述文本；空白时描述区 0 行 0 高。
     * @param source 出处文本；空白时出处区 0 行 0 高。
     * @param availableWidthDp 卡片可用宽（dp）；≤ 0 走 [RejectCode.InvalidWidth]。
     * @param availableHeightDp 视口可用高（dp）；≤ 0 表示调用方不约束视口高，只比对卡片自身边界。
     * @return 三族互斥结论：[CardFitVerdict.Fit] / [CardFitVerdict.Overflow] / [CardFitVerdict.Rejected]。
     */
    fun evaluate(
        rawKindKey: String,
        title: String,
        desc: String,
        source: String,
        availableWidthDp: Float,
        availableHeightDp: Float,
    ): CardFitVerdict {
        if (availableWidthDp <= 0f) {
            return CardFitVerdict.Rejected(
                code = RejectCode.InvalidWidth,
                reason = "可用宽 ${availableWidthDp}dp（≤ 0），几何非法；须上层回传有效卡面宽",
            )
        }
        val binding = CardKindTokens.fromSpecKey(rawKindKey)
            ?: return CardFitVerdict.Rejected(
                code = RejectCode.UnknownKind,
                reason = "卡片类型「$rawKindKey」未命中 12 类规格；须上层回传合法类型键名，不兜底成默认档",
            )

        val titleText = title.trim()
        val descText = desc.trim()
        val sourceText = source.trim()
        if (titleText.isEmpty() && descText.isEmpty() && sourceText.isEmpty()) {
            return CardFitVerdict.Rejected(
                code = RejectCode.EmptyText,
                reason = "三行文本折叠后全部为空；须上层先回传内容再协商尺寸",
            )
        }
        if (titleText.isEmpty()) {
            return CardFitVerdict.Rejected(
                code = RejectCode.EmptyTitle,
                reason = "标题为空：描述 / 出处有内容但缺主标题，须上层先回传标题后再协商尺寸",
            )
        }

        val innerWidth = availableWidthDp - HORIZONTAL_PADDING_DP * 2f
        if (innerWidth <= 0f) {
            return CardFitVerdict.Rejected(
                code = RejectCode.InnerWidthNonPositive,
                reason = "版心宽 $innerWidth dp ≤ 0：双边水平内边距 ${HORIZONTAL_PADDING_DP * 2f}dp 超过卡面宽；须上层收窄内边距或放大卡面",
            )
        }

        val titleSlot = slotLayout(titleText, binding.titleTier, binding.titleMaxLines, LineKind.TITLE, innerWidth)
        val descSlot = slotLayout(descText, binding.descTier, binding.descMaxLines, LineKind.DESC, innerWidth)
        val sourceSlot = slotLayout(sourceText, binding.sourceTier, binding.sourceMaxLines, LineKind.SOURCE, innerWidth)

        val naturalHeight = VERTICAL_PADDING_DP + titleSlot.heightDp + descSlot.heightDp + sourceSlot.heightDp
        val layout = CardFitLayout(
            binding = binding,
            title = titleSlot,
            desc = descSlot,
            source = sourceSlot,
            naturalHeightDp = naturalHeight,
        )
        val truncation = firstTruncation(layout)

        // 先比该类硬上限：自然高超最大高 → 溢出，给超出量，不抬不截高。
        if (binding.maxHeightDp != CardKindTokens.UNBOUNDED &&
            naturalHeight > binding.maxHeightDp + HEIGHT_EPSILON
        ) {
            return CardFitVerdict.Overflow(
                layout = layout,
                boundDp = binding.maxHeightDp,
                excessDp = naturalHeight - binding.maxHeightDp,
                truncation = truncation,
                reason = "自然高 $naturalHeight dp 超该类最大高 ${binding.maxHeightDp}dp，超出 ${naturalHeight - binding.maxHeightDp}dp；须上层缩短文本或放大卡面",
            )
        }

        // 再比视口高：调用方给了正可用高时，自然高超视口同样判溢出。
        if (availableHeightDp > 0f && naturalHeight > availableHeightDp + HEIGHT_EPSILON) {
            return CardFitVerdict.Overflow(
                layout = layout,
                boundDp = availableHeightDp,
                excessDp = naturalHeight - availableHeightDp,
                truncation = truncation,
                reason = "自然高 $naturalHeight dp 超视口可用高 ${availableHeightDp}dp，超出 ${naturalHeight - availableHeightDp}dp；须上层缩短文本或放高视口",
            )
        }

        // 最后比下限：自然高低于最小高 → 抬到下限，落定高取最小高并留痕。
        val raisedToFloor = binding.minHeightDp != CardKindTokens.UNBOUNDED &&
            naturalHeight < binding.minHeightDp - HEIGHT_EPSILON
        val finalHeight = if (raisedToFloor) binding.minHeightDp else naturalHeight
        return CardFitVerdict.Fit(
            layout = layout,
            finalHeightDp = finalHeight,
            raisedToFloor = raisedToFloor,
        )
    }

    // ---- 内部实现 ----

    /**
     * 单行折行测算：按版心宽与字号算每行字数、总行数、截断后展示行数 / 字数与被截字符数。
     * 截断口径：超上限行即整行截断，不留半行；字号档缺失、字号 ≤ 0、行数上限 ≤ 0 或空文本记 0 行 0 高。
     */
    private fun slotLayout(
        text: String,
        tier: CardFontTier?,
        maxLines: Int,
        kind: LineKind,
        innerWidth: Float,
    ): SlotFit {
        if (tier == null || tier.fontSp <= 0f || maxLines <= 0 || text.isEmpty()) {
            return SlotFit(
                kind = kind,
                tier = tier,
                charsPerLine = 0,
                totalLines = 0,
                shownLines = 0,
                shownChars = 0,
                truncatedChars = 0,
                truncated = false,
                heightDp = 0f,
            )
        }
        val charsPerLine = floor(innerWidth / tier.fontSp).toInt().coerceAtLeast(1)
        val totalLines = ceil(text.length.toFloat() / charsPerLine).toInt()
        val truncated = totalLines > maxLines
        val shownLines = min(totalLines, maxLines)
        val shownChars = if (truncated) shownLines * charsPerLine else text.length
        val truncatedChars = text.length - shownChars
        val heightDp = shownLines * tier.fontSp * LINE_HEIGHT_RATIO
        return SlotFit(
            kind = kind,
            tier = tier,
            charsPerLine = charsPerLine,
            totalLines = totalLines,
            shownLines = shownLines,
            shownChars = shownChars,
            truncatedChars = truncatedChars,
            truncated = truncated,
            heightDp = heightDp,
        )
    }

    /** 取首个触发行数上限的截断位置：按标题 → 描述 → 出处顺序；无截断返回 `null`。 */
    private fun firstTruncation(layout: CardFitLayout): TruncationPoint? {
        val ordered = listOf(layout.title, layout.desc, layout.source)
        val hit = ordered.firstOrNull { it.truncated } ?: return null
        return TruncationPoint(
            kind = hit.kind,
            line = hit.shownLines,
            charIndex = hit.shownChars + 1,
            truncatedChars = hit.truncatedChars,
        )
    }
}
