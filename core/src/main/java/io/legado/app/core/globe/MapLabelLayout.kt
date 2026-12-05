package io.legado.app.core.globe

import kotlin.collections.IndexedValue
import kotlin.math.floor

/**
 * 舆图地名注记排布与避让内核（纯 JVM 纯函数，零平台依赖，不联网、不持画布、不引图形库）。
 *
 * 归属理由：给定一批地名锚点、优先级与估算注记矩形，本件只做二维排布决策——按优先级降序
 * 排队、八候选位（上下左右 + 四斜角）固定次序试位、碰撞后逐级降档（更小字号档 → 缩短名 →
 * 加省略 → 剔除登记）、密集区网格抽稀（同格只留优先级最高者）；文字实测宽度、画布描字、
 * 引线绘制、手势命中归上层另单，本件只出矩形、档位与不可变结果快照。
 *
 * 分工边界（与同包只读参考件互不越界）：地名沿革 / 古今对照归 W110 [PlaceNameHistory]，
 * 本件不考订地名、不查今名、不判年代区间；比例尺 / 指北针归 W150 [MapScaleCompass]，本件
 * 不产刻度条、不算视口跨度；地形晕渲归 W156 [TerrainHillshade]，本件不读高程场、不判隆起
 * 遮挡；上屏绘制另单，产出的 [LayoutRect] 与槽位仅供上层回算引线，不在本文件画像素。
 *
 * 优先级口径：都城（[LabelTier.CAPITAL]，rank=1）> 州府（[LabelTier.PREFECTURE]，rank=2）
 * > 县（[LabelTier.COUNTY]，rank=3）> 山川（[LabelTier.LANDMARK]，rank=4）；priority 为正
 * 整数，数值越小越优先。同优先级按「原下标升序 → id 字典序」确定性破平，全程无随机数、无
 * 时钟、无外部状态，同输入两次跑出逐位相同的矩形槽位与剔除清单。
 *
 * 边界口径：地名表空、锚点越界或非有限、优先级非正整数、展示名空白、估算尺寸 ≤0、字号档表
 * 空、档系数 ≤0、版心宽高 ≤0、注记上限 ≤0、配置留白非法 → [MapLabelLayoutResult.InsufficientData]；
 * 抽稀 / 上限截断 / 八档全用尽剔除进 [MapLabelLayoutResult.Crowded]；存活注记走过降档但无
 * 剔除 → [MapLabelLayoutResult.Degraded]；其余正常落位 → [MapLabelLayoutResult.Placed]。
 */
object MapLabelLayout {

    /** 默认候选位之间的最小留白（px）；与 [RelationForceLayout] 标签留白量级对齐。 */
    const val DEFAULT_GAP_PX: Double = 6.0

    /** 默认抽稀网格边长（px）；同一格内只留优先级最高的一条注记。 */
    const val DEFAULT_GRID_PX: Double = 100.0

    /** 默认单帧注记上限；≤0 入口拒入，不在内核静默截断。 */
    const val DEFAULT_MAX_LABELS: Int = 200

    /** 省略号字形：缩短名仍避让不开时，首尾字之间嵌入此符。 */
    const val ELLIPSIS: String = "…"

    /**
     * 跑一次注记排布。输入列表不可变，结果为纯数据快照；调用方不得回写返回的矩形清单。
     *
     * @param labels 地名注记候选快照（id 回显、展示名、优先级、锚点、估算宽高）
     * @param pageWidth 版心宽（坐标单位同上层口径；≤0 走 PAGE_NON_POSITIVE）
     * @param pageHeight 版心高；≤0 同上
     * @param config 留白 / 网格 / 上限 / 字号档集中配置；阈值全部钉在配置内，函数体不散落魔法数
     */
    fun arrange(
        labels: List<LayoutLabelInput>,
        pageWidth: Double,
        pageHeight: Double,
        config: LayoutConfig = LayoutConfig.Default,
    ): MapLabelLayoutResult {
        // 闸门①：地名表为空。无候选可排布，显式落数据不足，不出空注记层兜底。
        if (labels.isEmpty()) {
            return MapLabelLayoutResult.InsufficientData(
                LayoutInsufficientReason.EMPTY_TABLE,
                "地名注记表为空，无可排布候选",
            )
        }

        // 闸门②：版心非法。宽或高 ≤0 时矩形无内缩口径，八候选位全部越界，避让无从定义。
        if (pageWidth <= 0.0 || pageHeight <= 0.0) {
            return MapLabelLayoutResult.InsufficientData(
                LayoutInsufficientReason.PAGE_NON_POSITIVE,
                "版心宽高非法：width=$pageWidth, height=$pageHeight（须均 >0）",
            )
        }

        // 闸门③：注记上限非法。上限 ≤0 一条都不准落，区别于「超过上限被截断」的设计内剔除。
        if (config.maxLabels <= 0) {
            return MapLabelLayoutResult.InsufficientData(
                LayoutInsufficientReason.CAP_NON_POSITIVE,
                "注记上限非法：maxLabels=${config.maxLabels}（须为正整数）",
            )
        }

        // 闸门④：字号档表为空。没有任何字号档可降，降档链无从谈起，整体拒入而非只落原档。
        if (config.tiers.isEmpty()) {
            return MapLabelLayoutResult.InsufficientData(
                LayoutInsufficientReason.EMPTY_TIER_TABLE,
                "字号档表为空，无可用字号档位",
            )
        }

        // 闸门⑤：档系数非法。scale ≤0 时矩形宽高退化为 0；负留白 / 非正网格同理无定义。
        if (config.tiers.any { it.scale <= 0.0 }) {
            return MapLabelLayoutResult.InsufficientData(
                LayoutInsufficientReason.TIER_SCALE_NON_POSITIVE,
                "存在字号档系数 ≤0：${config.tiers.joinToString { it.scale.toString() }}",
            )
        }
        if (config.gapPx < 0.0 || config.gridSizePx <= 0.0) {
            return MapLabelLayoutResult.InsufficientData(
                LayoutInsufficientReason.INVALID_CONFIG,
                "配置非法：gapPx=${config.gapPx}, gridSizePx=${config.gridSizePx}",
            )
        }

        // 闸门⑥：逐条合法性。优先级 / 名 / 锚点 / 尺寸任一硬伤整体拒入；
        // 为什么整体拒入而非跳过单条：边界不写进类型就一定会漏，单测逐分支钉死。
        labels.forEachIndexed { index, label ->
            if (label.priority <= 0) {
                return MapLabelLayoutResult.InsufficientData(
                    LayoutInsufficientReason.PRIORITY_NON_POSITIVE,
                    "第 $index 条注记「${label.id}」优先级非正整数：${label.priority}",
                )
            }
            if (label.name.isBlank()) {
                return MapLabelLayoutResult.InsufficientData(
                    LayoutInsufficientReason.NAME_BLANK,
                    "第 $index 条注记「${label.id}」展示名为空白",
                )
            }
            if (!label.anchorX.isFinite() || !label.anchorY.isFinite()) {
                return MapLabelLayoutResult.InsufficientData(
                    LayoutInsufficientReason.NON_FINITE_INPUT,
                    "第 $index 条注记「${label.id}」锚点非有限（NaN / 无穷）",
                )
            }
            if (label.anchorX < 0.0 || label.anchorY < 0.0 ||
                label.anchorX > pageWidth || label.anchorY > pageHeight
            ) {
                return MapLabelLayoutResult.InsufficientData(
                    LayoutInsufficientReason.ANCHOR_OUT_OF_BOUNDS,
                    "第 $index 条注记「${label.id}」锚点越界：" +
                        "(${label.anchorX}, ${label.anchorY}) ∉ [0,$pageWidth]×[0,$pageHeight]",
                )
            }
            if (label.baseWidth <= 0.0 || label.baseHeight <= 0.0) {
                return MapLabelLayoutResult.InsufficientData(
                    LayoutInsufficientReason.SIZE_NON_POSITIVE,
                    "第 $index 条注记「${label.id}」估算宽高 ≤0：" +
                        "w=${label.baseWidth}, h=${label.baseHeight}",
                )
            }
        }

        // ⑦ 网格抽稀：按锚点落格分组，同格只留优先级最高（rank 最小，破平按原下标、id）者；
        //    被抽稀注记记 dropped 并标 GRID_THINNING，供上层回显统计。
        val grouped = labels.withIndex().groupBy {
            cellOf(it.value.anchorX, it.value.anchorY, config.gridSizePx)
        }
        val survivors = mutableListOf<IndexedValue<LayoutLabelInput>>()
        val dropped = mutableListOf<LayoutDroppedLabel>()
        for (group in grouped.values) {
            val ordered = group.sortedWith(SURVIVOR_ORDER)
            val keeper = ordered.first()
            survivors += keeper
            ordered.drop(1).forEach { entry ->
                // 同锚点者属同点位碰撞，交后续槽位避让换位，不按网格冗余抽稀；
                // 同格但锚点不同才视为格内冗余注记剔除。
                val sameAnchor = entry.value.anchorX == keeper.value.anchorX &&
                    entry.value.anchorY == keeper.value.anchorY
                if (sameAnchor) {
                    survivors += entry
                } else {
                    dropped += toDropped(entry.value, LayoutDropReason.GRID_THINNING)
                }
            }
        }

        // ⑧ 上限截断：抽稀后仍超上限时，按优先级降序保留前 maxLabels，尾部记 CAP_CAPPED。
        survivors.sortWith(SURVIVOR_ORDER)
        if (survivors.size > config.maxLabels) {
            survivors.drop(config.maxLabels).forEach { entry ->
                dropped += toDropped(entry.value, LayoutDropReason.CAP_CAPPED)
            }
            survivors.subList(config.maxLabels, survivors.size).clear()
        }

        // ⑨ 排队落位：优先级降序（都城先占好位），后来者避让已落位矩形。
        val placedRects = mutableListOf<LayoutRect>()
        val placed = mutableListOf<LayoutPlacedLabel>()
        for (entry in survivors) {
            val outcome = tryPlace(entry.value, placedRects, pageWidth, pageHeight, config)
            when (outcome) {
                is PlaceOutcome.Placed -> {
                    placed += outcome.label
                    placedRects += outcome.label.rect
                }
                is PlaceOutcome.Dropped -> dropped += outcome.drop
            }
        }

        // ⑩ 出口分流：有剔除 → Crowded；无剔除但存活注记走过降档链 → Degraded；其余 Placed。
        return when {
            dropped.isNotEmpty() -> MapLabelLayoutResult.Crowded(
                labels = placed,
                dropped = dropped,
                reason = crowdReason(dropped),
            )
            placed.any { it.presentation != LabelPresentation.ORIGINAL } ->
                MapLabelLayoutResult.Degraded(
                    labels = placed,
                    reason = LayoutDegradedReason.PRESENTATION_DOWNGRADED,
                )
            else -> MapLabelLayoutResult.Placed(labels = placed, dropped = dropped)
        }
    }

    /**
     * 单条注记试位：逐级走降档链，每一级在八个候选位上按 [SLOT_ORDER] 固定次序试；
     * 命中「在版心内且不与已落位矩形相交」的位即落，全链用尽则剔除登记。
     */
    private fun tryPlace(
        label: LayoutLabelInput,
        placedRects: List<LayoutRect>,
        pageWidth: Double,
        pageHeight: Double,
        config: LayoutConfig,
    ): PlaceOutcome {
        val stages = buildStages(label, config)
        for (stage in stages) {
            val ratio = stage.displayName.length.toDouble() / label.name.length.coerceAtLeast(1)
            val width = label.baseWidth * stage.scale * ratio
            val height = label.baseHeight * stage.scale
            for (slot in SLOT_ORDER) {
                val rect = rectAt(label.anchorX, label.anchorY, width, height, config.gapPx, slot)
                if (!rect.inside(pageWidth, pageHeight)) continue
                if (placedRects.any { it.overlaps(rect) }) continue
                return PlaceOutcome.Placed(
                    label = LayoutPlacedLabel(
                        id = label.id,
                        displayName = stage.displayName,
                        priority = label.priority,
                        anchorX = label.anchorX,
                        anchorY = label.anchorY,
                        rect = rect,
                        slot = slot,
                        presentation = stage.presentation,
                        tierIndex = stage.tierIndex,
                    ),
                )
            }
        }
        return PlaceOutcome.Dropped(toDropped(label, LayoutDropReason.SLOTS_EXHAUSTED))
    }

    /**
     * 构造降档链：原名字号档 0 → 其余字号档（同名缩字）→ 缩短名（首字 + 末字，末档）→
     * 省略名（首字 + … + 末字，末档）。链序固定，不随机跳档；档表只有一档时缩字级自动为空。
     */
    private fun buildStages(label: LayoutLabelInput, config: LayoutConfig): List<LayoutStage> {
        val tiers = config.tiers
        val lastScale = tiers.last().scale
        val lastIndex = tiers.lastIndex
        return buildList {
            add(LayoutStage(label.name, tiers[0].scale, LabelPresentation.ORIGINAL, 0))
            tiers.drop(1).forEachIndexed { i, tier ->
                add(LayoutStage(label.name, tier.scale, LabelPresentation.FONT_DOWN, i + 1))
            }
            add(
                LayoutStage(
                    shortenName(label.name),
                    lastScale,
                    LabelPresentation.SHORTENED_NAME,
                    lastIndex,
                ),
            )
            add(
                LayoutStage(
                    ellipsizeName(label.name),
                    lastScale,
                    LabelPresentation.ELLIPSIS_NAME,
                    lastIndex,
                ),
            )
        }
    }

    /** 缩短名：长度 ≤2 保持原样；否则只保留首字与末字，中间字让位给避让。 */
    fun shortenName(name: String): String = when {
        name.length <= 2 -> name
        else -> name.first().toString() + name.last().toString()
    }

    /** 省略名：长度 ≤1 保持原样；否则首字 + [ELLIPSIS] + 末字，标明原名有省略。 */
    fun ellipsizeName(name: String): String = when {
        name.length <= 1 -> name
        else -> name.first().toString() + ELLIPSIS + name.last().toString()
    }

    /**
     * 按候选位算注记矩形：槽位枚举的 dx / dy 给出相对锚点的方位，矩形中心沿该方向平移
     * 半宽（或半高）加留白；矩形与锚点一起落库，上层可由锚点 + 矩形中心回算引线。
     */
    private fun rectAt(
        anchorX: Double,
        anchorY: Double,
        width: Double,
        height: Double,
        gap: Double,
        slot: LabelAnchorSlot,
    ): LayoutRect {
        val centerX = when (slot.dx) {
            -1.0 -> anchorX - width / 2.0 - gap
            1.0 -> anchorX + width / 2.0 + gap
            else -> anchorX
        }
        val centerY = when (slot.dy) {
            -1.0 -> anchorY - height / 2.0 - gap
            1.0 -> anchorY + height / 2.0 + gap
            else -> anchorY
        }
        return LayoutRect(
            x0 = centerX - width / 2.0,
            y0 = centerY - height / 2.0,
            x1 = centerX + width / 2.0,
            y1 = centerY + height / 2.0,
        )
    }

    /** 抽稀网格坐标：锚点落在哪一格；网格边长 ≤0 已在入口闸门拒入，这里只做整除落格。 */
    private fun cellOf(anchorX: Double, anchorY: Double, gridSize: Double): Pair<Int, Int> =
        floor(anchorX / gridSize).toInt() to floor(anchorY / gridSize).toInt()

    /** 排队破平：优先级升序 → 原下标升序 → id 字典序；顺序固定，两次运行逐位一致。 */
    private val SURVIVOR_ORDER = compareBy<IndexedValue<LayoutLabelInput>>(
        { it.value.priority },
        { it.index },
        { it.value.id },
    )

    /** 剔除快照私有转换；原因枚举由决策循环传入，落位侧不自己判剔除类别。 */
    private fun toDropped(label: LayoutLabelInput, reason: LayoutDropReason): LayoutDroppedLabel =
        LayoutDroppedLabel(
            id = label.id,
            name = label.name,
            priority = label.priority,
            anchorX = label.anchorX,
            anchorY = label.anchorY,
            reason = reason,
        )

    /** Crowded 原因归并：八档全用尽剔除优先级最高，其次网格抽稀，再次上限截断。 */
    private fun crowdReason(dropped: List<LayoutDroppedLabel>): LayoutCrowdReason = when {
        dropped.any { it.reason == LayoutDropReason.SLOTS_EXHAUSTED } ->
            LayoutCrowdReason.SLOTS_EXHAUSTED
        dropped.any { it.reason == LayoutDropReason.GRID_THINNING } ->
            LayoutCrowdReason.GRID_THINNING
        else -> LayoutCrowdReason.CAP_CAPPED
    }

    /** 试位中间结果：落位给矩形快照，剔除给剔除快照；分支不外泄 null。 */
    private sealed class PlaceOutcome {
        data class Placed(val label: LayoutPlacedLabel) : PlaceOutcome()
        data class Dropped(val drop: LayoutDroppedLabel) : PlaceOutcome()
    }

    /** 降档链单级中间快照：展示名、档系数、呈现档位、字号档下标。 */
    private data class LayoutStage(
        val displayName: String,
        val scale: Double,
        val presentation: LabelPresentation,
        val tierIndex: Int,
    )
}

// ─────────────────────────── 输入数据 ───────────────────────────

/**
 * 地名类别（优先级秩口径）：声明顺序即优先级从高到低。
 * [rank] 越小越优先；输入候选的 [LayoutLabelInput.priority] 应取对应 rank。
 */
enum class LabelTier(
    /** 优先级秩：1 最高（都城），4 最低（山川）。 */
    val rank: Int,
    /** 类别中文名，供上层回显，内核不参与匹配。 */
    val title: String,
) {
    CAPITAL(1, "都城"), PREFECTURE(2, "州府"), COUNTY(3, "县"), LANDMARK(4, "山川"),
}

/**
 * 注记候选（不可变快照）。[priority] 正整数、越小越优先，口径对齐 [LabelTier.rank]；
 * 锚点越界 / 非有限、名空白、宽高 ≤0 均在入口闸门拒入。
 */
data class LayoutLabelInput(
    val id: String,
    val name: String,
    val priority: Int,
    val anchorX: Double,
    val anchorY: Double,
    val baseWidth: Double,
    val baseHeight: Double,
)

/**
 * 字号档（不可变）：[scale] 为相对原档的宽高系数；档表按顺序即降档顺序，首档为原档。
 *
 * @param scale 宽高系数；≤0 入口拒入
 * @param label 档位可读标注（如「原档」「小字」），供上层回显
 */
data class LayoutSizeTier(
    val scale: Double,
    val label: String,
)

/**
 * 排布集中配置：阈值与系数全部钉在这一处，函数体内不散落魔法数；调参只动本类。
 */
data class LayoutConfig(
    /** 相邻注记矩形之间的最小留白（px）；<0 走 INVALID_CONFIG。 */
    val gapPx: Double = MapLabelLayout.DEFAULT_GAP_PX,
    /** 抽稀网格边长（px）；≤0 走 INVALID_CONFIG。 */
    val gridSizePx: Double = MapLabelLayout.DEFAULT_GRID_PX,
    /** 单帧注记上限；≤0 走 CAP_NON_POSITIVE。 */
    val maxLabels: Int = MapLabelLayout.DEFAULT_MAX_LABELS,
    /** 字号档表；空表走 EMPTY_TIER_TABLE，系数 ≤0 走 TIER_SCALE_NON_POSITIVE。 */
    val tiers: List<LayoutSizeTier> = DEFAULT_TIERS,
) {
    companion object {
        /** 默认字号档：原档 1.0 → 小字 0.78；缩字档不足时由降档链自动跳过。
         *  须先于 [Default] 声明：构造器默认参数读取本字段，伴生对象按声明序初始化，后声明会取到 null 抛 NPE。 */
        val DEFAULT_TIERS: List<LayoutSizeTier> = listOf(
            LayoutSizeTier(scale = 1.0, label = "原档"),
            LayoutSizeTier(scale = 0.78, label = "小字"),
        )

        /** 默认配置实例；单测可调参拷贝（copy）后传入。 */
        val Default: LayoutConfig = LayoutConfig()
    }
}

// ─────────────────────────── 输出数据 ───────────────────────────

/**
 * 已落位注记快照（不可变）。矩形与锚点成对保留：上层可由 (anchorX, anchorY) 与矩形中心
 * 回算引线走向，不必反查内核。
 *
 * @param displayName 落位时的展示名（可能已缩短 / 加省略，以 [presentation] 为准）
 * @param rect 注记矩形（自实现几何，不含平台测量结果）
 * @param slot 八候选位之一；[presentation] 说明走过哪一级降档
 * @param tierIndex 命中的字号档下标（对应 [LayoutConfig.tiers]）
 */
data class LayoutPlacedLabel(
    val id: String,
    val displayName: String,
    val priority: Int,
    val anchorX: Double,
    val anchorY: Double,
    val rect: LayoutRect,
    val slot: LabelAnchorSlot,
    val presentation: LabelPresentation,
    val tierIndex: Int,
)

/** 被剔除注记快照（不可变）；锚点与原名保留，供上层调试回显与统计剔除原因。 */
data class LayoutDroppedLabel(
    val id: String,
    val name: String,
    val priority: Int,
    val anchorX: Double,
    val anchorY: Double,
    val reason: LayoutDropReason,
)

/**
 * 注记矩形（自实现轴对齐矩形，不引图形库）。
 * 坐标为版心坐标；[x0] ≤ [x1]、[y0] ≤ [y1] 由 [MapLabelLayout.rectAt] 构造保证。
 */
data class LayoutRect(
    val x0: Double,
    val y0: Double,
    val x1: Double,
    val y1: Double,
) {
    /** 矩形中心 x；引线回算用。 */
    val centerX: Double get() = (x0 + x1) / 2.0

    /** 矩形中心 y；引线回算用。 */
    val centerY: Double get() = (y0 + y1) / 2.0

    /** 是否完全落在版心内（含边界）；越界候选位直接跳过，不静默夹取。 */
    fun inside(pageWidth: Double, pageHeight: Double): Boolean =
        x0 >= 0.0 && y0 >= 0.0 && x1 <= pageWidth && y1 <= pageHeight

    /** 相交判定：严格不等式，贴边不判冲突（对齐同包避让口径）。 */
    fun overlaps(other: LayoutRect): Boolean =
        x0 < other.x1 && x1 > other.x0 && y0 < other.y1 && y1 > other.y0
}

/**
 * 八候选位枚举：上下左右 + 四斜角。[dx] / [dy] 为方位单位分量：
 * -1 = 负向，0 = 居中，1 = 正向；槽位试位次序见 [SLOT_ORDER]。
 */
enum class LabelAnchorSlot(
    /** 水平方位分量：-1 左，0 居中，1 右。 */
    val dx: Double,
    /** 垂直方位分量：-1 上，0 居中，1 下。 */
    val dy: Double,
) {
    TOP(0.0, -1.0), BOTTOM(0.0, 1.0), LEFT(-1.0, 0.0), RIGHT(1.0, 0.0),
    TOP_LEFT(-1.0, -1.0), TOP_RIGHT(1.0, -1.0), BOTTOM_LEFT(-1.0, 1.0), BOTTOM_RIGHT(1.0, 1.0),
}

/** 候选位固定试位次序：先正四方位，后四斜角；次序写死，保证两次运行逐位相同。 */
val SLOT_ORDER: List<LabelAnchorSlot> = listOf(
    LabelAnchorSlot.TOP,
    LabelAnchorSlot.BOTTOM,
    LabelAnchorSlot.LEFT,
    LabelAnchorSlot.RIGHT,
    LabelAnchorSlot.TOP_LEFT,
    LabelAnchorSlot.TOP_RIGHT,
    LabelAnchorSlot.BOTTOM_LEFT,
    LabelAnchorSlot.BOTTOM_RIGHT,
)

/** 落位呈现档位：原档 / 缩字档 / 缩短名 / 省略名；顺序即降档链次序。 */
enum class LabelPresentation {
    ORIGINAL, FONT_DOWN, SHORTENED_NAME, ELLIPSIS_NAME,
}

/** 剔除原因枚举：抽稀 / 上限截断 / 八档全用尽，三类分开记账，不合并成笼统「拥挤」。 */
enum class LayoutDropReason {
    GRID_THINNING, CAP_CAPPED, SLOTS_EXHAUSTED,
}

/** Crowded 归并原因：按剔除清单中最高严重度取一类，供上层选择拥挤提示文案。 */
enum class LayoutCrowdReason {
    SLOTS_EXHAUSTED, GRID_THINNING, CAP_CAPPED,
}

/** 降级原因枚举：存活注记走过降档链但无剔除，reason 说明降级类别。 */
enum class LayoutDegradedReason {
    PRESENTATION_DOWNGRADED,
}

/** 拒入原因枚举：覆盖空表、越界、非法优先级 / 尺寸 / 档表 / 版心 / 上限等显式分支。 */
enum class LayoutInsufficientReason {
    EMPTY_TABLE, PAGE_NON_POSITIVE, CAP_NON_POSITIVE, EMPTY_TIER_TABLE,
    TIER_SCALE_NON_POSITIVE, INVALID_CONFIG, PRIORITY_NON_POSITIVE, NAME_BLANK,
    NON_FINITE_INPUT, ANCHOR_OUT_OF_BOUNDS, SIZE_NON_POSITIVE,
}

/**
 * 排布统一结论（sealed 四态；恒非 null，四态之外不抛异常、不返 `null`）。
 */
sealed interface MapLabelLayoutResult {

    /** 正常落位：[labels] 为可见注记，[dropped] 为本帧剔除清单（正常态下应为空）。 */
    data class Placed(
        val labels: List<LayoutPlacedLabel>,
        val dropped: List<LayoutDroppedLabel>,
    ) : MapLabelLayoutResult

    /**
     * 拥挤分支：部分注记被剔除登记；[reason] 归并剔除类别，[dropped] 逐条带原因。
     */
    data class Crowded(
        val labels: List<LayoutPlacedLabel>,
        val dropped: List<LayoutDroppedLabel>,
        val reason: LayoutCrowdReason,
    ) : MapLabelLayoutResult

    /** 降级分支：无剔除，但存活注记以降档形态落位；[reason] 说明降级类别。 */
    data class Degraded(
        val labels: List<LayoutPlacedLabel>,
        val reason: LayoutDegradedReason,
    ) : MapLabelLayoutResult

    /** 拒绝 / 数据不足：输入或配置硬伤；[reason] 带回分支枚举，[detail] 带回中文理由。 */
    data class InsufficientData(
        val reason: LayoutInsufficientReason,
        val detail: String,
    ) : MapLabelLayoutResult
}
