package io.legado.app.core.annotate

/**
 * 读者批注锚点：批注记录原文片段 + 前后文指纹，在文本修订 / 换版本之后把批注重新钉回
 * 新正文的纯规则内核（零平台依赖，可在纯 JVM 下单测）。
 *
 * 为什么归 core：批注随正文修订（编辑改字、版本换源、章内插入删除）之后，旧的「章节 +
 * 字符区间」会整体失配；用什么线索把批注身份找回去，是零平台依赖的规则，不持有 `Paint`、
 * 不读时钟、不读全局状态，不 import `android.*` 与 `io.legado.app.ui.*`（纯度闸
 * `data_scripts/check-core-purity.py` 机械判红）。批注的持久化读写、阅读页划线回显、
 * 人工找回弹窗归接线层，本件只对新旧两份纯数据出锚定决策。
 *
 * 〔三级匹配顺序与理由〕
 * 1. **精确区间**：旧区间在新正文里仍指向同一原片段，说明修订没有触及批注上下文，原样
 *    钉回，落点记 [AnchorStrategy.ExactRange]。
 * 2. **片段 / 指纹唯一命中**：区间已平移或上下文改动，先按原片段子串找；片段唯一命中即
 *    重锚 [AnchorStrategy.ExcerptExact]；片段重复时用前后文指纹（前 N 字 + 后 N 字）
 *    组合过滤，指纹组合唯一命中记 [AnchorStrategy.ContextUnique]。
 * 3. **多命中取最邻近同章**：指纹仍命中多处时，优先旧章节内候选，再按距旧区间起点的偏移
 *    取最近；唯一最近者重锚 [AnchorStrategy.ContextNearest]，等距并列或跨章无法消歧
 *    则落 [AnchorOutcome.Ambiguous]，不猜默认位置。
 * 三级都落空的批注不丢：原值留在 [AnnotationRecord] 里，结果记 [AnchorOutcome.Orphaned]
 * 与失效原因，由上层走提示 / 人工找回分支，禁静默丢批注、禁猜默认落点。
 *
 * 〔口径冻结〕
 * - 区间为 0 起始半开区间 `[start, end)`；与 [io.legado.app.core.compute] 进度口径同系。
 * - 前后文指纹只做原样子串比对，不做繁简 / 异体归一（归一归文本规范化层）。
 * - 片段为空、区间倒置 / 越界、正文为空、指纹长度 0 均为显式封闭分支，禁 `null` 兜底。
 */
object AnnotationAnchor {

    /**
     * 抓取批注记录时前后文指纹各取的字符数（字）。
     *
     * 依据：指纹太短在正文里重复率高，太长会被一次小修订整体冲掉；取阅读场景可辨识短句的
     * 上下文字数。阈值集中此处定义，不在分支里散落魔法数。
     */
    const val DEFAULT_CONTEXT_LENGTH: Int = 8

    /** 片段最短有效长度（字，含本阈值才算可独立参与子串匹配的锚）。 */
    private const val EXCERPT_MIN_LENGTH: Int = 2

    /**
     * 字符区间（0 起始半开 `[start, end)`；不可变纯数据，判定函数只读它）。
     *
     * @param start 区间起点下标（含）
     * @param end 区间终点下标（不含）；`start > end` 为倒置脏数据
     */
    data class TextRange(
        val start: Int,
        val end: Int,
    ) {
        /** 区间长度；倒置 / 越界时为负，供校验分支直接判脏。 */
        val length: Int get() = end - start

        /** 合法口径：起点非负、终点非负、起点不越过终点。 */
        val isValid: Boolean get() = start >= 0 && end >= 0 && start <= end
    }

    /**
     * 新拓扑章节条目（不可变纯数据；锚定只读取章节序号与正文，不就地改动）。
     *
     * @param chapterIndex 章节序号（0 起始）；与批注记录的旧章节序号同口径
     * @param body 章节正文（不含标题）；片段子串与指纹比对都在这份正文上做
     */
    data class ChapterBody(
        val chapterIndex: Int,
        val body: String,
    )

    /**
     * 待锚定批注记录（不可变纯数据；原值在失效分支也不丢，供上层回显「原值 + 原因」）。
     *
     * @param chapterIndex 批注保存时所在章节序号（0 起始）
     * @param oldRange 旧正文中的批注区间 `[start, end)`
     * @param excerpt 批注覆盖的原文片段；身份锚点，修订后优先按它找回
     * @param contextBefore 旧区间之前 N 字指纹；空串 = 旧记录未存前文线索
     * @param contextAfter 旧区间之后 N 字指纹；空串 = 旧记录未存后文线索
     */
    data class AnnotationRecord(
        val chapterIndex: Int,
        val oldRange: TextRange,
        val excerpt: String,
        val contextBefore: String = "",
        val contextAfter: String = "",
    )

    /**
     * 候选落点（章节序号 + 新区间）；歧义态原样保留全部候选，供上层列给人工核对。
     *
     * @param chapterIndex 候选所在章节序号
     * @param range 候选在该章正文内的区间 `[start, end)`
     */
    data class AnchorCandidate(
        val chapterIndex: Int,
        val range: TextRange,
    )

    /** 锚定口径：精确区间 / 片段唯一 / 指纹唯一 / 指纹多命中就近。 */
    enum class AnchorStrategy {
        /** 旧区间未变，片段在原位置原样命中（最稳落点，非近似）。 */
        ExactRange,

        /** 片段子串在新正文唯一命中（前缀插入 / 整体平移所致）。 */
        ExcerptExact,

        /** 前后文指纹组合过滤后唯一命中。 */
        ContextUnique,

        /** 指纹多命中，按同章优先 + 距旧区间最近消歧落点。 */
        ContextNearest,
    }

    /**
     * 锚定封闭结果：已钉回 / 已重锚 / 歧义 / 孤儿 / 数据不足 五态互斥，禁 `null`。
     */
    sealed interface AnchorOutcome {

        /**
         * 片段仍在旧区间原位命中，批注无需挪动。
         *
         * @param range 新正文命中区间（与 [AnnotationRecord.oldRange] 一致）
         * @param strategy 命中口径，固定 [AnchorStrategy.ExactRange]
         */
        data class Anchored(
            val range: TextRange,
            val strategy: AnchorStrategy,
        ) : AnchorOutcome

        /**
         * 片段 / 指纹在新正文重找到落点；旧区间原样保留供回源核对偏移。
         *
         * @param range 新正文落点区间
         * @param oldRange 批注保存时的旧区间（原值不丢）
         * @param strategy 命中口径：[AnchorStrategy.ExcerptExact] / [AnchorStrategy.ContextUnique] /
         * [AnchorStrategy.ContextNearest]
         */
        data class Reanchored(
            val range: TextRange,
            val oldRange: TextRange,
            val strategy: AnchorStrategy,
        ) : AnchorOutcome

        /**
         * 多处候选无法消歧：上层须列出候选交人工选择，禁内核替用户猜一个落点。
         *
         * @param candidates 全部候选落点（章节 + 区间），顺序按章节、出现位置升序
         */
        data class Ambiguous(
            val candidates: List<AnchorCandidate>,
        ) : AnchorOutcome

        /**
         * 原片段已被删 / 改写：片段与指纹在新正文均未命中；原值保留待人工找回。
         *
         * @param reason 失效原因（中文短句，可直接展示给用户核对）
         */
        data class Orphaned(
            val reason: String,
        ) : AnchorOutcome

        /**
         * 数据不足：正文为空、区间倒置 / 越界、片段为空、指纹长度 0 且片段亦未命中；
         * 待数据补齐后可重试，不解释为「已定位到某处」。
         *
         * @param reason 不足原因（中文短句）
         */
        data class InsufficientData(
            val reason: String,
        ) : AnchorOutcome
    }

    /**
     * 从旧正文抓取批注记录：截取区间内片段，并按 [contextLength] 取前后文指纹。
     *
     * 纯函数：不改动入参字符串；区间贴近正文首尾时指纹自动截断到边界，不越界取值。
     *
     * @param body 批注保存时所在章节正文
     * @param chapterIndex 章节序号（0 起始）
     * @param range 批注区间 `[start, end)`；倒置 / 越界由锚定入口判脏，本函数按边界截断切片
     * @param contextLength 前后文各取字符数；缺省 [DEFAULT_CONTEXT_LENGTH]
     */
    fun capture(
        body: String,
        chapterIndex: Int,
        range: TextRange,
        contextLength: Int = DEFAULT_CONTEXT_LENGTH,
    ): AnnotationRecord {
        val start = range.start.coerceIn(0, body.length)
        val end = range.end.coerceIn(start, body.length)
        val excerpt = body.substring(start, end)
        val beforeStart = (start - contextLength).coerceAtLeast(0)
        val afterEnd = (end + contextLength).coerceAtMost(body.length)
        return AnnotationRecord(
            chapterIndex = chapterIndex,
            oldRange = TextRange(start, end),
            excerpt = excerpt,
            contextBefore = body.substring(beforeStart, start),
            contextAfter = body.substring(end, afterEnd),
        )
    }

    /**
     * 单条批注锚定入口：按「精确区间 → 片段 / 指纹唯一 → 多命中就近」三级出封闭结果。
     *
     * 校验顺序：拓扑完整性 → 区间合法性 → 片段有效性 → 精确区间 → 片段搜索 → 指纹过滤 →
     * 就近消歧。本函数纯：不读时钟、不抛运行时异常、不就地改动入参列表。
     *
     * @param record 待锚定批注记录（原值保留）
     * @param chapters 新拓扑章节正文列表；空列表 / 全空正文落 [AnchorOutcome.InsufficientData]
     */
    fun relocate(
        record: AnnotationRecord,
        chapters: List<ChapterBody>,
    ): AnchorOutcome {
        validateTopology(chapters)?.let { return it }
        validateRecord(record)?.let { return it }

        matchExactRange(record, chapters)?.let { return it }

        val occurrences = findOccurrences(record.excerpt, chapters)
        if (occurrences.isEmpty()) {
            return missingExcerpt(record)
        }

        if (occurrences.size == 1) {
            val only = occurrences.single()
            return AnchorOutcome.Reanchored(
                range = only.range,
                oldRange = record.oldRange,
                strategy = AnchorStrategy.ExcerptExact,
            )
        }

        // 双侧指纹均为空时不做指纹过滤：空上下文等于没有线索，重复子串一律交歧义分支，
        // 不靠「上下文匹配」把全部候选都算作命中。
        val hasFingerprint = record.contextBefore.isNotEmpty() || record.contextAfter.isNotEmpty()
        val fingerprinted = if (hasFingerprint) {
            occurrences.filter { candidate ->
                matchesFingerprint(chapters, candidate, record)
            }
        } else {
            emptyList()
        }
        if (fingerprinted.size == 1) {
            val only = fingerprinted.single()
            return AnchorOutcome.Reanchored(
                range = only.range,
                oldRange = record.oldRange,
                strategy = AnchorStrategy.ContextUnique,
            )
        }

        if (fingerprinted.size > 1) {
            return resolveNearest(record, fingerprinted)
        }

        // 片段重复而指纹线索为空或全部未命中：仅凭重复子串无法消歧，列候选交人工核对。
        return AnchorOutcome.Ambiguous(candidates = occurrences)
    }

    /** 拓扑闸：章节数为 0、全章正文为空均属正文缺失，返回 [InsufficientData]。 */
    private fun validateTopology(chapters: List<ChapterBody>): AnchorOutcome.InsufficientData? {
        if (chapters.isEmpty()) {
            return AnchorOutcome.InsufficientData("新正文章节数为 0，无正文可锚定批注")
        }
        if (chapters.all { it.body.isEmpty() }) {
            return AnchorOutcome.InsufficientData("新正文全部章节为空，片段与指纹均无落点")
        }
        return null
    }

    /** 记录闸：区间倒置 / 越界、片段为空均属记录不可用，返回 [InsufficientData]。 */
    private fun validateRecord(record: AnnotationRecord): AnchorOutcome.InsufficientData? {
        if (!record.oldRange.isValid) {
            return AnchorOutcome.InsufficientData(
                "批注区间 [${record.oldRange.start}, ${record.oldRange.end}) 倒置或越界，记录不可用",
            )
        }
        if (record.excerpt.isEmpty()) {
            return AnchorOutcome.InsufficientData("批注片段为空，无锚点身份线索")
        }
        if (record.excerpt.length < EXCERPT_MIN_LENGTH) {
            return AnchorOutcome.InsufficientData(
                "批注片段「${record.excerpt}」短于 $EXCERPT_MIN_LENGTH 字，片段噪声过大未采用",
            )
        }
        return null
    }

    /** 第一级：旧章节旧区间内片段原样命中，视为精确钉回。 */
    private fun matchExactRange(
        record: AnnotationRecord,
        chapters: List<ChapterBody>,
    ): AnchorOutcome.Anchored? {
        val chapter = chapters.getOrNull(record.chapterIndex) ?: return null
        val body = chapter.body
        val range = record.oldRange
        if (range.end > body.length) {
            return null
        }
        val at = body.substring(range.start, range.end)
        if (at == record.excerpt) {
            return AnchorOutcome.Anchored(
                range = range,
                strategy = AnchorStrategy.ExactRange,
            )
        }
        return null
    }

    /** 片段子串全章扫描：返回全部出现位置候选，顺序按章节、出现位置升序。 */
    private fun findOccurrences(
        excerpt: String,
        chapters: List<ChapterBody>,
    ): List<AnchorCandidate> {
        val out = mutableListOf<AnchorCandidate>()
        chapters.forEach { chapter ->
            var cursor = chapter.body.indexOf(excerpt)
            while (cursor >= 0) {
                out += AnchorCandidate(
                    chapterIndex = chapter.chapterIndex,
                    range = TextRange(cursor, cursor + excerpt.length),
                )
                cursor = chapter.body.indexOf(excerpt, cursor + 1)
            }
        }
        return out
    }

    /** 指纹校验：前文恰好贴在片段起点之前、后文恰好贴在片段终点之后；空串线索跳过该侧。 */
    private fun matchesFingerprint(
        chapters: List<ChapterBody>,
        candidate: AnchorCandidate,
        record: AnnotationRecord,
    ): Boolean {
        val body = chapters.getOrNull(candidate.chapterIndex)?.body ?: return false
        val before = record.contextBefore
        val after = record.contextAfter
        if (before.isNotEmpty()) {
            if (candidate.range.start < before.length) {
                return false
            }
            val bodyBefore = body.substring(candidate.range.start - before.length, candidate.range.start)
            if (bodyBefore != before) {
                return false
            }
        }
        if (after.isNotEmpty()) {
            val afterStart = candidate.range.end
            if (afterStart + after.length > body.length) {
                return false
            }
            val bodyAfter = body.substring(afterStart, afterStart + after.length)
            if (bodyAfter != after) {
                return false
            }
        }
        return true
    }

    /**
     * 就近消歧：优先旧章节内候选；池内按距旧区间起点的偏移取最近，唯一最近者重锚，
     * 等距并列落 [AnchorOutcome.Ambiguous]。
     */
    private fun resolveNearest(
        record: AnnotationRecord,
        candidates: List<AnchorCandidate>,
    ): AnchorOutcome {
        val sameChapter = candidates.filter { it.chapterIndex == record.chapterIndex }
        val pool = sameChapter.ifEmpty { candidates }
        val oldStart = record.oldRange.start
        val distances = pool.map { kotlin.math.abs(it.range.start - oldStart) }
        val minDistance = distances.minOrNull() ?: return AnchorOutcome.Ambiguous(candidates)
        val nearest = pool.filter { kotlin.math.abs(it.range.start - oldStart) == minDistance }
        if (nearest.size == 1) {
            val pick = nearest.single()
            return AnchorOutcome.Reanchored(
                range = pick.range,
                oldRange = record.oldRange,
                strategy = AnchorStrategy.ContextNearest,
            )
        }
        return AnchorOutcome.Ambiguous(candidates = candidates)
    }

    /**
     * 片段全未命中：指纹长度 0 且片段亦不在 → [AnchorOutcome.InsufficientData]；
     * 带指纹线索仍被删改 → [AnchorOutcome.Orphaned]，原值保留待人工找回。
     */
    private fun missingExcerpt(record: AnnotationRecord): AnchorOutcome {
        val noFingerprint = record.contextBefore.isEmpty() && record.contextAfter.isEmpty()
        if (noFingerprint) {
            return AnchorOutcome.InsufficientData(
                "上下文指纹长度 0 且原片段「${record.excerpt}」已不在新正文中，无可定位线索",
            )
        }
        return AnchorOutcome.Orphaned(
            "原片段「${record.excerpt}」已被删或改写：片段与前后文指纹在新正文均未命中，原值保留待人工找回",
        )
    }
}
