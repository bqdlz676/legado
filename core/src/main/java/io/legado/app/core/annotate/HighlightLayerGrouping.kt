package io.legado.app.core.annotate

/**
 * 书签夹层归组（纯规则内核，零平台依赖，纯 JVM 可测）。
 *
 * 〔本件管什么〕「层」＝可以同时显隐的一批标记：同一章内跨页、跨段的批注 / 摘录 / 书签归入
 * 同一候选层；跨卷标记按卷首分界切层，卷与卷绝不并层。每层给出成员清单、覆盖章节区间、层色
 * 索引；重叠层按 [OverlapStrategy] 决定并入同层还是叠合保留；同位置多标记按类型优先级排先后：
 * 批注 > 摘录 > 书签。层数超出上限时按覆盖跨度降序保留，被裁层留合并记录，不静默丢条目。
 *
 * 〔与 W86 [BookmarkCluster] 的分工〕[BookmarkCluster]（W86）管「语义聚类」：按章节邻近 /
 * 时间邻近 / 名字相似三维度做并查集连通分量，出代表名、簇中心章序与时间；它回答「哪些书签是
 * 同一组话题」。本件只管「层归组与叠合排序」：不做名字相似匹配、不算簇中心、不读时间戳、不改写
 * 标记原始位置；层是显隐单位，不是话题簇。两件同属 core.annotate 包，互相不引用。
 *
 * 〔与 W74 [AnnotationThread] 的分工〕[AnnotationThread]（W74）管「回复线程结构」：一条批注
 * 之下谁挂谁、谁先谁后、连发折叠，产出父子树并区分作者。本件不挂父子线程、不区分作者、不做
 * 回复折叠；只按位置与类型把标记排进层、定同位置叠合先后。线程身份沿用 W74 产出。
 *
 * 〔口径冻结〕
 * - 卷 / 章 / 段 / 页序号均为 0 起始；任一为负即位置越界，落 [LayerOutcome.InsufficientData]。
 * - 同卷相邻章（章差 ≤ [CHAPTER_NEIGHBOR_GAP]）视为区间连续；章序空洞即同卷区间不连，保留
 *   原层并落 [LayerOutcome.Degraded]，不猜补缺失章。
 * - 类型码未登记（非 annotation / excerpt / bookmark）为类型未知，落数据不足分支，不猜类型。
 * - 空标记列表 / 层上限 ≤0 / 标识为空 / 标识重复均为显式封闭分支，禁 `null` 兜底、禁默认值降级。
 *
 * 〔边界交接〕编译与单测执行留 B 段；层显隐交互（点层开关、叠合点击穿透）属另单，本件只出
 * 归组结果与叠合次序，不持有任何视图状态。
 */
object HighlightLayerGrouping {

    /**
     * 默认层数上限：结果层数超出此值时按跨度降序保留前 [DEFAULT_MAX_LAYERS] 层。
     *
     * 依据：阅读页夹层预览一层一色，层数过多会退化成平铺；超限走裁留并留记录，而不是丢标记。
     * 阈值集中此处定义，调用方也可在入口显式传非正整数以外的上限。
     */
    const val DEFAULT_MAX_LAYERS: Int = 12

    /**
     * 层色索引调色板容量：层色索引按最终层序在 [0, COLOR_PALETTE_SIZE) 内循环分配。
     *
     * 依据：层色只作区分用，超出调色板长度即回绕；回绕不影响归组正确性，只影响相邻层色差。
     * 阈值集中此处定义，不在层内散落魔法数。
     */
    const val COLOR_PALETTE_SIZE: Int = 8

    /**
     * 区间连续允许的章差：相邻章序号差不超过此值即视为同一段连续区间。
     *
     * 依据：阅读场景下相邻两章常被同一事件连续标记；跨两章以上中间必有未标记章，区间断开。
     * 阈值与 W86 章节邻近距离同口径，集中此处定义。
     */
    const val CHAPTER_NEIGHBOR_GAP: Int = 1

    /**
     * 标记类型：同位置叠合时按 [rank] 从小到大排，rank 越小越靠上层。
     *
     * @property rank 叠合次序键：0 批注（最上层），1 摘录（中层），2 书签（最下层）
     * @property code 入口识别码；未登记的码在校验分支判类型未知
     */
    enum class MarkerType(val rank: Int, val code: String) {
        /** 批注：作者手写评论，同位置最上层，优先被点选。 */
        Annotation(0, "annotation"),

        /** 摘录：划线摘录正文，叠在批注之下、书签之上。 */
        Excerpt(1, "excerpt"),

        /** 书签：位置标记，同位置最下层，被批注 / 摘录盖住。 */
        Bookmark(2, "bookmark");

        companion object {
            /** 按入口识别码反查类型；未登记码返回 null，由入口落类型未知分支。 */
            fun fromCode(code: String): MarkerType? = values().firstOrNull { it.code == code }
        }
    }

    /**
     * 重叠层合并策略：两个候选层在同卷章节区间相邻 / 相交时，并入同层还是叠合保留。
     */
    enum class OverlapStrategy {
        /** 并入同层：相邻 / 相交层成员合入一层，合并过程记 [MergeRecord]。 */
        MergeOnOverlap,

        /** 叠合保留：相邻 / 相交层各自成层，同位置按类型优先级排先后，不合并。 */
        KeepStacked,
    }

    /**
     * 待归组标记（不可变纯数据；归组函数只读它，不就地改任何字段）。
     *
     * @param id 标记唯一标识；同位置叠合次序兜底键，参与重复标识校验
     * @param typeCode 类型识别码：annotation / excerpt / bookmark；未登记落数据不足分支
     * @param volumeIndex 0 起始卷序号；跨卷按卷首分界切层，负值为脏数据
     * @param chapterIndex 0 起始章序号；覆盖区间的左右端点由成员章序推导
     * @param paragraphIndex 0 起始段序号；同章跨段归入同一候选层
     * @param pageIndex 0 起始页序号；同章跨页归入同一候选层
     */
    data class HighlightMarker(
        val id: String,
        val typeCode: String,
        val volumeIndex: Int,
        val chapterIndex: Int,
        val paragraphIndex: Int,
        val pageIndex: Int,
    )

    /**
     * 合并 / 裁留记录：哪一批成员被并入哪一层，或哪一层因超上限被裁留。
     *
     * @property kind 记录类别：重叠并入 / 超限裁留
     * @property absorbed 被并入或被裁层的首条成员标识
     * @property target 承接层首条成员标识；裁留时无承接层，记占位符 [NO_TARGET]
     * @property absorbedMembers 被并入 / 被裁成员条数
     * @property reason 合并或裁留原因（可直接展示给上层回显）
     */
    data class MergeRecord(
        val kind: MergeKind,
        val absorbed: String,
        val target: String,
        val absorbedMembers: Int,
        val reason: String,
    )

    /** 记录类别：重叠并入走同层合并；超限裁留按跨度降序砍层。 */
    enum class MergeKind {
        /** 相邻 / 相交层并入同层。 */
        Overlap,

        /** 层数超限，按跨度降序裁留。 */
        CapTrim,
    }

    /** 裁留记录无承接层时的目标占位符；不参与类型反查，仅作文本回显。 */
    const val NO_TARGET: String = "—"

    /**
     * 归组结果层：成员、覆盖章节区间、层色索引齐备；成员不被改写、不被丢弃。
     *
     * @property members 层内原始标记，按章 → 段 → 页 → 类型优先级 → 标识升序排定，保证确定性
     * @property volumeIndex 层所属卷；跨卷层不可能存在，卷首分界已在归组时切开
     * @property chapterStart 覆盖章节区间左端（成员最小章序）
     * @property chapterEnd 覆盖章节区间右端（成员最大章序）
     * @property colorIndex 层色索引：最终层序序号对 [COLOR_PALETTE_SIZE] 取模
     */
    data class HighlightLayer(
        val members: List<HighlightMarker>,
        val volumeIndex: Int,
        val chapterStart: Int,
        val chapterEnd: Int,
        val colorIndex: Int,
    ) {
        /** 层内成员条数；供超限裁留与不重不漏核对使用。 */
        val memberCount: Int get() = members.size

        /** 覆盖章节跨度：右端减左端加一；单章层跨度为 1。 */
        val span: Int get() = chapterEnd - chapterStart + 1
    }

    /**
     * 归组封闭结果：已成层 / 部分归组 / 退化保留 / 数据不足 四态互斥，禁 `null`。
     */
    sealed interface LayerOutcome {

        /** 本结果持有的全部层；不足态为空表。 */
        val layers: List<HighlightLayer>

        /** 结果层数；不足态为 0。 */
        val count: Int get() = layers.size

        /**
         * 已成层：全部标记归组完成，区间连续，未超层数上限、无重叠合并记录。
         *
         * @property layers 归组完成的层清单，按卷 → 章序 → 首条标识排定
         * @property count 层数冗余字段，与 [layers] 条数一致，供上层一行取用
         */
        data class Grouped(
            override val layers: List<HighlightLayer>,
            override val count: Int,
        ) : LayerOutcome

        /**
         * 部分归组：发生过重叠并入或超限裁留；条目未丢弃，过程见 [merged]。
         *
         * @property layers 保留下来的层清单
         * @property merged 每次并入 / 裁留一条记录，按发生顺序排定
         * @property reason 合并与裁留次数的总体说明（可直接展示给上层回显）
         */
        data class PartiallyGrouped(
            override val layers: List<HighlightLayer>,
            val merged: List<MergeRecord>,
            val reason: String,
        ) : LayerOutcome

        /**
         * 退化保留：卷内章序出现空洞，层已建出但区间不连；原层与成员保留待上层核对，
         * 不猜补缺失章、不静默拆层。
         *
         * @property layers 保留的层清单（按连续章段切开）
         * @property reason 不连卷号与章序空洞说明（可直接展示给上层回显）
         */
        data class Degraded(
            override val layers: List<HighlightLayer>,
            val reason: String,
        ) : LayerOutcome

        /**
         * 数据不足：标记为空 / 位置越界 / 层上限 ≤0 / 类型未知 / 标识为空 / 标识重复；
         * 待数据补齐后可重试，不解释为「已归层」。
         */
        data class InsufficientData(
            val reason: String,
        ) : LayerOutcome {
            override val layers: List<HighlightLayer> get() = emptyList()
        }
    }

    /**
     * 归组入口：校验口径 → 按卷 + 章切候选层 → 区间不连核对 → 重叠合并 → 超限裁留 → 层色索引。
     *
     * 纯函数：不读时钟、不抛运行时异常、不就地改动入参列表；同一输入两次调用结果次序一致。
     *
     * @param markers 待归组标记列表；顺序任意，入口内按确定性键重排
     * @param maxLayers 层数上限；非正数落 [LayerOutcome.InsufficientData]
     * @param strategy 重叠层处置策略，默认并入同层
     */
    fun group(
        markers: List<HighlightMarker>,
        maxLayers: Int = DEFAULT_MAX_LAYERS,
        strategy: OverlapStrategy = OverlapStrategy.MergeOnOverlap,
    ): LayerOutcome {
        validate(markers, maxLayers)?.let { return it }

        val (candidates, brokenVolumes) = buildCandidates(markers)

        if (brokenVolumes.isNotEmpty()) {
            val filled = assignColors(candidates)
            return LayerOutcome.Degraded(
                layers = filled,
                reason = buildDegradedReason(brokenVolumes, candidates),
            )
        }

        var current = candidates
        val records = mutableListOf<MergeRecord>()
        if (strategy == OverlapStrategy.MergeOnOverlap) {
            current = mergeOverlapping(current, records)
        }

        val retained = trimToCap(current, maxLayers, records)
        val finalLayers = assignColors(retained)

        if (records.isNotEmpty()) {
            val trimCount = records.count { it.kind == MergeKind.CapTrim }
            val mergeCount = records.count { it.kind == MergeKind.Overlap }
            return LayerOutcome.PartiallyGrouped(
                layers = finalLayers,
                merged = records,
                reason = "重叠并入 $mergeCount 次、超限裁留 $trimCount 层，标记条目未丢弃",
            )
        }

        return LayerOutcome.Grouped(layers = finalLayers, count = finalLayers.size)
    }

    /**
     * 口径校验：空列表 / 上限非正 / 类型未知 / 标识为空 / 位置越界 / 标识重复，逐条给可展示原因。
     * 返回 null 表示通过校验。
     */
    private fun validate(
        markers: List<HighlightMarker>,
        maxLayers: Int,
    ): LayerOutcome.InsufficientData? {
        if (markers.isEmpty()) {
            return LayerOutcome.InsufficientData("标记列表为空，无对象可归层")
        }
        if (maxLayers <= 0) {
            return LayerOutcome.InsufficientData("层数上限 $maxLayers 非正数，无法约束结果层数")
        }
        markers.firstOrNull { MarkerType.fromCode(it.typeCode) == null }?.let {
            return LayerOutcome.InsufficientData(
                "标记「${it.id}」类型「${it.typeCode}」未知；已知码：annotation / excerpt / bookmark",
            )
        }
        markers.firstOrNull { it.id.isBlank() }?.let {
            return LayerOutcome.InsufficientData("标记标识为空，叠合次序无兜底键")
        }
        markers.firstOrNull { marker ->
            marker.volumeIndex < 0 || marker.chapterIndex < 0 ||
                marker.paragraphIndex < 0 || marker.pageIndex < 0
        }?.let {
            return LayerOutcome.InsufficientData(
                "标记「${it.id}」位置越界：卷 ${it.volumeIndex} / 章 ${it.chapterIndex} / " +
                    "段 ${it.paragraphIndex} / 页 ${it.pageIndex} 序号为负",
            )
        }
        val duplicate = markers.groupingBy { it.id }.eachCount()
            .entries.entries.firstOrNull { it.value > 1 }?.key
        if (duplicate != null) {
            return LayerOutcome.InsufficientData("标识「$duplicate」重复，同位置叠合无法确定先后次序")
        }
        return null
    }

    /**
     * 切候选层：按「卷 + 章」切，同章跨页、跨段标记合入同一候选层；跨卷按卷首分界切开，
     * 绝不并层。另检出章序出现空洞的卷号清单，交退化分支保留。
     */
    private fun buildCandidates(
        markers: List<HighlightMarker>,
    ): Pair<List<HighlightLayer>, List<Int>> {
        val brokenVolumes = markers.groupBy { it.volumeIndex }
            .filter { (_, members) -> hasChapterHole(members.map { it.chapterIndex }) }
            .keys
            .sorted()

        val layers = markers.groupBy { it.volumeIndex to it.chapterIndex }
            .values
            .map { members ->
                val sorted = orderMembers(members)
                HighlightLayer(
                    members = sorted,
                    volumeIndex = sorted.first().volumeIndex,
                    chapterStart = sorted.minOf { it.chapterIndex },
                    chapterEnd = sorted.maxOf { it.chapterIndex },
                    colorIndex = -1,
                )
            }
            .sortedWith(layerOrder)

        return layers to brokenVolumes
    }

    /**
     * 章序空洞判定：去重升序后相邻章差超过 [CHAPTER_NEIGHBOR_GAP] 即中间有未标记章，区间不连。
     */
    private fun hasChapterHole(chapters: List<Int>): Boolean {
        val sorted = chapters.distinct().sorted()
        return sorted.zipWithNext { a, b -> b - a }.any { it > CHAPTER_NEIGHBOR_GAP }
    }

    /**
     * 成员叠合排序：章 → 段 → 页 → 类型优先级 → 标识；同位置时批注在前、摘录居中、书签垫底。
     * 类型码已在校验阶段登记，按 [MarkerType.rank] 反查，查不到退回末位（防御兜底）。
     */
    private fun orderMembers(members: List<HighlightMarker>): List<HighlightMarker> =
        members.sortedWith(
            compareBy(
                { it.chapterIndex },
                { it.paragraphIndex },
                { it.pageIndex },
                { MarkerType.fromCode(it.typeCode)?.rank ?: Int.MAX_VALUE },
                { it.id },
            ),
        )

    /** 候选层定序键：卷号 → 章序左端 → 首条成员标识；保证两次归组层序一致。 */
    private val layerOrder: Comparator<HighlightLayer> = compareBy(
        { it.volumeIndex },
        { it.chapterStart },
        { it.members.first().id },
    )

    /**
     * 重叠并入：同卷章节区间相邻 / 相交的候选层反复合入一层，成员原样保留；每次并入记一条
     * [MergeKind.Overlap] 记录。跨卷层不并，区间不相邻的层不并。
     */
    private fun mergeOverlapping(
        candidates: List<HighlightLayer>,
        records: MutableList<MergeRecord>,
    ): List<HighlightLayer> {
        var current = candidates
        var changed = true
        while (changed) {
            changed = false
            outer@ for (i in current.indices) {
                for (j in i + 1 until current.size) {
                    val a = current[i]
                    val b = current[j]
                    if (a.volumeIndex != b.volumeIndex) continue
                    if (!rangesTouch(a, b)) continue
                    val mergedMembers = orderMembers(a.members + b.members)
                    val merged = HighlightLayer(
                        members = mergedMembers,
                        volumeIndex = a.volumeIndex,
                        chapterStart = minOf(a.chapterStart, b.chapterStart),
                        chapterEnd = maxOf(a.chapterEnd, b.chapterEnd),
                        colorIndex = -1,
                    )
                    records += MergeRecord(
                        kind = MergeKind.Overlap,
                        absorbed = b.members.first().id,
                        target = a.members.first().id,
                        absorbedMembers = b.memberCount,
                        reason = "卷 ${a.volumeIndex} 章节区间相邻 / 相交，两层并入同层",
                    )
                    current = current.filter { it !== a && it !== b } + merged
                    changed = true
                    break@outer
                }
            }
        }
        return current.sortedWith(layerOrder)
    }

    /** 两层层章节区间是否相邻 / 相交：同卷前提下左端 ≤ 对方右端加阈值且反向成立。 */
    private fun rangesTouch(a: HighlightLayer, b: HighlightLayer): Boolean =
        a.chapterStart <= b.chapterEnd + CHAPTER_NEIGHBOR_GAP &&
            b.chapterStart <= a.chapterEnd + CHAPTER_NEIGHBOR_GAP

    /**
     * 超限裁留：层数超过上限时，按跨度降序、成员条数降序、首条标识升序保留前 [maxLayers] 层；
     * 被裁层逐条记 [MergeKind.CapTrim] 记录，成员标识留在记录里供上层回溯，不静默丢弃。
     */
    private fun trimToCap(
        layers: List<HighlightLayer>,
        maxLayers: Int,
        records: MutableList<MergeRecord>,
    ): List<HighlightLayer> {
        if (layers.size <= maxLayers) return layers
        val retentionOrder = compareByDescending<HighlightLayer> { it.span }
            .thenByDescending { it.memberCount }
            .thenBy { it.members.first().id }
        val sorted = layers.sortedWith(retentionOrder)
        val kept = sorted.take(maxLayers)
        val dropped = sorted.drop(maxLayers)
        dropped.forEach { layer ->
            records += MergeRecord(
                kind = MergeKind.CapTrim,
                absorbed = layer.members.first().id,
                target = NO_TARGET,
                absorbedMembers = layer.memberCount,
                reason = "层数超出上限 $maxLayers，按跨度降序裁留本层",
            )
        }
        return kept.sortedWith(layerOrder)
    }

    /** 层色索引：按最终层序序号对调色板容量取模；同层内不另分派。 */
    private fun assignColors(layers: List<HighlightLayer>): List<HighlightLayer> =
        layers.mapIndexed { index, layer ->
            layer.copy(colorIndex = index % COLOR_PALETTE_SIZE)
        }

    /** 退化原因：逐条列出不连卷号与该卷章序去重清单，便于上层回显核对。 */
    private fun buildDegradedReason(
        brokenVolumes: List<Int>,
        layers: List<HighlightLayer>,
    ): String {
        val details = brokenVolumes.joinToString("；") { volume ->
            val chapters = layers.filter { it.volumeIndex == volume }
                .flatMap { it.members }
                .map { it.chapterIndex }
                .distinct()
                .sorted()
            "卷 $volume 章序 $chapters 区间不连"
        }
        return "存在 ${brokenVolumes.size} 个区间不连的卷：$details；原层保留，未猜补缺失章"
    }
}
