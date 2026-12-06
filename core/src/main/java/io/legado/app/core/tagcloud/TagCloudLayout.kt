package io.legado.app.core.tagcloud

import io.legado.app.core.tag.TagTaxonomyBuilder
import kotlin.math.ln
import kotlin.math.max

/**
 * 书库「标签云」权重分桶与排布顺序纯规则内核（零平台依赖，纯 JVM 可单测）。
 *
 * 为什么归 core：标签云要回答的是「哪些标签够显眼、各自落哪一档字号、按什么顺序铺开」，
 * 这是计数 / 权重 / 排序的规则求解，不持有画布、不读时钟、不读写存储；本件只输出描述性
 * 结构（桶号、字号档、语义色位、名次），不做任何绘制。core 侧不引平台包、不引界面层包
 * （纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔与归一层的分工·冻结〕标签名必须是上游 [TagTaxonomyBuilder] 五道归一 + 别名收敛后的
 * 正式名；本件**不重写归一、不做同义归并**，只消费已归一标签。回收入口 [fromTaxonomy]
 * 直接摊平归一层结果里的正式名清单，计数 / 打开次数由接线层按名查表注入。
 *
 * 〔分桶口径·冻结〕
 * - 复合分 = ln(1 + 书数) + [WEIGHT_FACTOR] · ln(1 + 近 30 天打开次数)；对数刻度把
 *   长尾计数压进可比区间，避免一本热书把整条长尾压成看不见的小灰点。
 * - 桶位按复合分在本次样本对数空间内的极差均分：分越高桶号越大（0 = 最小字号档）。
 *   选对数刻度而不是等频分桶：等频在全同频 / 单标签等退化样本上会出现空桶或抽签式分档；
 *   选对数刻度而不是固定阈值分档：固定阈值跨书库规模不可比。
 * - 同桶内排序键：复合分降序 → 标签名升序（按字符码点，确定性不依赖本地排序）→ 入参
 *   原序号升序兜底，并列稳定序可复现，同输入两次调用逐项相等。
 * - 截断策略：超最大显示条数一律**截尾**，被截条数记入 `truncatedCount`；不合并「其他」
 *   聚合片——标签身份必须保留，聚合片会丢标签名，接线层需要回看时按全量重算即可。
 *
 * 〔边界口径·冻结〕空集、空名、零计数、负数脏数据、超长名、超大计数、超大集合、空字号档
 * 表、非法条数上限全部落封闭 [TagCloudResult] 分支或计入留痕字段；禁 `null` 兜底、禁
 * 抛异常、禁静默吞掉脏数据。
 */
object TagCloudLayout {

    /**
     * 默认最大显示条数（兜底，规格切片未给标签云一屏条数）。
     *
     * 为什么 30：书架 / 发现页标签云属辅信息区，三十个标签够铺开长尾又不压过书籍主卡；
     * 接线层可在 [layout] 入参另传，本常量只是默认值。阈值集中此处，调口径只改这一处。
     */
    const val DEFAULT_MAX_DISPLAY: Int = 30

    /**
     * 打开次数对复合分的折减系数（兜底：规格未给热度权重）。
     *
     * 为什么小于 1：书数是沉淀口径（挂了多少本），打开次数是活跃口径（近期读了多少回），
     * 热度只做微调不反客为主；系数集中此处，避免散落在计分公式里。
     */
    const val WEIGHT_FACTOR: Double = 0.5

    /**
     * 标签名字符长度上限（兜底：规格未给标签名长度）。
     *
     * 为什么留上限不截断：本件是描述内核，不换行不裁字；超长名原样带上，仅作接线层
     * 折行 / 省略号提示的参考边界。超长条数由 `overlongCount` 留痕。
     */
    const val TAG_NAME_LENGTH_LIMIT: Int = 80

    /**
     * 默认字号档表（三档，对齐 P2「同屏字号不超过 3 档」；规格切片未给标签云档位 sp，
     * 取值为兜底：辅信息区弱档 12sp / 中档 14sp / 主档 16sp，与既有切片 12sp 占位、
     * 14sp 设置行石青同一量级）。
     *
     * 为什么压到 3 档：P2 禁止同屏字号堆叠出第四档；标签云属同一屏辅信息区，档位表
     * 长度即桶数，接线层若另传档位表不得超过 3 档。
     */
    val DEFAULT_FONT_TIERS: List<FontTier> = listOf(
        FontTier(index = 0, sp = 12.0, label = "弱"),
        FontTier(index = 1, sp = 14.0, label = "中"),
        FontTier(index = 2, sp = 16.0, label = "主"),
    )

    /**
     * 参与排布的一条已归一标签。
     *
     * @param name 归一层产出的正式标签名（本件不再归一）
     * @param bookCount 挂在该标签下的书数；负数按脏数据钳为 0 并留痕
     * @param weight 可选近 30 天打开次数；`null` 表示无热度数据，负数钳为 0 并留痕
     */
    data class TagCloudInput(
        val name: String,
        val bookCount: Long,
        val weight: Double? = null,
    )

    /**
     * 一个字号档：桶号即档位下标，sp 为档位字号（描述值，接线层再换算成平台字号）。
     *
     * @param index 档下标，0 起，与桶号对齐
     * @param sp 档位字号 sp（兜底取值见 [DEFAULT_FONT_TIERS]）
     * @param label 档位人读名（弱 / 中 / 主），供接线层回源核对
     */
    data class FontTier(
        val index: Int,
        val sp: Double,
        val label: String,
    )

    /**
     * 语义色位（P1 色板：墨 / 石青 / 落文金 / 绢帛 / 纸白）；本件只出角色枚举，不出
     * 具体色值，色值派生归主题配色契约。禁紫靛色系。
     */
    enum class ColorSlot {
        /** 墨色：正文主墨，中档标签用字。 */
        INK,

        /** 石青：次要辅文色，最低桶标签用字。 */
        SLATE_BLUE,

        /** 落文金：暖金强调色，最高桶（最显眼）标签用字。 */
        GOLD,

        /** 绢帛：绢帛底色，属背景层，标签云文字位不取用，列出以闭合色板全集。 */
        SILK,

        /** 纸白：纸白底色，属背景层，标签云文字位不取用，列出以闭合色板全集。 */
        PAPER,
    }

    /**
     * 一条入选标签的排布描述（不可变纯数据）。
     *
     * @param name 正式标签名（回传上游归一结果）
     * @param bookCount 钳脏后的有效书数
     * @param weight 钳脏后的有效热度；无热度数据为 `null`
     * @param score 复合分（对数刻度，仅用于排序与分桶，不直接渲染）
     * @param bucket 桶号，0 起，越大越显眼
     * @param fontTier 命中的字号档
     * @param colorSlot 命中的语义色位
     * @param rank 排布名次，1 起，按输出顺序编号
     */
    data class TagCloudItem(
        val name: String,
        val bookCount: Long,
        val weight: Double?,
        val score: Double,
        val bucket: Int,
        val fontTier: FontTier,
        val colorSlot: ColorSlot,
        val rank: Int,
    )

    /**
     * 标签云排布封闭结果：正常成云与三类拒绝态，穷尽无遗漏。
     *
     * 为什么 sealed：边界不写进类型就一定会漏成 `null` 或静默降级；接线层按分支穷尽处理，
     * 不允许落到默认分支假装成云。
     */
    sealed class TagCloudResult {

        /**
         * 成云态：有效标签完成分桶、排序与截断。
         *
         * @param items 入选标签排布列表（已截断，名次 1 起）
         * @param totalCount 参与排布的有效标签总数（截断前）
         * @param truncatedCount 被截尾丢弃的标签条数
         * @param zeroCountCount 书数为 0 的标签条数（仍入选最低桶，留痕可查）
         * @param dirtyCount 负数计数 / 负数热度被钳零的脏数据条数
         * @param mergedDuplicateCount 同名标签被合并计数的条数（原始条数 - 去重后条数）
         * @param blankNameCount 去空白后名为空、被跳过的条数
         * @param overlongCount 长度超 [TAG_NAME_LENGTH_LIMIT] 的标签条数（原样保留）
         * @param tierCount 本次实际使用的字号档数
         */
        data class Built(
            val items: List<TagCloudItem>,
            val totalCount: Int,
            val truncatedCount: Int,
            val zeroCountCount: Int,
            val dirtyCount: Int,
            val mergedDuplicateCount: Int,
            val blankNameCount: Int,
            val overlongCount: Int,
            val tierCount: Int,
        ) : TagCloudResult()

        /** 无标签态：入参集合为空，或跳过空名后一条有效标签都不剩。 */
        data class EmptyInput(val reason: String) : TagCloudResult()

        /** 字号档表非法：空表、sp 非有限值、sp ≤ 0；不猜默认档、不就近夹取。 */
        data class InvalidTierTable(val reason: String) : TagCloudResult()

        /** 显示条数上限非法：≤ 0；不猜默认上限、不静默放宽。 */
        data class InvalidLimit(val reason: String) : TagCloudResult()
    }

    /**
     * 由已归一标签清单求解标签云排布。
     *
     * 校验顺序：字号档表闸 → 条数上限闸 → 空集闸 → 脏数据钳零与同名合并 → 计分分桶
     * 排序截断。纯函数：不读网络 / 时钟 / 存储，不就地修改入参；同一入参两次调用逐项相等。
     *
     * @param tags 已归一标签及书数 / 可选热度；顺序即并列兜底的稳定序
     * @param fontTiers 字号档表；不传走 [DEFAULT_FONT_TIERS]，长度对齐桶数（≤ 3 档）
     * @param maxDisplay 最大显示条数；不传走 [DEFAULT_MAX_DISPLAY]
     */
    fun layout(
        tags: List<TagCloudInput>,
        fontTiers: List<FontTier> = DEFAULT_FONT_TIERS,
        maxDisplay: Int = DEFAULT_MAX_DISPLAY,
    ): TagCloudResult {
        // ① 字号档表闸：空表 / 非法 sp 直接拒绝，不拿默认档顶上。
        if (fontTiers.isEmpty()) {
            return TagCloudResult.InvalidTierTable(
                "字号档表为空：无档可分桶；须由接线层传入至少一档，或走默认三档表",
            )
        }
        val badTier = fontTiers.firstOrNull { !it.sp.isFinite() || it.sp <= 0.0 }
        if (badTier != null) {
            return TagCloudResult.InvalidTierTable(
                "字号档表含非法 sp：档 ${badTier.index} sp=${badTier.sp}（须为有限正数）；不就近夹取",
            )
        }
        val tiers = fontTiers.sortedBy { it.sp }.mapIndexed { i, tier ->
            tier.copy(index = i)
        }

        // ② 条数上限闸：非正数不构成可截断的排布，拒绝交上层显式传值。
        if (maxDisplay <= 0) {
            return TagCloudResult.InvalidLimit(
                "最大显示条数为非正值：$maxDisplay（须 > 0）；不猜默认上限",
            )
        }

        // ③ 空集闸：入参本身一条标签都没有。
        if (tags.isEmpty()) {
            return TagCloudResult.EmptyInput("标签集为空，无可排布标签")
        }

        // ④ 脏数据钳零、空名跳过、同名合并；留痕计数全部进 Built 回读字段。
        val merged = LinkedHashMap<String, MergedEntry>()
        var dirtyCount = 0
        var blankNameCount = 0
        var overlongCount = 0
        for ((rawIndex, tag) in tags.withIndex()) {
            val name = tag.name.trim()
            if (name.isEmpty()) {
                blankNameCount += 1
                continue
            }
            if (name.length >= TAG_NAME_LENGTH_LIMIT) overlongCount += 1

            var count = tag.bookCount
            var weight = tag.weight
            if (count < 0) {
                dirtyCount += 1
                count = 0
            }
            if (weight != null && weight < 0) {
                dirtyCount += 1
                weight = null
            }

            val existing = merged[name]
            if (existing == null) {
                merged[name] = MergedEntry(count, weight, rawIndex)
            } else {
                merged[name] = existing.copy(
                    count = existing.count + count,
                    weight = pickWeight(existing.weight, weight),
                )
            }
        }

        if (merged.isEmpty()) {
            return TagCloudResult.EmptyInput(
                "跳过 $blankNameCount 条空名标签后无有效标签，无可排布标签",
            )
        }

        val zeroCountCount = merged.values.count { it.count == 0L }
        val mergedDuplicateCount = tags.size - merged.size - blankNameCount

        // ⑤ 计分：对数刻度，书数与热度分别 log1p 后按系数折减相加。
        val scored = merged.map { (name, entry) ->
            val score = scoreOf(entry.count, entry.weight)
            ScoredEntry(name, entry.count, entry.weight, score, entry.index)
        }
        val scores = scored.map { it.score }
        val minScore = scores.min()
        val maxScore = scores.max()

        // ⑥ 排序：复合分降序 → 名字升序 → 原序号升序（并列稳定序）。
        val ordered = scored.sortedWith(
            compareByDescending<ScoredEntry> { it.score }
                .thenBy { it.name }
                .thenBy { it.originIndex },
        )

        // ⑦ 分桶与色位：桶号按对数空间极差均分；最高桶落金，最低桶落石青，其余落墨。
        val tierCount = tiers.size
        val ranked = ordered.map { entry ->
            val bucket = bucketOf(entry.score, minScore, maxScore, tierCount)
            val tier = tiers[bucket]
            TagCloudItem(
                name = entry.name,
                bookCount = entry.count,
                weight = entry.weight,
                score = entry.score,
                bucket = bucket,
                fontTier = tier,
                colorSlot = colorOf(bucket, tierCount),
                rank = 0,
            )
        }

        // ⑧ 截尾：超上限只截尾部，被截条数回读；不合并「其他」聚合片。
        val kept = if (ranked.size > maxDisplay) ranked.subList(0, maxDisplay) else ranked
        val items = kept.mapIndexed { i, item -> item.copy(rank = i + 1) }
        val truncatedCount = ranked.size - items.size

        return TagCloudResult.Built(
            items = items,
            totalCount = ranked.size,
            truncatedCount = truncatedCount,
            zeroCountCount = zeroCountCount,
            dirtyCount = dirtyCount,
            mergedDuplicateCount = mergedDuplicateCount,
            blankNameCount = blankNameCount,
            overlongCount = overlongCount,
            tierCount = tierCount,
        )
    }

    /**
     * 回收入口：摊平归一层 [TagTaxonomyBuilder] 结果里的正式名清单，按名查书数 / 热度
     * 注入 [layout]。归一层拒绝态（空集 / 超量 / 别名成环）摊不出名字，自然落 EmptyInput，
     * 本件不另设拒绝分支。
     *
     * @param taxonomyResult 归一层封闭结果
     * @param bookCounts 正式名 → 书数；缺名按 0 处理
     * @param weights 正式名 → 近 30 天打开次数；缺名表示无热度数据
     * @param fontTiers 字号档表，口径同 [layout]
     * @param maxDisplay 最大显示条数，口径同 [layout]
     */
    fun fromTaxonomy(
        taxonomyResult: TagTaxonomyBuilder.TagTaxonomyResult,
        bookCounts: Map<String, Long>,
        weights: Map<String, Double>? = null,
        fontTiers: List<FontTier> = DEFAULT_FONT_TIERS,
        maxDisplay: Int = DEFAULT_MAX_DISPLAY,
    ): TagCloudResult {
        val labels: List<String> = when (taxonomyResult) {
            is TagTaxonomyBuilder.TagTaxonomyResult.Built ->
                flattenLabels(taxonomyResult.taxonomy)
            is TagTaxonomyBuilder.TagTaxonomyResult.BlankSkipped ->
                flattenLabels(taxonomyResult.taxonomy)
            is TagTaxonomyBuilder.TagTaxonomyResult.DeepNesting ->
                flattenLabels(taxonomyResult.taxonomy)
            is TagTaxonomyBuilder.TagTaxonomyResult.SameNameParentChild ->
                flattenLabels(taxonomyResult.taxonomy)
            is TagTaxonomyBuilder.TagTaxonomyResult.NoTags,
            is TagTaxonomyBuilder.TagTaxonomyResult.Overflow,
            is TagTaxonomyBuilder.TagTaxonomyResult.AliasCycle -> emptyList()
        }
        val inputs = labels.map { name ->
            TagCloudInput(
                name = name,
                bookCount = bookCounts[name] ?: 0L,
                weight = weights?.get(name),
            )
        }
        return layout(inputs, fontTiers, maxDisplay)
    }

    /**
     * 摊平层级树为正式名清单：父标签键与子标签名都是可独立上屏的正式标签名，
     * 按「父键首次出现序 → 子项保序」合并去重；父标签不会因子项入云而漏挂。
     * 归一层的未分类归集桶名 [TagTaxonomyBuilder.UNCLASSIFIED] 是分组桶键、不是可上屏标签，
     * 不进云标签清单；其下挂的子标签名照常保留。
     */
    private fun flattenLabels(taxonomy: Map<String, List<String>>): List<String> {
        val parents = taxonomy.keys.filter { it != TagTaxonomyBuilder.UNCLASSIFIED }
        val children = taxonomy.values.flatten()
        return (parents + children).distinct()
    }

    /** 合并条目私有收口：计数累加，热度取两条里更大的一个；原序号取首次出现位置。 */
    private data class MergedEntry(
        val count: Long,
        val weight: Double?,
        val index: Int,
    )
    private data class ScoredEntry(
        val name: String,
        val count: Long,
        val weight: Double?,
        val score: Double,
        val originIndex: Int,
    )

    /** 两条热度择大：`null` 视为无数据，不参与择大。 */
    private fun pickWeight(a: Double?, b: Double?): Double? = when {
        a == null -> b
        b == null -> a
        else -> max(a, b)
    }

    /** 复合分：ln(1 + 书数) + 系数 · ln(1 + 热度)；负数入参已在入口钳零。 */
    private fun scoreOf(count: Long, weight: Double?): Double {
        val base = ln(1.0 + count.toDouble().coerceAtLeast(0.0))
        val hot = if (weight == null) 0.0 else ln(1.0 + weight.coerceAtLeast(0.0))
        return base + WEIGHT_FACTOR * hot
    }

    /**
     * 桶位求解：对数空间极差均分成档；极差为 0（全同频 / 单标签）落中位档，不抽签。
     * 单档表所有标签都落 0 档。
     */
    private fun bucketOf(score: Double, minScore: Double, maxScore: Double, tierCount: Int): Int {
        if (tierCount == 1) return 0
        if (maxScore == minScore) return (tierCount - 1) / 2
        val t = ((score - minScore) / (maxScore - minScore)).coerceIn(0.0, 1.0)
        val bucket = (t * tierCount).toInt()
        return bucket.coerceIn(0, tierCount - 1)
    }

    /** 色位映射：最高桶金、最低桶石青、中间桶墨；单档表一律墨。 */
    private fun colorOf(bucket: Int, tierCount: Int): ColorSlot = when {
        tierCount == 1 -> ColorSlot.INK
        bucket == tierCount - 1 -> ColorSlot.GOLD
        bucket == 0 -> ColorSlot.SLATE_BLUE
        else -> ColorSlot.INK
    }
}
