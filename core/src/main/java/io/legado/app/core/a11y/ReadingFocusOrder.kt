package io.legado.app.core.a11y

/**
 * 阅读页无障碍朗读焦点顺序与语义角色规划内核（纯 JVM、确定性规则；零平台依赖、零时钟、零网络）。
 *
 * 为什么归 core：给定一页已排版元素（类型 / 装饰性 / 可交互 / 视觉坐标 / 语义文本），
 * 产出「读屏按什么顺序逐项朗读、每项报什么语义角色」的决策数据；不接 TalkBack / Compose
 * 语义树，不读皮肤字号与配色，不引平台 API。实际焦点高亮、手势落点、语音合成归后置接线层。
 *
 * 〔排序三规则〕
 * 1. 视觉顺序优先：横排先上后下、同行先左后右；竖排先右后左、同列先上后下（[direction]）。
 * 2. 装饰性跳过：[FocusElement.decorative] 为真的元素一律不进焦点树，进 [SkippedItem]。
 * 3. 浮动条后置：[FocusElementType.FLOAT_ACTION_BAR] / [FocusElementType.PAGER_BAR]
 *    整体排在正文流之后；浮层内部再按视觉坐标排序。
 *
 * 〔归组口径〕批注 / 脚注（NOTE）就近归组到坐标最近的正文锚点（标题 / 正文 / 图 / 表格），
 * 同组内锚点先读、注紧随其后；嵌套批注经 [FocusElement.parentId] 继承父注所在组，
 * 父注被剔除或父链成环时降级挂就近锚点。组只挂归属，不合并朗读文本。
 *
 * 〔边界口径〕空序列 → [FocusOrder.EmptyInput]；全部装饰性 / 不可交互浮层 →
 * [FocusOrder.AllDecorative]（空序不崩）；重复 id 首现保留、后续入跳过表；语义文本 /
 * 替代文本缺失按类型兜底；父 id 悬空降级挂锚。禁 `null` 兜底、禁静默降级、禁抛异常。
 *
 * 〔确定性〕纯函数：同输入两次结果逐字段一致；坐标全等时比较器回退原始插入序号，
 * 不读时钟 / Locale / 外部配置，不依赖插入序号以外的不确定量。
 */
object ReadingFocusOrder {

    /**
     * 同行（横排）/ 同列（竖排）坐标容差。兜底口径：上游坐标单位（px / dp）未定义，
     * 取 8 个坐标单位；渲染层拿到真实行高后可覆写此值。为什么不取 0：同行元素基线
     * 常有亚行高错位，0 容差会把同一行拆成多行乱序。
     */
    const val ROW_ALIGN_TOLERANCE: Int = 8

    /**
     * 长段切块提示阈值：单段去空白后字符数超过即标 [FocusItem.needsChunk]。
     * 兜底口径：规格切片未给段长，取 200；本件只提示不切，字符级切块交 voice 件排队。
     */
    const val LONG_PARAGRAPH_CHARS: Int = 200

    /**
     * 浮层相邻小按钮合并的坐标间距上限。兜底口径：坐标单位未定义，取 24；
     * 两轴间距均不超此值才视为相邻，避免把远隔控件捏成一组。
     */
    const val NEIGHBOR_MERGE_GAP: Int = 24

    /**
     * 相邻小按钮合并组上限。兜底取值 5：超出上限保留单项不继续并入；
     * 理由：读屏一次吞入过多动作，用户无法逐项定位，宁可不合并。
     */
    const val MERGE_GROUP_MAX: Int = 5

    /** 图片无替代文本且无语义文本时的兜底朗读词；不猜图片内容，不抛异常。 */
    const val IMAGE_MISSING_ALT: String = "图片（无替代文本）"

    /** 就近归组距离中纵向错位的权重：行优先阅读，纵向错位比横向错位更靠右。兜底取值。 */
    private const val ROW_WEIGHT: Int = 10

    /**
     * 规划入口：对一页元素出朗读焦点顺序、语义角色与跳过清单。
     *
     * 校验顺序：空序列闸 → 装饰 / 重复 id / 不可交互浮层剔除 → 正文流与浮层分区 →
     * 视觉坐标排序 → 就近归组（含嵌套继承）→ 浮层相邻小按钮合并 → 三态收口。
     * 任一非法维度落封闭 sealed 分支，禁默认值静默降级。
     *
     * @param elements 阅读页元素序列；空表返回 [FocusOrder.EmptyInput]。
     * @param direction 排版方向；横排 [ReadingDirection.HORIZONTAL] 为默认。
     * @return 三态互斥结果：[FocusOrder.Ready] / [FocusOrder.EmptyInput] /
     *   [FocusOrder.AllDecorative]。
     */
    fun plan(
        elements: List<FocusElement>,
        direction: ReadingDirection = ReadingDirection.HORIZONTAL,
    ): FocusOrder {
        if (elements.isEmpty()) {
            return FocusOrder.EmptyInput("元素序列为空：阅读页无可读元素，须上层回传页面元素")
        }

        val seenIds = HashSet<String>()
        val skipped = mutableListOf<SkippedItem>()
        val retained = mutableListOf<Indexed>()

        elements.forEachIndexed { index, el ->
            when {
                el.decorative -> skipped += SkippedItem(
                    el.id, index, SkipReason.DECORATIVE, "装饰性元素不进朗读焦点树",
                )
                !seenIds.add(el.id) -> skipped += SkippedItem(
                    el.id, index, SkipReason.DUPLICATE_ID, "重复 id：仅保留首现元素",
                )
                isFloating(el.type) && !el.interactive -> skipped += SkippedItem(
                    el.id, index, SkipReason.NON_INTERACTIVE_FLOAT, "浮层元素不可交互，无动作可触达",
                )
                else -> retained += Indexed(el, index)
            }
        }

        if (retained.isEmpty()) {
            return FocusOrder.AllDecorative(
                skipped, "全部元素被跳过：无装饰性以外的可读焦点，空序交付不崩",
            )
        }

        val byId: Map<String, Indexed> = retained.associateBy { it.el.id }
        val mainCandidates = retained.filterNot { isFloating(it.el.type) }
        val floatCandidates = retained.filter { isFloating(it.el.type) }

        val comparator = visualComparator(direction)
        val anchors = mainCandidates
            .filterNot { isNote(it.el.type) }
            .sortedWith(comparator)
        val notes = mainCandidates
            .filter { isNote(it.el.type) }
            .sortedWith(comparator)

        // 就近归组：注挂锚点；嵌套注沿 parentId 链上溯到顶层注，继承其组。
        val notesByAnchor = HashMap<String, MutableList<Indexed>>()
        val ungrouped = mutableListOf<Indexed>()
        for (note in notes) {
            val anchor = resolveAnchor(note, anchors, byId)
            if (anchor != null) {
                notesByAnchor.getOrPut(anchor.el.id) { mutableListOf() } += note
            } else {
                ungrouped += note
            }
        }

        val mainFlow = mutableListOf<FocusItem>()
        val groups = mutableListOf<FocusGroup>()
        for (anchor in anchors) {
            val groupNotes = notesByAnchor[anchor.el.id].orEmpty().sortedWith(comparator)
            // 锚点无同组注时归组为空，groupId 记 null；有注才挂锚点 id。
            val anchorGroupId = if (groupNotes.isNotEmpty()) anchor.el.id else null
            mainFlow += toItem(anchor, groupId = anchorGroupId, mergedIds = emptyList())
            groupNotes.forEach { mainFlow += toItem(it, groupId = anchor.el.id, mergedIds = emptyList()) }
            if (groupNotes.isNotEmpty()) {
                groups += FocusGroup(
                    groupId = anchor.el.id,
                    anchorId = anchor.el.id,
                    noteIds = groupNotes.map { it.el.id },
                )
            }
        }
        ungrouped.forEach { mainFlow += toItem(it, groupId = null, mergedIds = emptyList()) }

        val floating = mergeFloatingButtons(floatCandidates.sortedWith(comparator), comparator)

        return FocusOrder.Ready(
            mainFlow = mainFlow,
            floating = floating,
            skipped = skipped,
            groups = groups,
        )
    }

    // ---- 内部实现 ----

    /** 浮层类型判定：操作条与翻页条整体后置。 */
    private fun isFloating(type: FocusElementType): Boolean =
        type == FocusElementType.FLOAT_ACTION_BAR || type == FocusElementType.PAGER_BAR

    /** 注类型判定：批注与脚注同属 NOTE 角色，归组口径一致。 */
    private fun isNote(type: FocusElementType): Boolean =
        type == FocusElementType.ANNOTATION || type == FocusElementType.FOOTNOTE

    /** 视觉坐标比较器：分区内先按阅读方向主轴排序，容差内退次轴，全等回退插入序号（稳定序）。 */
    private fun visualComparator(direction: ReadingDirection): Comparator<Indexed> = Comparator { a, b ->
        val pa = a.el.point
        val pb = b.el.point
        when (direction) {
            ReadingDirection.HORIZONTAL -> {
                val rowDiff = pa.y - pb.y
                val rowCmp = if (kotlin.math.abs(rowDiff) <= ROW_ALIGN_TOLERANCE) 0 else rowDiff
                if (rowCmp != 0) rowCmp else {
                    val colCmp = pa.x - pb.x
                    if (colCmp != 0) colCmp else a.index.compareTo(b.index)
                }
            }
            ReadingDirection.VERTICAL -> {
                // 竖排从右往左列：x 大者先读；同列 y 小者先读。
                val colDiff = pb.x - pa.x
                val colCmp = if (kotlin.math.abs(colDiff) <= ROW_ALIGN_TOLERANCE) 0 else colDiff
                if (colCmp != 0) colCmp else {
                    val rowCmp = pa.y - pb.y
                    if (rowCmp != 0) rowCmp else a.index.compareTo(b.index)
                }
            }
        }
    }

    /**
     * 解析注的锚点：沿 parentId 链迭代上溯（环保护，不递归防爆栈）；顶层命中锚点直接挂，
     * 顶层仍是注或父链悬空时取坐标最近锚点；整页无锚点返回 null（注保留为无组项）。
     */
    private fun resolveAnchor(
        note: Indexed,
        anchors: List<Indexed>,
        byId: Map<String, Indexed>,
    ): Indexed? {
        var cursor: Indexed? = note
        val chain = HashSet<String>()
        while (cursor != null) {
            val pid = cursor.el.parentId ?: break
            if (!chain.add(pid)) break // 父链成环：停在上一环，不无限上溯
            cursor = byId[pid] ?: break
        }
        val top = cursor ?: note
        anchors.firstOrNull { it.el.id == top.el.id }?.let { return it }
        return nearestAnchor(top, anchors)
    }

    /** 就近锚点：行优先距离最小者；锚点表为空返回 null。 */
    private fun nearestAnchor(note: Indexed, anchors: List<Indexed>): Indexed? {
        if (anchors.isEmpty()) return null
        var best = anchors.first()
        var bestDist = focusDistance(note.el.point, best.el.point)
        for (anchor in anchors) {
            val d = focusDistance(note.el.point, anchor.el.point)
            if (d < bestDist) {
                best = anchor
                bestDist = d
            }
        }
        return best
    }

    /** 行优先距离：纵向错位乘 [ROW_WEIGHT]，同行内再比横向距离；确定性纯整数比较。 */
    private fun focusDistance(a: VisualPoint, b: VisualPoint): Int {
        val dy = kotlin.math.abs(a.y - b.y)
        val dx = kotlin.math.abs(a.x - b.x)
        return dy * ROW_WEIGHT + dx
    }

    /**
     * 浮层相邻小按钮合并：已按坐标排序；相邻（两轴间距均 ≤ [NEIGHBOR_MERGE_GAP]）且
     * 可交互的按钮成组，组大小不超 [MERGE_GROUP_MAX]；合并项保留子 id 清单，单项不包装。
     * 正文流内可交互词条不在此合并（避免吞掉书内跳转）。
     */
    private fun mergeFloatingButtons(ordered: List<Indexed>, comparator: Comparator<Indexed>): List<FocusItem> {
        val result = mutableListOf<FocusItem>()
        var i = 0
        while (i < ordered.size) {
            val group = mutableListOf(ordered[i])
            var j = i + 1
            while (j < ordered.size &&
                group.size < MERGE_GROUP_MAX &&
                adjacent(group.last(), ordered[j])
            ) {
                group += ordered[j]
                j += 1
            }
            if (group.size == 1) {
                result += toItem(group.first(), groupId = null, mergedIds = emptyList())
            } else {
                val mergedText = group.joinToString("、") { readableText(it.el) }
                result += FocusItem(
                    elementId = group.first().el.id,
                    role = FocusRole.BUTTON,
                    readableText = "操作组：$mergedText",
                    groupId = null,
                    originIndex = group.first().index,
                    needsChunk = false,
                    mergedIds = group.map { it.el.id },
                    noteKind = null,
                )
            }
            i = j
        }
        return result
    }

    /** 两浮层控件是否相邻：两轴绝对间距均不超合并间距上限。 */
    private fun adjacent(a: Indexed, b: Indexed): Boolean =
        kotlin.math.abs(a.el.point.x - b.el.point.x) <= NEIGHBOR_MERGE_GAP &&
            kotlin.math.abs(a.el.point.y - b.el.point.y) <= NEIGHBOR_MERGE_GAP

    /** 语义角色映射：类型 → 读屏角色；角色表固定六类，新增类型须在此穷尽。 */
    private fun roleOf(el: FocusElement): FocusRole = when (el.type) {
        FocusElementType.CHAPTER_HEADING -> FocusRole.HEADING
        FocusElementType.BODY_PARAGRAPH -> FocusRole.PARAGRAPH
        FocusElementType.ANNOTATION, FocusElementType.FOOTNOTE -> FocusRole.NOTE
        FocusElementType.IMAGE -> FocusRole.IMAGE
        FocusElementType.TABLE -> FocusRole.LIST
        FocusElementType.FLOAT_ACTION_BAR, FocusElementType.PAGER_BAR -> FocusRole.BUTTON
    }

    /** 朗读文本生成：按类型兜底；语义文本缺失不抛异常，给类型化占位词。 */
    private fun readableText(el: FocusElement): String {
        val raw = el.semanticText?.trim().orEmpty()
        return when (el.type) {
            FocusElementType.CHAPTER_HEADING -> {
                val level = el.headingLevel.coerceAtLeast(1)
                if (raw.isEmpty()) "标题（第 $level 级）" else "标题（第 $level 级）：$raw"
            }
            FocusElementType.BODY_PARAGRAPH -> raw.ifEmpty { "正文段落（无文本）" }
            FocusElementType.ANNOTATION -> "批注：${raw.ifEmpty { "批注（无文本）" }}"
            FocusElementType.FOOTNOTE -> "脚注：${raw.ifEmpty { "脚注（无文本）" }}"
            FocusElementType.IMAGE -> el.altText?.trim()?.ifEmpty { null } ?: raw.ifEmpty { IMAGE_MISSING_ALT }
            FocusElementType.TABLE -> {
                val cellCount = el.childIds.size
                if (raw.isEmpty()) "表格（$cellCount 格）" else "表格（$cellCount 格）：$raw"
            }
            FocusElementType.FLOAT_ACTION_BAR -> raw.ifEmpty { "浮动操作按钮" }
            FocusElementType.PAGER_BAR -> raw.ifEmpty { "翻页条" }
        }
    }

    /** 组装输出焦点项；长段只标切块提示，不在本件切分。 */
    private fun toItem(el: Indexed, groupId: String?, mergedIds: List<String>): FocusItem = FocusItem(
        elementId = el.el.id,
        role = roleOf(el.el),
        readableText = readableText(el.el),
        groupId = groupId,
        originIndex = el.index,
        needsChunk = el.el.type == FocusElementType.BODY_PARAGRAPH &&
            el.el.semanticText.orEmpty().trim().length > LONG_PARAGRAPH_CHARS,
        mergedIds = mergedIds,
        noteKind = when (el.el.type) {
            FocusElementType.ANNOTATION -> NoteKind.ANNOTATION
            FocusElementType.FOOTNOTE -> NoteKind.FOOTNOTE
            else -> null
        },
    )

    /** 内部带下标包装：下标即原始插入序号，全等坐标稳定序与重复 id 首现判定都靠它。 */
    private data class Indexed(val el: FocusElement, val index: Int)
}

/**
 * 阅读页元素类型：八类，覆盖正文流、注、媒体与浮层。
 * CHAPTER_HEADING 标题 / BODY_PARAGRAPH 正文 / ANNOTATION 批注 / FOOTNOTE 脚注 /
 * IMAGE 图 / TABLE 表格 / FLOAT_ACTION_BAR 操作条 / PAGER_BAR 翻页条。
 */
enum class FocusElementType {
    CHAPTER_HEADING, BODY_PARAGRAPH, ANNOTATION, FOOTNOTE,
    IMAGE, TABLE, FLOAT_ACTION_BAR, PAGER_BAR,
}

/** 读屏语义角色：六类，对齐无障碍惯例（标题 / 段落 / 注 / 按钮 / 图 / 列表）。 */
enum class FocusRole { HEADING, PARAGRAPH, NOTE, BUTTON, IMAGE, LIST }

/** 注子类：批注与脚注朗读前缀与上层处置不同，单列保留。 */
enum class NoteKind { ANNOTATION, FOOTNOTE }

/** 跳过原因：装饰性 / 重复 id / 不可交互浮层；三类互斥，落跳过清单留痕。 */
enum class SkipReason { DECORATIVE, DUPLICATE_ID, NON_INTERACTIVE_FLOAT }

/** 排版方向：决定视觉主轴；默认横排。 */
enum class ReadingDirection { HORIZONTAL, VERTICAL }

/** 视觉坐标（不可变；x 向右增、y 向下增；单位由上游排版层定义）。 */
data class VisualPoint(val x: Int, val y: Int)

/**
 * 阅读页输入元素（不可变）。
 * @param id 唯一标识；重复 id 仅首现保留。@param type 决定默认角色与朗读前缀。
 * @param decorative 装饰性不进焦点树，无论是否可交互。@param interactive 可交互标记。
 * @param point 视觉坐标，顺序与归组唯一依据。@param semanticText 缺失按类型兜底。
 * @param headingLevel 标题层级 1=章 2=节；非标题取 0。@param parentId 嵌套注父 id。
 * @param childIds 表格单元格 id；本件只计数量。@param altText 图替代文本，优先于语义文本。
 */
data class FocusElement(
    val id: String,
    val type: FocusElementType,
    val decorative: Boolean = false,
    val interactive: Boolean = false,
    val point: VisualPoint,
    val semanticText: String? = null,
    val headingLevel: Int = 0,
    val parentId: String? = null,
    val childIds: List<String> = emptyList(),
    val altText: String? = null,
)

/**
 * 输出焦点项（不可变；已在最终朗读序中）。
 * @param elementId 对应输入 id；合并项为首项 id，子项见 [mergedIds]。@param role 语义角色。
 * @param readableText 兜底后朗读文本。@param groupId 归组锚点 id；无组为 null。
 * @param originIndex 原始插入序号（0 起），稳定序佐证。@param needsChunk 上层切块提示。
 * @param mergedIds 合并子按钮 id；单项为空表。@param noteKind 注子类；非注为 null。
 */
data class FocusItem(
    val elementId: String,
    val role: FocusRole,
    val readableText: String,
    val groupId: String?,
    val originIndex: Int,
    val needsChunk: Boolean,
    val mergedIds: List<String>,
    val noteKind: NoteKind?,
)

/**
 * 跳过项（不可变；被剔除但留痕，便于接线层核对焦点树完整性）。
 * @param reason 跳过类别；[detail] 为中文短句原因，可直接核对。
 */
data class SkippedItem(
    val elementId: String,
    val originIndex: Int,
    val reason: SkipReason,
    val detail: String,
)

/** 就近归组：锚点 + 组内注清单；组内朗读序为锚点先、注紧随。 */
data class FocusGroup(
    val groupId: String,
    val anchorId: String,
    val noteIds: List<String>,
)

/**
 * 焦点规划封闭结果：就绪 / 空输入 / 全跳过 三态互斥，禁 `null`。
 *
 * 视觉高亮、焦点寻迹手势、语音合成不在本件；由后置皮肤 / 接线层按结果角色取值。
 */
sealed class FocusOrder {

    /**
     * 就绪：正文流与后置浮层均已排序，跳过项与归组清单留痕。
     * @param mainFlow 正文流朗读序（锚点与同组注已穿插就位）。
     * @param floating 后置浮层朗读序（相邻小按钮已合并）。
     * @param skipped 跳过项清单（装饰 / 重复 id / 不可交互浮层）。
     * @param groups 就近归组清单；无注归组时为空表。
     */
    data class Ready(
        val mainFlow: List<FocusItem>,
        val floating: List<FocusItem>,
        val skipped: List<SkippedItem>,
        val groups: List<FocusGroup>,
    ) : FocusOrder()

    /** 空输入：元素序列为空；上层须先回传页面元素，本件不补默认焦点。 */
    data class EmptyInput(val reason: String) : FocusOrder()

    /** 全跳过：非装饰可读元素为零；焦点序为空但不崩，跳过清单留痕。 */
    data class AllDecorative(val skipped: List<SkippedItem>, val reason: String) : FocusOrder()
}
