package io.legado.app.core.tocindex.jump

/**
 * 定位封闭结果：命中落点 / 空目录 两态互斥，禁 `null`。
 */
sealed interface JumpResult {

    /** 命中落点：[target] 为定位条目，[report] 为本次处置统计留痕。 */
    data class Located(
        val target: JumpTarget,
        val report: JumpReport,
    ) : JumpResult

    /** 空目录态：entries 为空表；不猜默认章、不静默兜底，上层必须显式走空态分支。 */
    data class EmptyCatalog(val reason: String) : JumpResult
}

/**
 * 章节跳转定位纯规则内核（纯 JVM，零平台依赖）。
 *
 * 为什么归 core/tocindex/jump：给定目录快照与请求落点后，「极值校验、越界夹紧、章节号
 * 最近邻回退」是纯规则计算，可在纯 JVM 下单测；本件不持有视图状态、不读时钟、不读全局
 * 状态，不 import `android.*` / `androidx.*` / `java.io.*` / `java.time.*` /
 * `kotlinx.coroutines.*`。手势捕获、面板回显归接线层，本件只出命中条目与回退口径。
 *
 * 〔口径冻结〕
 * - 空目录直接落空态：不造首章 / 末章兜底，上层显式走空态分支。
 * - 锚点下标：[0, size) 内精确命中；越界夹紧到首 / 末端点，距离记端点偏移量。
 * - 章节号：相等首现精确命中；无相等按策略最近邻或端点夹紧，距离记号差绝对值。
 * - 并列最近邻取先现，保证同输入两次调用命中同一条目；非法输入落封闭 sealed 分支。
 */
object JumpLocator {

    /**
     * 按锚点下标定位：极值校验 → 精确命中 / 端点夹紧。
     *
     * @param anchor 请求锚点下标（可越界）
     * @param entries 目录条目快照，顺序即目录顺序
     * @param nowMs 定位时刻（毫秒，入参化；本层禁读系统钟）
     * @param policy 回退口径策略；缺省走 [JumpPolicy.defaultPolicy]
     */
    fun locateByAnchor(
        anchor: Int,
        entries: List<JumpEntry>,
        nowMs: Long,
        policy: JumpPolicy = JumpPolicy.defaultPolicy(),
    ): JumpResult {
        if (entries.isEmpty()) {
            return JumpResult.EmptyCatalog("目录为空：无章节可跳转落点")
        }

        val size = entries.size
        val target: JumpTarget
        val traces = mutableListOf<JumpTrace>()
        var clampCount = 0

        if (anchor in 0 until size) {
            val entry = entries[anchor]
            target = JumpTarget(
                anchorIndex = entry.anchorIndex,
                chapterNo = entry.chapterNo,
                title = entry.title,
                source = JumpSource.DIRECT,
                fallbackDistance = 0,
            )
        } else if (policy.anchorFallback == FallbackMode.CLAMP_EDGE || anchor < 0) {
            // 夹紧端点：负下标落首条，超尾落末条；偏移量记为回退距离。
            val entry = if (anchor < 0) entries.first() else entries.last()
            val distance = if (anchor < 0) -anchor else anchor - (size - 1)
            clampCount += 1
            traces += JumpTrace("下标越界夹紧端点", "请求 $anchor → 端点 ${entry.anchorIndex}，偏移 $distance")
            target = JumpTarget(
                anchorIndex = entry.anchorIndex,
                chapterNo = entry.chapterNo,
                title = entry.title,
                source = JumpSource.FALLBACK_CLAMP,
                fallbackDistance = distance,
            )
        } else {
            // 非夹紧口径下超尾同样落末条，保证任何策略都有封闭落点。
            val entry = entries.last()
            clampCount += 1
            traces += JumpTrace("下标越界落末条", "请求 $anchor → 末条 ${entry.anchorIndex}")
            target = JumpTarget(
                anchorIndex = entry.anchorIndex,
                chapterNo = entry.chapterNo,
                title = entry.title,
                source = JumpSource.FALLBACK_CLAMP,
                fallbackDistance = anchor - (size - 1),
            )
        }

        val report = JumpReport(
            directHits = if (target.source == JumpSource.DIRECT) 1 else 0,
            fallbackClampCount = clampCount,
            fallbackNearestCount = 0,
            emptyCatalogHits = 0,
            fallbackDistanceSum = target.fallbackDistance,
            traces = traces,
            generatedAtMs = nowMs,
        )
        return JumpResult.Located(target, report)
    }

    /**
     * 按章节号定位：相等首现精确命中；无相等按策略最近邻 / 端点夹紧回退。
     *
     * @param chapterNo 请求章节号（可越界、可不连续）
     * @param entries 目录条目快照，顺序即目录顺序
     * @param nowMs 定位时刻（毫秒，入参化；本层禁读系统钟）
     * @param policy 回退口径策略；缺省走 [JumpPolicy.defaultPolicy]
     */
    fun locateByChapterNo(
        chapterNo: Int,
        entries: List<JumpEntry>,
        nowMs: Long,
        policy: JumpPolicy = JumpPolicy.defaultPolicy(),
    ): JumpResult {
        if (entries.isEmpty()) {
            return JumpResult.EmptyCatalog("目录为空：无章节可跳转落点")
        }

        // 精确命中：相等首现；目录内章节号重复时先现者胜出，口径确定。
        val directIndex = entries.indexOfFirst { it.chapterNo == chapterNo }
        if (directIndex >= 0) {
            val entry = entries[directIndex]
            val report = JumpReport(
                directHits = 1,
                fallbackClampCount = 0,
                fallbackNearestCount = 0,
                emptyCatalogHits = 0,
                fallbackDistanceSum = 0,
                traces = emptyList(),
                generatedAtMs = nowMs,
            )
            return JumpResult.Located(
                JumpTarget(
                    anchorIndex = entry.anchorIndex,
                    chapterNo = entry.chapterNo,
                    title = entry.title,
                    source = JumpSource.DIRECT,
                    fallbackDistance = 0,
                ),
                report,
            )
        }

        val traces = mutableListOf<JumpTrace>()
        var nearestCount = 0
        var clampCount = 0

        val minNo = entries.minOf { it.chapterNo }
        val maxNo = entries.maxOf { it.chapterNo }
        val entry: JumpEntry
        val source: JumpSource
        val distance: Int

        if (policy.chapterNoFallback == FallbackMode.CLAMP_EDGE && (chapterNo < minNo || chapterNo > maxNo)) {
            // 端点夹紧：小于最小落首条，大于最大落末条；号差记为回退距离。
            entry = if (chapterNo < minNo) entries.first() else entries.last()
            source = JumpSource.FALLBACK_CLAMP
            distance = Math.abs(chapterNo - entry.chapterNo)
            clampCount += 1
            traces += JumpTrace("章节号越界夹紧端点", "请求 $chapterNo → 端点 ${entry.chapterNo}，号差 $distance")
        } else {
            // 最近邻：差值绝对值最小；并列取先现（线性扫描先遇先留），确定性可复核。
            var bestIndex = 0
            var bestDiff = Math.abs(entries.first().chapterNo - chapterNo)
            entries.forEachIndexed { index, candidate ->
                val diff = Math.abs(candidate.chapterNo - chapterNo)
                if (diff < bestDiff) {
                    bestDiff = diff
                    bestIndex = index
                }
            }
            entry = entries[bestIndex]
            source = JumpSource.FALLBACK_NEAREST
            distance = bestDiff
            nearestCount += 1
            traces += JumpTrace("章节号最近邻回退", "请求 $chapterNo → 最近 ${entry.chapterNo}，号差 $distance")
        }

        val target = JumpTarget(
            anchorIndex = entry.anchorIndex,
            chapterNo = entry.chapterNo,
            title = entry.title,
            source = source,
            fallbackDistance = distance,
        )
        val report = JumpReport(
            directHits = 0,
            fallbackClampCount = clampCount,
            fallbackNearestCount = nearestCount,
            emptyCatalogHits = 0,
            fallbackDistanceSum = distance,
            traces = traces,
            generatedAtMs = nowMs,
        )
        return JumpResult.Located(target, report)
    }
}
