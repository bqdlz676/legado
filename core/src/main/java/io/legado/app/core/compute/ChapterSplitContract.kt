package io.legado.app.core.compute

import kotlin.math.ceil

/**
 * 章节切分与归并决策契约（纯规则内核，零平台依赖）。
 *
 * 为什么归 core：目录残章合并、超长章按段切分、卷标题骨架保留，都是零平台依赖的
 * 目录拓扑规则，可在纯 JVM 下单测；本件不持有 `Paint`、不读时钟、不读全局状态，
 * 不 import `android.*` 与 `io.legado.app.ui.*`（纯度闸
 * `data_scripts/check-core-purity.py` 机械判红）。正文解析、目录抓取、标题补全归
 * 接线层，本件只对已经摘出来的目录条目出「保留 / 并入 / 切分 / 无法处置」决策。
 *
 * 〔口径冻结〕
 * - 章节序号 0 起始，与目录顺序一致；并入目标章用目录下标指明，不只给方向。
 * - 正文长度按字符计（不含标题）；段落边界为章内段首字符下标，0 起始、升序去重。
 * - 切点只允许落在段落边界上，禁止句中断切；理想等分点回退到最近边界时，必须在
 *   [SplitProbe] 里留下试切点、落点与回退理由。
 * - 任何残缺 / 非法输入（空目录、负长度、负层级、超长但无段落边界）一律落封闭
 *   [ChapterDecision.Unresolvable] 分支；禁 `null` 兜底、禁静默丢章、禁猜默认位置。
 */
object ChapterSplitContract {

    /**
     * 超短章正文下限（字符，含本阈值为正常章）。
     *
     * 依据：一行正文约 20~30 字；短于 30 字的章节多为目录解析碎片（断章、插话残留、
     * 标题被误识别成章），独立成章会污染目录与续读定位。阈值取阅读场景可辨识
     * 「完整小节」的最低字数；阈值集中此处定义，不在分支里散落魔法数。
     */
    const val MIN_CHAPTER_BODY_LENGTH: Int = 30

    /**
     * 超长章正文上限（字符，超过本阈值即候选切分）。
     *
     * 依据：单章过长会放大分页定位误差与跨章跳转成本；阈值取一次连续阅读舒适章长的
     * 字符上限。字号 / 行距下的实际页数换算归接线层，本件只按字符数给决策。
     */
    const val MAX_CHAPTER_BODY_LENGTH: Int = 5000

    /**
     * 结构标题层级下界：`level ≥` 此值即视为卷 / 部 / 篇标题章。
     *
     * 依据：目录层级 0 起为正文卷内章；≥1 为上层骨架标题，并入正文会丢失全书结构，
     * 故标题章永不参与合并与切分，一律保留。
     */
    const val HEADING_LEVEL_MIN: Int = 1

    /** 无可用段落边界时的落点占位（仅回源核对，不参与计算；同 ProgressNormalizeContract 口径）。 */
    private const val NO_BOUNDARY: Int = Int.MIN_VALUE

    /**
     * 目录条目（不可变纯数据；判定函数只读它，不就地改任何字段）。
     *
     * @param title 章节标题原文；`trim` 后为空串视为空标题残章。
     * @param bodyLength 正文字符长度（不含标题）；负数属数据非法。
     * @param level 目录层级；0 = 正文卷内章，≥[HEADING_LEVEL_MIN] = 卷 / 部 / 篇结构标题；负数属非法。
     * @param paragraphOffsets 章内段落边界偏移（0 起始段首字符下标，升序）；切分切点只允许落在这些边界上。
     */
    data class ChapterEntry(
        val title: String,
        val bodyLength: Int,
        val level: Int,
        val paragraphOffsets: List<Int>,
    )

    /** 合并方向：并入前一章 / 并入后一章。 */
    enum class MergeSide {
        /** 并入目录中排在前面的相邻章（叙事顺承优先）。 */
        Predecessor,

        /** 并入目录中排在后面的相邻章。 */
        Successor,
    }

    /** 切点回退方式：记录理想等分点最终以什么口径落到段落边界。 */
    enum class FallbackMode {
        /** 理想切点本身即段落边界，直接命中，无回退。 */
        OnBoundary,

        /** 后向无更近边界，回退到前一段落边界。 */
        NearestBefore,

        /** 前向无更近边界，推进到后一段落边界。 */
        NearestAfter,

        /** 章内无可用段落边界，切点无处可落（此时整章决策回退为 Unresolvable）。 */
        NoBoundary,
    }

    /**
     * 单个试切点的落点记录：理想等分位置 → 实际段落边界落点 + 回退依据。
     *
     * @param requestedOffset 理想等分切点（等长分段算出来的位置，可能落在句中）。
     * @param resolvedOffset 实际落点（段落边界下标）；无边界可落时为 [NO_BOUNDARY] 占位。
     * @param fallback 回退方式；[FallbackMode.OnBoundary] 表示直接命中。
     * @param fallbackReason 回退理由（中文短句，含距离比较或边界缺失说明，可直接展示核对）。
     */
    data class SplitProbe(
        val requestedOffset: Int,
        val resolvedOffset: Int,
        val fallback: FallbackMode,
        val fallbackReason: String,
    )

    /**
     * 章节决策封闭结果：保留 / 并入相邻章 / 按段切分 / 无法处置 四态互斥，禁 `null`。
     */
    sealed interface ChapterDecision {

        /**
         * 保留为独立章：长度合规、骨架标题，或两侧无合规并入对象。
         *
         * @param reason 保留依据（中文短句，含判定口径）。
         */
        data class Keep(val reason: String) : ChapterDecision

        /**
         * 并入相邻章：残章 / 空标题章被目标章吸收，目录不再单列。
         *
         * @param side 并入方向（前一章 / 后一章）。
         * @param targetIndex 目标章目录下标（0 起始）。
         * @param reason 合并依据（中文短句，含残章类型与长度）。
         */
        data class MergeInto(
            val side: MergeSide,
            val targetIndex: Int,
            val reason: String,
        ) : ChapterDecision

        /**
         * 按段落边界切分：超长章拆成若干段，切点全部落在段落边界上。
         *
         * @param offsets 切分落点下标（章内、升序去重、均为段落边界）；不含章首 0 与章尾长度。
         * @param probes 每个理想试切点的落点与回退记录，与 [offsets] 一一对应到同一轮计算。
         * @param reason 切分依据（中文短句，含原章长度与分段数）。
         */
        data class SplitAt(
            val offsets: List<Int>,
            val probes: List<SplitProbe>,
            val reason: String,
        ) : ChapterDecision

        /**
         * 无法处置：输入残缺 / 非法，或规则下找不到安全落点；上层必须走提示 / 人工分段
         * 分支，不得把本态解释为「已保留 / 已合并 / 已切分」。
         */
        data class Unresolvable(val reason: String) : ChapterDecision
    }

    /**
     * 对整份目录出逐章决策。
     *
     * 校验顺序：空目录闸 → 逐章数据合法性 → 骨架标题 → 超长切分 → 残章合并 → 正常保留。
     * 合并目标按「最近的非残章合规相邻章」选取，避免两个残章互相并入成环。
     * 本函数纯：不读时钟、不抛运行时异常、不就地改动入参列表。
     */
    fun decide(entries: List<ChapterEntry>): List<ChapterDecision> {
        if (entries.isEmpty()) {
            return listOf(ChapterDecision.Unresolvable("目录为空，无可决策章节"))
        }
        return entries.mapIndexed { index, entry -> decideOne(index, entry, entries) }
    }

    /** 逐章决策入口；先过数据合法性闸，再按骨架 / 超长 / 残章 / 正常分流。 */
    private fun decideOne(
        index: Int,
        entry: ChapterEntry,
        entries: List<ChapterEntry>,
    ): ChapterDecision {
        if (entry.bodyLength < 0) {
            return ChapterDecision.Unresolvable(
                "第 $index 章正文长度为负（${entry.bodyLength}），章节数据非法，无法出合并 / 切分决策",
            )
        }
        if (entry.level < 0) {
            return ChapterDecision.Unresolvable(
                "第 $index 章层级为负（${entry.level}），目录层级数据非法，无法出合并 / 切分决策",
            )
        }

        // 卷 / 部 / 篇骨架标题：永不合并、永不切分。
        if (entry.level >= HEADING_LEVEL_MIN) {
            return ChapterDecision.Keep(
                "层级 ${entry.level} 为卷 / 部 / 篇结构标题，保留骨架章，不参与合并与切分",
            )
        }

        // 超长章：先尝试按段落边界切；章内无边界可落则回退 Unresolvable，禁止句中断切。
        if (entry.bodyLength > MAX_CHAPTER_BODY_LENGTH) {
            return planSplit(index, entry)
        }

        val tooShort = entry.bodyLength < MIN_CHAPTER_BODY_LENGTH
        val blankTitle = entry.title.isBlank()

        // 空标题但正文非残章：保留待上层补标题，不并入相邻章（避免把有正文的章吞掉）。
        if (blankTitle && !tooShort) {
            return ChapterDecision.Keep(
                "标题为空但正文长度 ${entry.bodyLength} 未达超短阈值，保留为独立章待上层补标题，不并入相邻章",
            )
        }

        // 超短章 / 空标题残章：候选并入相邻章。
        if (tooShort || blankTitle) {
            return planMerge(index, entry, entries)
        }

        return ChapterDecision.Keep(
            "正文长度 ${entry.bodyLength} 落在 [$MIN_CHAPTER_BODY_LENGTH, $MAX_CHAPTER_BODY_LENGTH] 区间，保留为独立章",
        )
    }

    /**
     * 残章合并选址：优先并入前一章（叙事顺承）；前邻不可并入（卷标题 / 缺席 / 残章链）
     * 时并入后一章；两侧都无合规并入对象则保留，并把不可并入的原因写进理由。
     */
    private fun planMerge(
        index: Int,
        entry: ChapterEntry,
        entries: List<ChapterEntry>,
    ): ChapterDecision {
        val leftAnchor = nearestAnchor(entries, index, direction = -1)
        val rightAnchor = nearestAnchor(entries, index, direction = 1)

        val blankNote = if (entry.title.isBlank()) "空标题残章" else "超短章（${entry.bodyLength} 字）"

        when {
            leftAnchor != null -> return ChapterDecision.MergeInto(
                side = MergeSide.Predecessor,
                targetIndex = leftAnchor,
                reason = "$blankNote 并入前一章（目录下标 $leftAnchor）；前邻为合规非骨架章",
            )
            rightAnchor != null -> return ChapterDecision.MergeInto(
                side = MergeSide.Successor,
                targetIndex = rightAnchor,
                reason = "$blankNote 并入后一章（目录下标 $rightAnchor）；前邻缺席或为骨架标题，后邻为合规非骨架章",
            )
            else -> return ChapterDecision.Keep(
                "$blankNote 两侧均无合规并入对象（卷标题 / 缺席 / 全书残章链），保留为独立章待上层人工合并",
            )
        }
    }

    /**
     * 沿给定方向找最近的「可作为并入锚点」的章：层级 < [HEADING_LEVEL_MIN] 的非残章
     * （正常长度章、超长章）；骨架标题挡住该方向（跨卷并入会打乱结构），残章本身不能
     * 当锚点，避免并入成环。找不到返回 null（调用方按无锚点保留处理，不猜默认目标）。
     */
    private fun nearestAnchor(
        entries: List<ChapterEntry>,
        fromIndex: Int,
        direction: Int,
    ): Int? {
        var cursor = fromIndex + direction
        while (cursor in entries.indices) {
            val candidate = entries[cursor]
            if (candidate.level >= HEADING_LEVEL_MIN) {
                return null
            }
            val candidateSolid = candidate.bodyLength >= 0 &&
                candidate.bodyLength >= MIN_CHAPTER_BODY_LENGTH
            if (candidateSolid) {
                return cursor
            }
            cursor += direction
        }
        return null
    }

    /**
     * 超长章切分规划：按上限等长估算分段数，理想切点取等分位置，逐个吸附到最近段落边界；
     * 章内无内部段落边界时回退 [ChapterDecision.Unresolvable]，不在句中硬切。
     */
    private fun planSplit(index: Int, entry: ChapterEntry): ChapterDecision {
        val length = entry.bodyLength
        val internalBoundaries = entry.paragraphOffsets
            .filter { it in 1 until length }
            .distinct()
            .sorted()

        if (internalBoundaries.isEmpty()) {
            return ChapterDecision.Unresolvable(
                "第 $index 章超长（$length 字）但章内无段落边界，切点落句中违反切分口径，保留整章待上层补段落",
            )
        }

        val segmentCount = ceil(length.toDouble() / MAX_CHAPTER_BODY_LENGTH)
            .toInt()
            .coerceAtLeast(2)
        val segmentLength = length.toDouble() / segmentCount

        val probes = (1 until segmentCount).map { k ->
            val requested = (k * segmentLength).toInt().coerceIn(1, length - 1)
            snapProbe(requested, internalBoundaries)
        }

        if (probes.any { it.fallback == FallbackMode.NoBoundary }) {
            return ChapterDecision.Unresolvable(
                "第 $index 章超长（$length 字），部分试切点无段落边界可落，禁止句中断切，保留整章待上层补段落",
            )
        }

        // 两个理想点回退到同一边界时去重保序；probes 仍保留各自试切点记录供回源核对。
        val offsets = probes.map { it.resolvedOffset }.distinct()
        val dedupNote = if (offsets.size < probes.size) "；相邻理想点回退到同一边界，已去重" else ""
        return ChapterDecision.SplitAt(
            offsets = offsets,
            probes = probes,
            reason = "超长章 $length 字，切为 $segmentCount 段；切点均落在段落边界$dedupNote",
        )
    }

    /**
     * 把理想切点吸附到最近段落边界：命中即直取；否则比较前后边界距离，平局取前一段
     * 边界；只在一侧有边界时取该侧；边界列表为空时记 [FallbackMode.NoBoundary]。
     */
    private fun snapProbe(requested: Int, boundaries: List<Int>): SplitProbe {
        if (requested in boundaries) {
            return SplitProbe(
                requestedOffset = requested,
                resolvedOffset = requested,
                fallback = FallbackMode.OnBoundary,
                fallbackReason = "理想切点本身即段落边界，直接命中",
            )
        }

        val before = boundaries.lastOrNull { it < requested }
        val after = boundaries.firstOrNull { it > requested }

        return when {
            before == null && after == null -> SplitProbe(
                requestedOffset = requested,
                resolvedOffset = NO_BOUNDARY,
                fallback = FallbackMode.NoBoundary,
                fallbackReason = "章内段落边界缺失，切点无处可落",
            )
            before == null -> SplitProbe(
                requestedOffset = requested,
                resolvedOffset = after!!,
                fallback = FallbackMode.NearestAfter,
                fallbackReason = "前向无段落边界，推进到后一段边界 $after",
            )
            after == null -> SplitProbe(
                requestedOffset = requested,
                resolvedOffset = before,
                fallback = FallbackMode.NearestBefore,
                fallbackReason = "后向无段落边界，回退到前一段边界 $before",
            )
            else -> {
                val distanceBefore = requested - before
                val distanceAfter = after - requested
                if (distanceAfter < distanceBefore) {
                    SplitProbe(
                        requestedOffset = requested,
                        resolvedOffset = after,
                        fallback = FallbackMode.NearestAfter,
                        fallbackReason = "距后段边界更近（$distanceAfter < $distanceBefore），推进到 $after",
                    )
                } else {
                    SplitProbe(
                        requestedOffset = requested,
                        resolvedOffset = before,
                        fallback = FallbackMode.NearestBefore,
                        fallbackReason = "距前段边界更近（$distanceBefore ≤ $distanceAfter），回退到 $before",
                    )
                }
            }
        }
    }
}
