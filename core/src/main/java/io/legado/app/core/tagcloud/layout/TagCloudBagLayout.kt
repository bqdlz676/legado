package io.legado.app.core.tagcloud.layout

import kotlin.math.ceil
import kotlin.math.max

/**
 * 标签云「二维袋状排布」纯规则内核（纯 JVM，零平台依赖，可单测）。
 *
 * 为什么归 core：本件只回答「每个标签落在哪块矩形、用哪一档字号、要不要截断 / 省略」，
 * 输出全是描述性数值（坐标、宽高、档下标、截断标记）；不持有画布、不读时钟、不读写存储、
 * 不做任何绘制。与上级 `core.tagcloud.TagCloudLayout` 的分工：上级管权重计分、分桶与名次，
 * 本件在给定宽高内把已分档的标签铺成行袋布局，矩形坐标供接线层贴到平台画布。
 *
 * 〔排布口径·冻结〕
 * - 字号档位：入参档表按 sp 升序重排；权重归一化到 [0,1] 后线性映射到档下标，越界夹紧，
 *   不抽签、不落随机档。全同权重（含单标签）归一值取 0.5，统一落中位档，避免并列样本被
 *   极差为 0 除零退化成最低档。
 * - 宽度估算：按码点数 × 基准字宽 ×（本档 sp / 基准 sp）；高度按 sp × 行高系数向上取整。
 *   估算只做排布取舍，接线层可按真实字体度量二次校准。
 * - 换行策略：行内从左向右排，下一个标签超出内框宽即折行；行高取本行最高标签。
 * - 超量省略：纵向放不下时不再强行叠压，剩余标签记为省略（[BagLayoutResult.Built.omittedCount]），
 *   不合并「其他」聚合片——标签身份必须保留，接线层回看时按全量重算。
 * - 超宽截断：单个标签估算宽超过内框宽时，宽夹紧到内框宽并置 [PlacedTag.truncated]，
 *   宿主按标记画省略号；原始估算宽记入 [PlacedTag.estimatedWidth] 供回查。
 *
 * 〔边界口径·冻结〕容器尺寸非法、档表非法、度量参数非法、条数上限非法、空集 / 空名全部落
 * 封闭 [BagLayoutResult] 分支；禁 `null` 兜底、禁抛异常、禁静默吞掉脏数据。
 */
object TagCloudBagLayout {

    /** 基准字宽（设计像素）：未给度量时按每个码点 10px 估算，兜底取值，接线层可覆写。 */
    const val DEFAULT_CHAR_WIDTH_PX: Double = 10.0

    /** 行高系数：标签高 = 档 sp × 本系数；1.3 留行内呼吸，避免上下两行字贴死。 */
    const val DEFAULT_LINE_HEIGHT_RATIO: Double = 1.3

    /** 标签之间横向 / 纵向间隙（设计像素）。 */
    const val DEFAULT_GAP_PX: Int = 8

    /** 内框四周留白（设计像素）；留白大于容器半宽时判容器非法。 */
    const val DEFAULT_PADDING_PX: Int = 12

    /** 基准 sp：字宽估算随档 sp 相对此值缩放；与上级默认中档 14sp 对齐。 */
    const val REFERENCE_SP: Double = 14.0

    /**
     * 参与排布的一条标签。
     *
     * @param name 标签名（本件不再归一，空名跳过并留痕）
     * @param weight 权重；负数 / 非有限值按脏数据钳为 0 并留痕
     */
    data class LayoutTag(
        val name: String,
        val weight: Double,
    )

    /**
     * 一个字号档：档下标与 sp 一一对应；本件只出描述值，接线层再换算成平台字号。
     *
     * @param index 档下标，0 起（入参乱序时本件按 sp 重排后重编号）
     * @param sp 档位字号 sp（须为有限正数）
     * @param label 档位人读名，供接线层回源核对
     */
    data class FontTier(
        val index: Int,
        val sp: Double,
        val label: String,
    )

    /**
     * 排布度量参数：字宽、行高系数、间隙、留白。全部纯数值，不绑平台密度。
     *
     * @param charWidthPx 基准字宽（设计像素 / 码点），须有限正数
     * @param lineHeightRatio 行高系数，须有限正数
     * @param gapPx 标签间隙（设计像素），须 ≥ 0
     * @param paddingPx 四周留白（设计像素），须 ≥ 0
     */
    data class LayoutMetrics(
        val charWidthPx: Double = DEFAULT_CHAR_WIDTH_PX,
        val lineHeightRatio: Double = DEFAULT_LINE_HEIGHT_RATIO,
        val gapPx: Int = DEFAULT_GAP_PX,
        val paddingPx: Int = DEFAULT_PADDING_PX,
    )

    /**
     * 一块排布矩形（设计像素，不可变）。
     *
     * @param x 左边界相对容器左上角的 x
     * @param y 上边界相对容器左上角的 y
     * @param width 矩形宽；超宽截断时为夹紧后的内框宽
     * @param height 矩形高
     */
    data class Rect(
        val x: Int,
        val y: Int,
        val width: Int,
        val height: Int,
    )

    /**
     * 一条入选标签的排布描述。
     *
     * @param name 标签名（回传上游）
     * @param weight 钳脏后的有效权重
     * @param rect 落位矩形
     * @param tierIndex 命中档下标（0 起）
     * @param fontTier 命中字号档
     * @param truncated 估算宽超内框、宽被夹紧时为 true；宿主据此画省略号
     * @param estimatedWidth 截断前的估算宽（未夹紧）；未截断时等于 [Rect.width]
     * @param rank 排布名次，1 起，按输出顺序编号
     */
    data class PlacedTag(
        val name: String,
        val weight: Double,
        val rect: Rect,
        val tierIndex: Int,
        val fontTier: FontTier,
        val truncated: Boolean,
        val estimatedWidth: Int,
        val rank: Int,
    )

    /**
     * 排布封闭结果：成袋与五类拒绝态，穷尽无遗漏。
     *
     * 为什么 sealed：边界不写进类型就一定会漏成 `null` 或静默降级；接线层按分支穷尽处理，
     * 不允许落到默认分支假装成袋。
     */
    sealed class BagLayoutResult {

        /**
         * 成袋态：有效标签完成分档、估算与行袋排布。
         *
         * @param placed 入选标签排布列表（名次 1 起）
         * @param totalCount 参与排布的有效标签总数（省略 / 截断前）
         * @param omittedCount 纵向放不下或超上限被省略的标签条数
         * @param truncatedCount 宽超内框被夹紧的标签条数
         * @param dirtyCount 负数 / 非有限权重被钳零的脏数据条数
         * @param blankNameCount 去空白后名为空、被跳过的条数
         * @param usedTierCount 本次实际用到的档数
         * @param containerWidth 传入容器宽（回传留痕）
         * @param containerHeight 传入容器高（回传留痕）
         */
        data class Built(
            val placed: List<PlacedTag>,
            val totalCount: Int,
            val omittedCount: Int,
            val truncatedCount: Int,
            val dirtyCount: Int,
            val blankNameCount: Int,
            val usedTierCount: Int,
            val containerWidth: Int,
            val containerHeight: Int,
        ) : BagLayoutResult()

        /** 容器尺寸非法：宽或高 ≤ 0，或留白把内框挤成非正；不按零尺寸排版。 */
        data class InvalidContainer(
            val width: Int,
            val height: Int,
            val reason: String,
        ) : BagLayoutResult()

        /** 字号档表非法：空表、sp 非有限值、sp ≤ 0；不猜默认档、不就近夹取。 */
        data class InvalidTierTable(val reason: String) : BagLayoutResult()

        /** 度量参数非法：字宽 / 行高系数非有限正数，或间隙 / 留白为负；不猜默认值。 */
        data class InvalidMetrics(val reason: String) : BagLayoutResult()

        /** 显示条数上限非法：≤ 0；不猜默认上限、不静默放宽。 */
        data class InvalidLimit(val reason: String) : BagLayoutResult()

        /** 无标签态：入参集合为空，或跳过空名后一条有效标签都不剩。 */
        data class EmptyInput(val reason: String) : BagLayoutResult()
    }

    /**
     * 在给定宽高内求解标签云行袋排布。
     *
     * 校验顺序固定：度量闸 → 容器闸 → 档表闸 → 上限闸 → 空集闸 → 脏数据钳零与空名跳过 →
     * 排序 → 权重归一化分档 → 估算与行袋铺排。顺序写死是为了同输入两次走同一分支，保证
     * 确定性；纯函数，不就地修改入参，同一入参两次调用逐项相等。
     *
     * @param tags 标签及权重；顺序即并列兜底的稳定序
     * @param containerWidth 容器宽（设计像素），≤ 0 落 [BagLayoutResult.InvalidContainer]
     * @param containerHeight 容器高（设计像素），≤ 0 落 [BagLayoutResult.InvalidContainer]
     * @param fontTiers 字号档表（须非空且 sp 为有限正数）
     * @param metrics 排布度量；不传走默认值
     * @param maxDisplay 最大显示条数；≤ 0 落 [BagLayoutResult.InvalidLimit]
     */
    fun layout(
        tags: List<LayoutTag>,
        containerWidth: Int,
        containerHeight: Int,
        fontTiers: List<FontTier>,
        metrics: LayoutMetrics = LayoutMetrics(),
        maxDisplay: Int = Int.MAX_VALUE,
    ): BagLayoutResult {
        // ① 度量闸：字宽 / 行高系数必须是有限正数，间隙 / 留白不能为负。
        if (!metrics.charWidthPx.isFinite() || metrics.charWidthPx <= 0.0 ||
            !metrics.lineHeightRatio.isFinite() || metrics.lineHeightRatio <= 0.0 ||
            metrics.gapPx < 0 || metrics.paddingPx < 0
        ) {
            return BagLayoutResult.InvalidMetrics(
                "度量参数非法：charWidthPx=${metrics.charWidthPx}, " +
                    "lineHeightRatio=${metrics.lineHeightRatio}, gapPx=${metrics.gapPx}, " +
                    "paddingPx=${metrics.paddingPx}（字宽 / 行高须有限正数，间隙 / 留白须 ≥ 0）",
            )
        }

        // ② 容器闸：宽高非正，或留白把内框挤成非正，都不构成可排布区域。
        if (containerWidth <= 0 || containerHeight <= 0) {
            return BagLayoutResult.InvalidContainer(
                containerWidth,
                containerHeight,
                "容器宽或高 ≤ 0：${containerWidth}×${containerHeight}；不按零尺寸排版",
            )
        }
        val innerWidth = containerWidth - 2 * metrics.paddingPx
        val innerHeight = containerHeight - 2 * metrics.paddingPx
        if (innerWidth <= 0 || innerHeight <= 0) {
            return BagLayoutResult.InvalidContainer(
                containerWidth,
                containerHeight,
                "留白 ${metrics.paddingPx}px 把内框挤成非正：内框 ${innerWidth}×${innerHeight}",
            )
        }

        // ③ 档表闸：空表 / 非法 sp 直接拒绝，不拿默认档顶上。
        if (fontTiers.isEmpty()) {
            return BagLayoutResult.InvalidTierTable("字号档表为空：无档可分；须传入至少一档")
        }
        val badTier = fontTiers.firstOrNull { !it.sp.isFinite() || it.sp <= 0.0 }
        if (badTier != null) {
            return BagLayoutResult.InvalidTierTable(
                "字号档表含非法 sp：档 ${badTier.index} sp=${badTier.sp}（须为有限正数）；不就近夹取",
            )
        }
        val tiers = fontTiers.sortedBy { it.sp }.mapIndexed { i, tier -> tier.copy(index = i) }

        // ④ 上限闸：非正数不构成可截断的排布。
        if (maxDisplay <= 0) {
            return BagLayoutResult.InvalidLimit("最大显示条数为非正值：$maxDisplay（须 > 0）；不猜默认上限")
        }

        // ⑤ 空集闸：入参本身一条标签都没有。
        if (tags.isEmpty()) {
            return BagLayoutResult.EmptyInput("标签集为空，无可排布标签")
        }

        // ⑥ 脏数据钳零、空名跳过；留痕计数进 Built 回读字段。
        val cleaned = ArrayList<CleanEntry>()
        var dirtyCount = 0
        var blankNameCount = 0
        for ((rawIndex, tag) in tags.withIndex()) {
            val name = tag.name.trim()
            if (name.isEmpty()) {
                blankNameCount += 1
                continue
            }
            var weight = tag.weight
            if (!weight.isFinite() || weight < 0.0) {
                dirtyCount += 1
                weight = 0.0
            }
            cleaned.add(CleanEntry(name, weight, rawIndex))
        }
        if (cleaned.isEmpty()) {
            return BagLayoutResult.EmptyInput(
                "跳过 $blankNameCount 条空名标签后无有效标签，无可排布标签",
            )
        }

        // ⑦ 排序：权重降序 → 名字升序（码点序）→ 原序号升序（并列稳定序）。
        val ordered = cleaned.sortedWith(
            compareByDescending<CleanEntry> { it.weight }
                .thenBy { it.name }
                .thenBy { it.originIndex },
        )

        // ⑧ 权重归一化：min-max 压到 [0,1]；极差为 0（全同权重 / 单标签）取中位 0.5。
        val weights = ordered.map { it.weight }
        val minWeight = weights.min()
        val maxWeight = weights.max()
        val tierCount = tiers.size

        // ⑨ 行袋铺排：逐标签估算宽高，行内折行，纵向超界即省略。
        val placed = ArrayList<PlacedTag>()
        var omittedCount = 0
        var truncatedCount = 0
        var usedTierSet = HashSet<Int>()

        var cursorX = metrics.paddingPx
        var cursorY = metrics.paddingPx
        var rowHeight = 0

        for (entry in ordered) {
            if (placed.size >= maxDisplay) {
                omittedCount = ordered.size - placed.size
                break
            }
            val t = normalize(entry.weight, minWeight, maxWeight)
            val tierIndex = tierIndexOf(t, tierCount)
            val tier = tiers[tierIndex]
            val estWidth = estimateWidth(entry.name, tier.sp, metrics.charWidthPx)
            val height = estimateHeight(tier.sp, metrics.lineHeightRatio)

            var width = estWidth
            var truncated = false
            if (width > innerWidth) {
                // 超宽截断：宽夹紧到内框宽，宿主按标记画省略号；原始宽留痕。
                width = innerWidth
                truncated = true
                truncatedCount += 1
            }

            // 行内折行：当前行已有标签且加上本标签超内框宽，另起一行。
            if (cursorX != metrics.paddingPx && cursorX + width > innerWidth) {
                cursorY += rowHeight + metrics.gapPx
                cursorX = metrics.paddingPx
                rowHeight = 0
            }

            // 纵向超界：本标签及后续全部省略，不叠压、不缩小字号硬塞。
            if (cursorY + height > innerHeight) {
                omittedCount = ordered.size - placed.size
                break
            }

            val rect = Rect(cursorX, cursorY, width, height)
            placed.add(
                PlacedTag(
                    name = entry.name,
                    weight = entry.weight,
                    rect = rect,
                    tierIndex = tierIndex,
                    fontTier = tier,
                    truncated = truncated,
                    estimatedWidth = estWidth,
                    rank = placed.size + 1,
                ),
            )
            usedTierSet.add(tierIndex)
            cursorX += width + metrics.gapPx
            rowHeight = max(rowHeight, height)
        }

        return BagLayoutResult.Built(
            placed = placed,
            totalCount = ordered.size,
            omittedCount = omittedCount,
            truncatedCount = truncatedCount,
            dirtyCount = dirtyCount,
            blankNameCount = blankNameCount,
            usedTierCount = usedTierSet.size,
            containerWidth = containerWidth,
            containerHeight = containerHeight,
        )
    }

    /** 清洗后条目私有收口：名、钳脏权重、首见原序号。 */
    private data class CleanEntry(
        val name: String,
        val weight: Double,
        val originIndex: Int,
    )

    /** 权重归一化：极差为 0 返回中位 0.5；否则线性压到 [0,1] 并夹紧。 */
    private fun normalize(weight: Double, minWeight: Double, maxWeight: Double): Double {
        if (maxWeight == minWeight) return 0.5
        val t = (weight - minWeight) / (maxWeight - minWeight)
        return t.coerceIn(0.0, 1.0)
    }

    /** 归一值映射档下标：线性落档后夹紧到 [0, tierCount-1]，权重差极大时两端夹紧不溢出。 */
    private fun tierIndexOf(t: Double, tierCount: Int): Int {
        if (tierCount == 1) return 0
        val idx = (t * tierCount).toInt()
        return idx.coerceIn(0, tierCount - 1)
    }

    /** 估算宽：码点数 × 基准字宽 ×（本档 sp / 基准 sp）；向上取整为整像素。 */
    private fun estimateWidth(name: String, sp: Double, charWidthPx: Double): Int {
        val codepoints = name.codePointsCount()
        val scaled = codepoints * charWidthPx * (sp / REFERENCE_SP)
        return max(1, ceil(scaled).toInt())
    }

    /** 估算高：档 sp × 行高系数，向上取整；保底 1px。 */
    private fun estimateHeight(sp: Double, lineHeightRatio: Double): Int {
        return max(1, ceil(sp * lineHeightRatio).toInt())
    }

    /** 码点数：按 Unicode 码点计，非 BMP 字占一个码点，避免代理对被算成两个字宽。 */
    private fun String.codePointsCount(): Int {
        var count = 0
        val iter = codePoints().iterator()
        while (iter.hasNext()) {
            iter.nextInt()
            count += 1
        }
        return count
    }
}
