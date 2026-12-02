package io.legado.app.core.card

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min

/**
 * 卡片尺寸协商纯 JVM 内核：给定卡片类型、标题 / 描述 / 出处三行文本与可用宽，算出
 * 最小高、各行行数与溢出处置（截断 / 省略号 / 换行上限），输出 sealed 结论。
 * 为什么归 core：折行字数、行高累加、上下限比对、截断留痕都是给定字号、宽与文本长度
 * 后的纯几何与文本流决策；不触碰平台 `Paint` / `View`、不读皮肤与色板，只出「卡面多高、
 * 各占几行、截了几个字」的决策数据，供接线层逐行绘制。本件只算尺寸，不绘制。
 * 〔单位口径〕宽高 dp，字号 sp；纯 JVM 无平台度量端口，CJK 单字按一字身等宽估算，
 * 实际字宽 / 字距由接线层度量端口校正。spec 切片：docs/落文-规格切片/切片-25-卡片设计规格.md。
 */
object CardSizeNegotiator {

    // ---- 几何兜底常量（集中一处；规格未给的几何值在此收口，禁散落魔法数） ----

    /** 行距系数：单行高 = 字号(sp) × 本系数；规格未给行距，按 1.35 倍字身估算，实际行高归度量端口。 */
    const val LINE_HEIGHT_RATIO: Float = 1.35f

    /** 卡片上下内边距合计（dp）：顶 + 底之和；规格通用 token 只定卡间距 12dp，垂直内边距按同值兜底。 */
    const val VERTICAL_PADDING_DP: Float = 12f

    /** 卡片单侧水平内边距（dp）：左右各一份；版心宽 = 可用宽 - 2 × 本值。 */
    const val HORIZONTAL_PADDING_DP: Float = 12f

    /** 标题行数上限：超出即截断并加省略号（任务口径：标题 >2 行截断）。 */
    const val TITLE_MAX_LINES: Int = 2

    /** 描述行数上限：超出即截断（任务口径：描述 >3 行截断）。 */
    const val DESC_MAX_LINES: Int = 3

    /** 出处行数上限：超出即截断（任务口径：出处 >1 行截断）。 */
    const val SOURCE_MAX_LINES: Int = 1

    /** 未设硬边界哨兵：规格只给比例 / 未给 dp 高时，最小高 / 最大高记此值，不参与上下限比较。 */
    const val UNBOUNDED: Float = -1f

    /** 浮点比较容差（dp）：宽高贴边除累计误差留 1e-6，避免「恰好贴边」被误判超上限。 */
    private const val HEIGHT_EPSILON: Float = 1e-6f

    /**
     * 对一张卡片做尺寸协商。
     * 校验顺序：宽非法闸 → 未知类型闸 → 标题缺失闸 → 版心宽闸 → 三段折行测算 → 上下限比对。
     * 任一非法维度落对应 sealed 分支，禁 `null` 兜底、禁静默降级、禁空白态。
     * @param rawTypeKey 卡片类型键名；须命中 [CardType.specKey]，未命中走 [CardSizeResult.UnknownType]。
     * @param title 标题文本；空白折叠后无有效字符走 [CardSizeResult.MissingTitle]。
     * @param desc 描述文本；空白时描述区 0 行 0 高。
     * @param source 出处文本；空白时出处区 0 行 0 高。
     * @param availableWidthDp 卡片可用宽（dp）；≤ 0 走 [CardSizeResult.InvalidWidth]。
     * @return 六态互斥结果：容纳 / 抬到下限 / 超上限 / 宽非法 / 未知类型 / 标题缺失。
     */
    fun negotiate(
        rawTypeKey: String,
        title: String,
        desc: String,
        source: String,
        availableWidthDp: Float,
    ): CardSizeResult {
        if (availableWidthDp <= 0f) {
            return CardSizeResult.InvalidWidth(
                widthDp = availableWidthDp,
                reason = "可用宽 ${availableWidthDp}dp（≤ 0），几何非法；须上层回传有效卡面宽",
            )
        }
        val type = CardType.fromKey(rawTypeKey)
            ?: return CardSizeResult.UnknownType(
                rawKey = rawTypeKey,
                reason = "卡片类型「$rawTypeKey」未命中 12 类规格；须上层回传合法类型键名，不兜底成默认档",
            )
        if (title.isBlank()) {
            return CardSizeResult.MissingTitle(
                reason = "标题为空：原文无有效字符，须上层先回传标题后再协商尺寸",
            )
        }
        val innerWidth = availableWidthDp - HORIZONTAL_PADDING_DP * 2f
        if (innerWidth <= 0f) {
            return CardSizeResult.InvalidWidth(
                widthDp = availableWidthDp,
                reason = "版心宽 $innerWidth dp ≤ 0：双边水平内边距 ${HORIZONTAL_PADDING_DP * 2f}dp 超过卡面宽；须上层收窄内边距或放大卡面",
            )
        }

        val titleLine = lineLayout(title.trim(), type.titleSp, innerWidth, TITLE_MAX_LINES, LineKind.TITLE)
        val descLine = lineLayout(desc.trim(), type.descSp, innerWidth, DESC_MAX_LINES, LineKind.DESC)
        val sourceLine = lineLayout(source.trim(), type.sourceSp, innerWidth, SOURCE_MAX_LINES, LineKind.SOURCE)

        val naturalHeight = VERTICAL_PADDING_DP + titleLine.heightDp + descLine.heightDp + sourceLine.heightDp

        // 先比上限：自然高超最大高 → 超上限态，给超出量，不抬不截高。
        if (type.maxHeightDp != UNBOUNDED && naturalHeight > type.maxHeightDp + HEIGHT_EPSILON) {
            val layout = CardSizeLayout(
                type = type,
                title = titleLine,
                desc = descLine,
                source = sourceLine,
                naturalHeightDp = naturalHeight,
                finalHeightDp = naturalHeight,
            )
            return CardSizeResult.OverUpperBound(
                layout = layout,
                upperBoundDp = type.maxHeightDp,
                excessDp = naturalHeight - type.maxHeightDp,
                reason = "自然高 $naturalHeight dp 超该类最大高 ${type.maxHeightDp}dp，超出 ${naturalHeight - type.maxHeightDp}dp；须上层缩短文本或放大卡面",
            )
        }

        // 再比下限：自然高低于最小高 → 抬到下限，落定高取最小高并留痕。
        if (type.minHeightDp != UNBOUNDED && naturalHeight < type.minHeightDp - HEIGHT_EPSILON) {
            val layout = CardSizeLayout(
                type = type,
                title = titleLine,
                desc = descLine,
                source = sourceLine,
                naturalHeightDp = naturalHeight,
                finalHeightDp = type.minHeightDp,
            )
            return CardSizeResult.RaisedToFloor(
                layout = layout,
                floorHeightDp = type.minHeightDp,
                reason = "自然高 $naturalHeight dp 低于该类最小高 ${type.minHeightDp}dp；已抬到下限，留白由接线层分配",
            )
        }

        val layout = CardSizeLayout(
            type = type,
            title = titleLine,
            desc = descLine,
            source = sourceLine,
            naturalHeightDp = naturalHeight,
            finalHeightDp = naturalHeight,
        )
        return CardSizeResult.Laid(layout)
    }

    // ---- 内部实现 ----

    /**
     * 单行折行测算：按版心宽与字号算每行字数、总行数、截断后展示行数 / 字数与被截字符数。
     * 截断口径：超上限行即整行截断，不留半行；字号 ≤ 0（该槽位规格无此行）或空文本记 0 行 0 高。
     */
    private fun lineLayout(
        text: String,
        fontSp: Float,
        innerWidth: Float,
        maxLines: Int,
        kind: LineKind,
    ): CardLineLayout {
        if (fontSp <= 0f || text.isEmpty()) {
            return CardLineLayout(
                kind = kind,
                charsPerLine = 0,
                totalLines = 0,
                shownLines = 0,
                shownChars = 0,
                truncatedChars = 0,
                ellipsisAppended = false,
                heightDp = 0f,
            )
        }
        val charsPerLine = floor(innerWidth / fontSp).toInt().coerceAtLeast(1)
        val totalLines = ceil(text.length.toFloat() / charsPerLine).toInt()
        val truncated = totalLines > maxLines
        val shownLines = min(totalLines, maxLines)
        val shownChars = if (truncated) shownLines * charsPerLine else text.length
        val truncatedChars = text.length - shownChars
        val heightDp = shownLines * fontSp * LINE_HEIGHT_RATIO
        return CardLineLayout(
            kind = kind,
            charsPerLine = charsPerLine,
            totalLines = totalLines,
            shownLines = shownLines,
            shownChars = shownChars,
            truncatedChars = truncatedChars,
            ellipsisAppended = truncated,
            heightDp = heightDp,
        )
    }
}

/**
 * 三行槽位：标题 / 描述 / 出处；槽位决定行数上限与字号取值。
 */
enum class LineKind {
    /** 标题槽：字号最大，行数上限 [CardSizeNegotiator.TITLE_MAX_LINES]。 */
    TITLE,

    /** 描述槽：次级信息，行数上限 [CardSizeNegotiator.DESC_MAX_LINES]。 */
    DESC,

    /** 出处槽：最次级信息，行数上限 [CardSizeNegotiator.SOURCE_MAX_LINES]。 */
    SOURCE,
}

/**
 * 12 类卡片规格常量表（照切片-25 命名，不增删）；每类给标题 / 描述 / 出处字号与最小 / 最大高。
 * 字号只引用原文值；规格未给 dp 高的类，上下限记 [CardSizeNegotiator.UNBOUNDED]，
 * 其纵向边界由比例 / 档位模块另单协商。
 * @param specKey 类型键名，供 [fromKey] 命中；接线层与持久化只认此键。
 * @param titleSp 标题字号（sp），取规格原文。
 * @param descSp 描述字号（sp），取规格原文；规格无描述行记 0，该槽 0 行。
 * @param sourceSp 出处字号（sp），取规格原文；规格无出处行记 0，该槽 0 行。
 * @param minHeightDp 最小高（dp）；规格未给下限记 [CardSizeNegotiator.UNBOUNDED]。
 * @param maxHeightDp 最大高（dp）；规格未给上限记 [CardSizeNegotiator.UNBOUNDED]。
 */
enum class CardType(
    val specKey: String,
    val titleSp: Float,
    val descSp: Float,
    val sourceSp: Float,
    val minHeightDp: Float,
    val maxHeightDp: Float,
) {
    /** 一、书架页·书籍卡片（切片 L19：书名 22sp Bold / 作者 11sp / 字数 10sp；高=屏高×0.42，无 dp 边界）。 */
    BOOK_SHELF_BOOK("bookshelf-book", 22f, 11f, 10f, CardSizeNegotiator.UNBOUNDED, CardSizeNegotiator.UNBOUNDED),

    /** 二、发现页·战役精选横卡（切片 L23：标题 16sp / 一句话描述 11sp / 副标题 12sp 借出处槽；高 96dp）。 */
    CAMPAIGN_FEATURED_ROW("campaign-featured-row", 16f, 11f, 12f, 96f, 96f),

    /** 三、发现页·典籍竖卡（切片 L27：书名 16sp / 朝代 10sp / 字数 8sp；高 160dp）。 */
    CLASSIC_VERTICAL("classic-vertical", 16f, 10f, 8f, 160f, 160f),

    /** 四、发现页·专题横条卡（切片 L30：标题 14sp / 预览 10sp；无出处行；高 72dp）。 */
    TOPIC_HORIZONTAL_BAR("topic-bar", 14f, 10f, 0f, 72f, 72f),

    /** 五、发现页·马克思/党史卡片（切片 L33：标题 18sp / 副标题 12sp；无出处行；规格未给 dp 高）。 */
    MARX_PARTY_HISTORY("marx-party-history", 18f, 12f, 0f, CardSizeNegotiator.UNBOUNDED, CardSizeNegotiator.UNBOUNDED),

    /** 六、搜索结果卡（切片 L36：书名 14sp / 作者·年份 10sp / 字数·进度 10sp；高 56dp；来源标签 8sp 为第四槽，三行模型不收）。 */
    SEARCH_RESULT("search-result", 14f, 10f, 10f, 56f, 56f),

    /** 七、名物索引卡片（切片 L39：类别名 16sp / 预览 10sp / 条目数 12sp 借出处槽；高 72dp）。 */
    OBJECT_INDEX_ENTRY("object-index-entry", 16f, 10f, 12f, 72f, 72f),

    /** 八、名物条目卡片（切片 L42：名称 14sp / 描述 11sp / 出处 9sp；高自适应 60-80dp）。 */
    OBJECT_ENTRY("object-entry", 14f, 11f, 9f, 60f, 80f),

    /** 九、人物关系卡（切片 L45：本名 14sp / 关系 10sp / 引文 9sp；宽=屏宽×0.45，规格未给 dp 高）。 */
    RELATION_NODE("relation-node", 14f, 10f, 9f, CardSizeNegotiator.UNBOUNDED, CardSizeNegotiator.UNBOUNDED),

    /** 十、分享卡片（切片 L48：文段 18sp / 出处 10sp；无描述行；规格未给 dp 高）。 */
    SHARE_EXCERPT("share-excerpt", 18f, 0f, 10f, CardSizeNegotiator.UNBOUNDED, CardSizeNegotiator.UNBOUNDED),

    /** 十一、空状态卡（切片 L51：标题 18sp / 引导 12sp；无出处行；规格未给 dp 高）。 */
    EMPTY_STATE("empty-state", 18f, 12f, 0f, CardSizeNegotiator.UNBOUNDED, CardSizeNegotiator.UNBOUNDED),

    /** 十二、设置行卡片（切片 L56：标题 14sp / 当前值 12sp；无出处行；每行 48dp）。 */
    SETTING_ROW("setting-row", 14f, 12f, 0f, 48f, 48f),
    ;

    /** 按类型键名查枚举；未命中返回 `null`，由协商方落未知类型态，不兜底成默认档。 */
    companion object {
        /** 键名 → 枚举；`null` 表示 12 类之外的未知类型。 */
        fun fromKey(key: String): CardType? = values().firstOrNull { it.specKey == key }
    }
}

/**
 * 单行折行决策（不可变纯数据）。
 * @param kind 槽位（标题 / 描述 / 出处）。
 * @param charsPerLine 每行可容字数（按字身等宽估算）；该槽无字号记 0。
 * @param totalLines 文本自然折行总行数（未截断前）。
 * @param shownLines 截断后实际展示行数；≤ 行数上限。
 * @param shownChars 实际排入字符数；截断时 = 展示行数 × 每行字数。
 * @param truncatedChars 被截字符数；未截断为 0。
 * @param ellipsisAppended 是否在截断行尾加省略号；省略号字形由接线层绘制，本件只留痕。
 * @param heightDp 该行槽纵向占高（dp），按展示行数 × 字号 × 行距系数。
 */
data class CardLineLayout(
    val kind: LineKind,
    val charsPerLine: Int,
    val totalLines: Int,
    val shownLines: Int,
    val shownChars: Int,
    val truncatedChars: Int,
    val ellipsisAppended: Boolean,
    val heightDp: Float,
)

/**
 * 卡片尺寸协商落定布局（不可变纯数据；各成功态的载荷）。
 * @param type 落定的卡片类型。
 * @param title 标题槽折行决策。
 * @param desc 描述槽折行决策。
 * @param source 出处槽折行决策。
 * @param naturalHeightDp 自然高：各行高之和 + 上下内边距，未抬下限、未比上限前的值。
 * @param finalHeightDp 落定高：容纳态 = 自然高；抬到下限态 = 最小高；超上限态仍记自然高。
 */
data class CardSizeLayout(
    val type: CardType,
    val title: CardLineLayout,
    val desc: CardLineLayout,
    val source: CardLineLayout,
    val naturalHeightDp: Float,
    val finalHeightDp: Float,
)

/**
 * 卡片尺寸协商封闭结果：容纳 / 抬到下限 / 超上限 / 宽非法 / 未知类型 / 标题缺失 六态互斥，禁 `null`。
 * 视觉样式不在本件：省略号字形、底纹、墨色、金点与绘制归接线层另单。
 */
sealed class CardSizeResult {

    /**
     * 容纳：自然高落在 [type] 最小高与最大高之间，未抬限、未超上限。
     * @param layout 落定的布局决策。
     */
    data class Laid(
        val layout: CardSizeLayout,
    ) : CardSizeResult()

    /**
     * 抬到下限：自然高低于该类最小高，落定高取最小高；多出的纵向留白由接线层分配。
     * @param layout 落定的布局决策（[CardSizeLayout.finalHeightDp] = 下限高）。
     * @param floorHeightDp 最小高（dp）。
     * @param reason 抬限成因与数值（中文短句，可直接展示核对）。
     */
    data class RaisedToFloor(
        val layout: CardSizeLayout,
        val floorHeightDp: Float,
        val reason: String,
    ) : CardSizeResult()

    /**
     * 超上限：自然高超该类最大高；本件不缩字号、不裁高，只给超出量，由上层缩短文本或放大卡面。
     * @param layout 落定的布局决策（[CardSizeLayout.finalHeightDp] 仍记自然高）。
     * @param upperBoundDp 最大高（dp）。
     * @param excessDp 超出量（dp）= 自然高 - 最大高。
     * @param reason 超限成因与数值（中文短句，含处置方向）。
     */
    data class OverUpperBound(
        val layout: CardSizeLayout,
        val upperBoundDp: Float,
        val excessDp: Float,
        val reason: String,
    ) : CardSizeResult()

    /**
     * 宽非法：可用宽 ≤ 0，或扣双边内边距后版心宽 ≤ 0；上层须回传有效卡面宽，不得猜默认宽兜底。
     * @param widthDp 入参可用宽（dp）。
     * @param reason 非法成因与数值（中文短句）。
     */
    data class InvalidWidth(
        val widthDp: Float,
        val reason: String,
    ) : CardSizeResult()

    /**
     * 未知类型：键名未命中 12 类规格；不兜底成默认档，上层须回传合法类型键名。
     * @param rawKey 入参原始类型键名。
     * @param reason 未知成因（中文短句）。
     */
    data class UnknownType(
        val rawKey: String,
        val reason: String,
    ) : CardSizeResult()

    /**
     * 标题缺失：标题空白折叠后无有效字符；上层须先回传标题，不在空标题下协商尺寸。
     * @param reason 缺失成因（中文短句）。
     */
    data class MissingTitle(
        val reason: String,
    ) : CardSizeResult()
}
