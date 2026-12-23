package io.legado.app.core.tocindex.flat

/**
 * 展平封闭结果：成功成行 / 空目录 / 条目 id 缺失或重复 三态互斥，禁 `null`。
 */
sealed interface FlatResult {

    /**
     * 展平成功：[rows] 为按前序排列的可见行序列；[totalCount] 为全量条目总数（含被折叠隐藏者），
     * 供上层核对「可见行数 + 被折叠子孙数 = 总条目数」。
     */
    data class Flattened(
        val rows: List<FlatRow>,
        val totalCount: Int,
        val report: FlatReport,
    ) : FlatResult

    /** 空目录态：volumes 为空表；不猜默认树、不静默兜底，上层必须显式走空态分支。 */
    data class EmptyCatalog(val reason: String) : FlatResult

    /** id 非法态：条目 id 空白或目录内重复；无合法 id 无法参与展开集合与点击回传，禁止入列。 */
    data class InvalidEntry(
        val offset: Int,
        val reason: String,
    ) : FlatResult
}

/**
 * 两级结构线性索引展平纯规则内核（纯 JVM，零平台依赖）。
 *
 * 为什么归 core/tocindex/flat：给定卷-章快照与已展开 id 集合后，前序展平、稳定锚点预算、
 * 折叠区间保留是纯拓扑规则，可在纯 JVM 下单测；本件不持有视图状态、不读时钟、不读全局
 * 状态，不 import `android.*` / `androidx.*` / `java.io.*` / `java.time.*` /
 * `kotlinx.coroutines.*`。树抓取、面板渲染归接线层，本件只出一维行数据。
 *
 * 〔口径冻结〕
 * - 锚点下标按全量条目（含被折叠隐藏者）前序预算；折叠态可见行重排也不回写锚点，回源不漂移。
 * - 折叠区间半开 [start, end)：未展开卷隐藏章在全量锚点中的起止，end 取末章锚点 +1。
 * - 未展开卷的整组章不进可见行，隐藏计数记在卷行上；展开态计数为 0、区间为 null。
 * - 空标题按类别占位补位，不丢行；同输入两次调用逐行一致，非法输入落封闭 sealed 分支。
 */
object IndexFlattener {

    /**
     * 展平入口：id 校验 → 全量锚点预算 → 按展开态展平 → 折叠区间与末章标记一次成型。
     *
     * @param volumes 卷分组列表，顺序即原目录顺序；空表落空目录态
     * @param expandedIds 已展开卷 id 集合；集合内的卷展示其章，其余卷整组章隐藏
     * @param nowMs 展平时刻（毫秒，入参化；本层禁读系统钟）
     * @param policy 展平口径策略；缺省走 [FlatPolicy.defaultPolicy]
     */
    fun flatten(
        volumes: List<FlatVolume>,
        expandedIds: Set<String>,
        nowMs: Long,
        policy: FlatPolicy = FlatPolicy.defaultPolicy(),
    ): FlatResult {
        if (volumes.isEmpty()) {
            return FlatResult.EmptyCatalog("目录为空：无卷 / 章条目可展平")
        }

        // id 校验前置：空白 / 重复 id 会让展开集合与点击回传命中歧义；命中首个非法即返回，顺序固定保确定性。
        val seenIds = mutableSetOf<String>()
        volumes.forEachIndexed { vIndex, volume ->
            if (volume.volumeId.isBlank()) {
                return FlatResult.InvalidEntry(
                    offset = vIndex,
                    reason = "第 $vIndex 个卷 id 为空白串，无法作为展开 / 点击回传键",
                )
            }
            if (!seenIds.add(volume.volumeId)) {
                return FlatResult.InvalidEntry(
                    offset = vIndex,
                    reason = "卷 id「${volume.volumeId}」在目录内重复，按 id 引用会命中歧义",
                )
            }
            volume.chapters.forEach { chapter ->
                if (chapter.chapterId.isBlank()) {
                    return FlatResult.InvalidEntry(
                        offset = vIndex,
                        reason = "卷「${volume.volumeId}」下章 id 为空白串，无法作为回传键",
                    )
                }
                if (!seenIds.add(chapter.chapterId)) {
                    return FlatResult.InvalidEntry(
                        offset = vIndex,
                        reason = "章 id「${chapter.chapterId}」在目录内重复，按 id 引用会命中歧义",
                    )
                }
            }
        }

        // 锚点预算：全量前序编号，卷与其章依次占号；折叠隐藏章的锚点保留，不被可见行挤占。
        val volumeAnchors = mutableListOf<Int>()
        val chapterAnchors = mutableListOf<List<Int>>()
        var cursor = 0
        volumes.forEach { volume ->
            volumeAnchors += cursor
            cursor += 1
            val anchors = volume.chapters.map {
                val anchor = cursor
                cursor += 1
                anchor
            }
            chapterAnchors += anchors
        }
        val totalCount = cursor

        val traces = mutableListOf<FlatTrace>()
        var hiddenDescendants = 0
        var foldedRangeCount = 0
        var blankTitleCount = 0
        var blankVolumeNo = 0
        var blankChapterNo = 0

        val rows = mutableListOf<FlatRow>()
        val lastVolumeIndex = volumes.lastIndex

        volumes.forEachIndexed { vIndex, volume ->
            val hasChildren = volume.chapters.isNotEmpty()
            val expanded = hasChildren && volume.volumeId in expandedIds
            val volumeAnchorValue = volumeAnchors[vIndex]

            blankVolumeNo += 1
            val volumeTitle = placeholderTitle(
                volume.title,
                policy.blankVolumePrefix,
                "卷",
                blankVolumeNo,
            ) { blankTitleCount += 1 }

            val chapterAnchorList = chapterAnchors[vIndex]
            val foldedRange: IntRange? = if (expanded || !hasChildren) {
                null
            } else {
                // 半开区间：首章锚点起，末章锚点 +1 止；无章卷不记区间。
                hiddenDescendants += volume.chapters.size
                foldedRangeCount += 1
                traces += FlatTrace(
                    "卷折叠保留区间",
                    "隐藏 ${volume.chapters.size} 章，锚点区间 [${chapterAnchorList.first()}, ${chapterAnchorList.last() + 1})",
                )
                chapterAnchorList.first()..chapterAnchorList.last() + 1
            }

            rows += FlatRow(
                anchorIndex = volumeAnchorValue,
                entryId = volume.volumeId,
                title = volumeTitle,
                level = FlatPolicy.LEVEL_VOLUME,
                indent = 0,
                ordinalInParent = vIndex + 1,
                canExpand = hasChildren,
                expanded = expanded,
                foldedChildCount = if (expanded) 0 else volume.chapters.size,
                foldedRange = foldedRange,
                isLastSibling = vIndex == lastVolumeIndex,
                isLastChapter = false,
            )

            if (expanded) {
                volume.chapters.forEachIndexed { cIndex, chapter ->
                    blankChapterNo += 1
                    val chapterTitle = placeholderTitle(
                        chapter.title,
                        policy.blankChapterPrefix,
                        "章",
                        blankChapterNo,
                    ) { blankTitleCount += 1 }
                    rows += FlatRow(
                        anchorIndex = chapterAnchorList[cIndex],
                        entryId = chapter.chapterId,
                        title = chapterTitle,
                        level = FlatPolicy.LEVEL_CHAPTER,
                        indent = FlatPolicy.INDENT_STEP,
                        ordinalInParent = cIndex + 1,
                        canExpand = false,
                        expanded = false,
                        foldedChildCount = 0,
                        foldedRange = null,
                        isLastSibling = cIndex == volume.chapters.lastIndex,
                        isLastChapter = false,
                    )
                }
            }
        }

        // 末章标记：可见行序列末条置真；其余行保持 false。
        val lastRowIndex = rows.lastIndex
        val marked = rows.mapIndexed { index, row ->
            if (index == lastRowIndex) row.copy(isLastChapter = true) else row
        }

        val report = FlatReport(
            visibleRowCount = marked.size,
            hiddenDescendantCount = hiddenDescendants,
            foldedRangeCount = foldedRangeCount,
            blankTitleCount = blankTitleCount,
            traces = traces,
            generatedAtMs = nowMs,
        )
        return FlatResult.Flattened(rows = marked, totalCount = totalCount, report = report)
    }

    /** 空标题补位：trim 后为空才占位并计数；非空原样返回，不占占位序号。 */
    private fun placeholderTitle(
        raw: String,
        prefix: String,
        suffix: String,
        counter: Int,
        onBlank: () -> Unit,
    ): String {
        val trimmed = raw.trim()
        return if (trimmed.isEmpty()) {
            onBlank()
            "$prefix$counter$suffix"
        } else {
            trimmed
        }
    }
}
