package io.legado.app.core.compute

/**
 * 跨版本阅读位置换算与对齐纯规则内核（纯 JVM，零平台依赖，可纯 JVM 单测）。
 *
 * 为什么归 core：书源换版（来源重抓 / 目录修订 / 文本校订）之后，把旧版读到的章与
 * 章内偏移映射到新版对应落点，是给定两份已摘平章节快照后的纯规则判定；不读时钟、
 * 不读全局状态、不持有视图状态，不 import `android.*` 与 `io.legado.app.ui.*`
 * （纯度闸 `data_scripts/check-core-purity.py` 机械判红）。章节抓取、文本摘平、
 * 换版提示 UI、进度持久化归接线层，本件只对两份章节快照出封闭决策。
 *
 * 〔与 W76 阅读进度、W66 章节锚点的分工〕
 * - W76 [ReadingProgressMemo]：服务**隐式进度记忆与跨版式重定位**——章锚 + 章内
 *   百分比 + 版式指纹三元组记住上次读到哪，字号 / 横竖 / 行距 / 分页档变化后凭章锚
 *   重钉；它存进度，回答「上次读到哪」。
 * - W66 [ChapterAnchorIndex]：服务**目录检索与锚对齐**——标题 / 前缀 / 稳定锚找章、
 *   跨版本对齐同一章，输出可检索索引；它建锚，回答「这是哪一章」。
 * - 本件：服务**跨书源版本的位置换算**——书源换版后，把旧版阅读位置映射到新版章节
 *   与章内偏移，给出置信度与落差供上层决定是否提示用户。本件不存进度、不建锚、
 *   不维护目录索引；只消费已摘平的 [ChapterSnapshot] 列表，三件互不持有对方状态。
 *
 * 〔口径冻结〕
 * - 匹配优先级：章内文本指纹（首尾各取 n 字 + 段内偏移）精确命中 → 指纹部分命中给
 *   近似；指纹不成则按章标题模糊匹配 + 章内比例换算；章缺失退最近邻章开头；全书
 *   无匹配退封面后的最前章首。
 * - 置信度 ∈ [0f, 1f]：1f = 指纹精确命中；分数低于调用方给定阈值时不抬为精确 / 近似，
 *   落入兜底分支。落差为折算后新偏移与旧偏移的字符距离（非负整数）。
 * - 残缺 / 非法输入一律落 [VersionOutcome.InsufficientData]：新版本为空、旧位置
 *   越界、指纹长度 ≤ 0、章标题全空、置信阈越界，禁 `null` 兜底、禁静默取章首、
 *   禁猜默认位置。
 */
object CrossVersionLocator {

    /** 置信度合法闭区间下限：0f = 无身份线索。 */
    const val CONFIDENCE_MIN: Float = 0f

    /** 置信度合法闭区间上限：1f = 指纹精确命中。 */
    const val CONFIDENCE_MAX: Float = 1f

    /** 默认指纹取字长度（字）：首尾各取这么多字构成文本指纹；章内段落改写不波及首尾。 */
    const val DEFAULT_FINGERPRINT_CHARS: Int = 16

    /** 默认置信阈：低于此分数的匹配不抬为精确 / 近似，落入兜底分支。 */
    const val DEFAULT_CONFIDENCE_THRESHOLD: Float = 0.6f

    /**
     * 章快照（不可变纯数据；定位函数只读它，不就地改字段）。
     *
     * @param title 章节标题原文；空白仅使标题通道降级，不单独判死（两版本标题全空才拒绝）
     * @param text 章节正文纯文本（已摘平，不含目录 / 排版标记）；章内偏移按本串计
     */
    data class ChapterSnapshot(
        val title: String,
        val text: String,
    )

    /**
     * 旧版阅读位置（不可变纯数据）。
     *
     * @param chapterIndex 旧版章序号（0 起始）；越界落数据不足分支
     * @param offset 旧版章内字符偏移（0 起始）；越界落数据不足分支
     */
    data class OldPosition(
        val chapterIndex: Int,
        val offset: Int,
    )

    /**
     * 定位封闭五态：指纹精确命中 / 近似（指纹部分或标题模糊）/ 章缺失最近邻兜底 /
     * 全书无匹配重开 / 数据不足，互斥禁 `null`。
     */
    sealed interface VersionOutcome {

        /**
         * 指纹精确命中：首尾指纹全等。
         *
         * @param chapterIndex 新版章序号（0 起始）
         * @param offset 新版章内字符偏移（已按新旧章长比例折算并夹取到章内）
         * @param confidence 命中置信度 ∈ [0f,1f]，精确命中恒为 [CONFIDENCE_MAX]
         */
        data class Exact(
            val chapterIndex: Int,
            val offset: Int,
            val confidence: Float,
        ) : VersionOutcome

        /**
         * 近似落点：指纹部分命中或标题模糊匹配 + 章内比例换算。
         *
         * @param chapterIndex 新版章序号（0 起始）
         * @param offset 新版章内字符偏移（按新旧章长比例折算）
         * @param drift 折算后新偏移与旧偏移的字符落差（非负）；越大越该提示用户核对
         * @param reason 近似通道与依据（中文短句，可回源展示）
         */
        data class Approximate(
            val chapterIndex: Int,
            val offset: Int,
            val drift: Int,
            val reason: String,
        ) : VersionOutcome

        /**
         * 章缺失兜底：旧章在新版无可靠匹配，落到最近邻章开头（章内偏移 0）。
         *
         * @param chapterIndex 最近邻新版章序号（按章序号距离取最近，并列取靠前章）
         * @param reason 兜底原因（中文短句，可回源展示）
         */
        data class Fallback(
            val chapterIndex: Int,
            val reason: String,
        ) : VersionOutcome

        /**
         * 全书无匹配：退封面后的最前章首（章序号 0），不猜章内落点。
         *
         * @param reason 重开原因（中文短句，可回源展示）
         */
        data class Restart(val reason: String) : VersionOutcome

        /** 数据不足 / 输入非法：空目录、旧位置越界、指纹长度 ≤0、标题全空、置信阈越界；不猜默认位置。 */
        data class InsufficientData(val reason: String) : VersionOutcome
    }

    /**
     * 跨版本定位入口：按「文本指纹精确 → 指纹部分 / 标题模糊近似 → 最近邻兜底 → 重开」
     * 顺序出封闭结果。
     *
     * 校验顺序：新版本空 → 旧版本空 → 指纹长度闸 → 置信阈闸 → 旧章序号越界 → 旧偏移
     * 越界 → 标题全空闸。本函数纯：不读时钟、不抛运行时异常、不就地改动入参列表；
     * 同输入两次调用结果一致。
     *
     * @param oldChapters 旧版本章节快照列表（顺序即目录顺序）
     * @param newChapters 新版本章节快照列表（顺序即目录顺序）；空表落
     *   [VersionOutcome.InsufficientData]
     * @param oldPosition 旧版阅读位置；章序号 / 偏移越界落数据不足分支
     * @param fingerprintChars 指纹首尾各取字数；≤ 0 落数据不足分支
     * @param confidenceThreshold 近似采纳阈 ∈ [0f,1f]；NaN / 越界落数据不足分支
     */
    fun relocate(
        oldChapters: List<ChapterSnapshot>,
        newChapters: List<ChapterSnapshot>,
        oldPosition: OldPosition,
        fingerprintChars: Int = DEFAULT_FINGERPRINT_CHARS,
        confidenceThreshold: Float = DEFAULT_CONFIDENCE_THRESHOLD,
    ): VersionOutcome {
        if (newChapters.isEmpty()) {
            return VersionOutcome.InsufficientData("新版本目录为空，无章节可映射落点")
        }
        if (oldChapters.isEmpty()) {
            return VersionOutcome.InsufficientData("旧版本目录为空，无旧位置可换算")
        }
        if (fingerprintChars <= 0) {
            return VersionOutcome.InsufficientData("指纹长度 $fingerprintChars ≤ 0，文本指纹不可提取")
        }
        if (confidenceThreshold.isNaN() ||
            confidenceThreshold < CONFIDENCE_MIN ||
            confidenceThreshold > CONFIDENCE_MAX
        ) {
            return VersionOutcome.InsufficientData(
                "置信阈 $confidenceThreshold 越界，须落在 [$CONFIDENCE_MIN, $CONFIDENCE_MAX] 闭区间",
            )
        }
        if (oldPosition.chapterIndex < 0 || oldPosition.chapterIndex >= oldChapters.size) {
            return VersionOutcome.InsufficientData(
                "旧位置章序号 ${oldPosition.chapterIndex} 越界（旧版共 ${oldChapters.size} 章）",
            )
        }
        val oldChapter = oldChapters[oldPosition.chapterIndex]
        if (oldPosition.offset < 0 || oldPosition.offset >= oldChapter.text.length) {
            return VersionOutcome.InsufficientData(
                "旧位置章内偏移 ${oldPosition.offset} 越界（旧章正文 ${oldChapter.text.length} 字）",
            )
        }
        if (oldChapters.all { it.title.isBlank() } && newChapters.all { it.title.isBlank() }) {
            return VersionOutcome.InsufficientData(
                "两版本章标题全空，标题身份线索缺失，无法做跨版本对齐",
            )
        }

        val oldLen = oldChapter.text.length
        val oldHead = oldChapter.text.take(fingerprintChars)
        val oldTail = oldChapter.text.takeLast(fingerprintChars)

        // 通道一：章内文本指纹。先找首尾全等的精确命中，同时保留部分命中的最高分候选。
        var exactIndex = -1
        var bestFpScore = 0f
        var bestFpIndex = -1
        newChapters.forEachIndexed { index, chapter ->
            val head = chapter.text.take(fingerprintChars)
            val tail = chapter.text.takeLast(fingerprintChars)
            if (head == oldHead && tail == oldTail) {
                if (exactIndex < 0) exactIndex = index
                return@forEachIndexed
            }
            val score = fingerprintScore(oldHead, oldTail, head, tail, fingerprintChars)
            if (score > bestFpScore) {
                bestFpScore = score
                bestFpIndex = index
            }
        }

        if (exactIndex >= 0) {
            val newLen = newChapters[exactIndex].text.length
            val newOffset = proportionalOffset(oldPosition.offset, oldLen, newLen)
            return VersionOutcome.Exact(
                chapterIndex = exactIndex,
                offset = newOffset,
                confidence = CONFIDENCE_MAX,
            )
        }

        // 通道二：章标题模糊匹配 + 章内比例换算。旧标题归一后为空则本通道整体跳过。
        val oldTitle = normalizeTitle(oldChapter.title)
        var bestTitleScore = 0f
        var bestTitleIndex = -1
        if (oldTitle.isNotEmpty()) {
            newChapters.forEachIndexed { index, chapter ->
                val score = titleScore(oldTitle, normalizeTitle(chapter.title))
                if (score > bestTitleScore) {
                    bestTitleScore = score
                    bestTitleIndex = index
                }
            }
        }

        val fpPasses = bestFpIndex >= 0 && bestFpScore >= confidenceThreshold
        val titlePasses = bestTitleIndex >= 0 && bestTitleScore >= confidenceThreshold

        when {
            // 文本指纹身份线索优先于标题模糊：指纹过阈即走指纹通道，标题仅作指纹不成时的兜底近似。
            fpPasses -> {
                val chapter = newChapters[bestFpIndex]
                val newOffset = proportionalOffset(oldPosition.offset, oldLen, chapter.text.length)
                return VersionOutcome.Approximate(
                    chapterIndex = bestFpIndex,
                    offset = newOffset,
                    drift = absInt(newOffset - oldPosition.offset),
                    reason = "章内文本指纹部分命中（首尾重合度 $bestFpScore），按章内比例折算落点",
                )
            }
            titlePasses -> {
                val chapter = newChapters[bestTitleIndex]
                val newOffset = proportionalOffset(oldPosition.offset, oldLen, chapter.text.length)
                val indexGap = absInt(bestTitleIndex - oldPosition.chapterIndex)
                return VersionOutcome.Approximate(
                    chapterIndex = bestTitleIndex,
                    offset = newOffset,
                    drift = absInt(newOffset - oldPosition.offset),
                    reason = "章标题模糊匹配（相似度 $bestTitleScore，章序差 $indexGap），按章内比例折算落点",
                )
            }
        }

        // 通道三：有非零线索但都没过阈 → 章缺失退最近邻章开头；全零线索 → 全书重开。
        val anySignal = bestFpScore > 0f || bestTitleScore > 0f
        if (!anySignal) {
            return VersionOutcome.Restart(
                "新旧两版指纹与标题线索全部不重合，全书无可靠匹配，退封面后最前章首",
            )
        }
        val nearest = nearestNeighbor(oldPosition.chapterIndex, newChapters.size)
        return VersionOutcome.Fallback(
            chapterIndex = nearest,
            reason = "旧章在新版未过置信阈，退最近邻章开头（新章序号 $nearest）",
        )
    }

    /**
     * 指纹重合度：首尾各自共享前缀 / 后缀占取字长度的比例取均值，夹取到 [0f,1f]。
     * 首尾全等时由调用方走精确分支，本函数只评部分命中。
     */
    private fun fingerprintScore(
        oldHead: String,
        oldTail: String,
        newHead: String,
        newTail: String,
        chars: Int,
    ): Float {
        if (chars <= 0) return CONFIDENCE_MIN
        val head = sharedPrefix(oldHead, newHead).toFloat() / chars
        val tail = sharedSuffix(oldTail, newTail).toFloat() / chars
        return ((head + tail) / 2f).coerceIn(CONFIDENCE_MIN, CONFIDENCE_MAX)
    }

    /** 标题相似度：前缀重合占较短标题比例，或一方包含另一方记满值；夹取到 [0f,1f]。 */
    private fun titleScore(a: String, b: String): Float {
        if (a.isEmpty() || b.isEmpty()) return CONFIDENCE_MIN
        val prefix = sharedPrefix(a, b)
        val prefixRatio = prefix.toFloat() / minOf(a.length, b.length)
        val containment = if (a in b || b in a) CONFIDENCE_MAX else CONFIDENCE_MIN
        return maxOf(prefixRatio, containment).coerceIn(CONFIDENCE_MIN, CONFIDENCE_MAX)
    }

    /** 标题归一：去空白与标点，只留字母 / 数字 / 汉字，消除「第 一 回」与「第一回」空格差异。 */
    private fun normalizeTitle(raw: String): String =
        raw.trim().filter { it.isLetterOrDigit() }

    /** 章内偏移比例折算：旧偏移按旧章长占比映射到新章长，夹取到 [0, 新章长-1]；新章空串落 0。 */
    private fun proportionalOffset(oldOffset: Int, oldLen: Int, newLen: Int): Int {
        if (newLen <= 0 || oldLen <= 0) return 0
        val scaled = (oldOffset.toLong() * newLen / oldLen).toInt()
        return scaled.coerceIn(0, newLen - 1)
    }

    /** 最近邻章：按章序号距离取最近；并列时取靠前章（下标较小者）。 */
    private fun nearestNeighbor(oldIndex: Int, newCount: Int): Int {
        if (newCount == 1) return 0
        var best = 0
        var bestGap = absInt(oldIndex)
        for (index in 1 until newCount) {
            val gap = absInt(index - oldIndex)
            if (gap < bestGap) {
                best = index
                bestGap = gap
            }
        }
        return best
    }

    /** 字符串共享前缀长度。 */
    private fun sharedPrefix(a: String, b: String): Int {
        val limit = minOf(a.length, b.length)
        var i = 0
        while (i < limit && a[i] == b[i]) i++
        return i
    }

    /** 字符串共享后缀长度。 */
    private fun sharedSuffix(a: String, b: String): Int {
        val limit = minOf(a.length, b.length)
        var i = 0
        while (i < limit && a[a.length - 1 - i] == b[b.length - 1 - i]) i++
        return i
    }

    /** 非负绝对值（私有小工具，避免引入额外平台依赖）。 */
    private fun absInt(x: Int): Int = if (x < 0) -x else x
}
