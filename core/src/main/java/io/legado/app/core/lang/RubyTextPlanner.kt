package io.legado.app.core.lang

/**
 * 生僻字注音标注规划纯 JVM 内核（纯规则、零平台依赖、确定性；不调 `java.util.Locale` 隐式
 * 解析，不读文件 / 网络 / 时钟 / 全局状态；同输入两次调用逐字段一致，结果按起始字位升序稳定
 * 排列，不依赖哈希序）。
 *
 * 〔本件定位〕给定一段原文与一批注音条目请求，完成：空表落无标注 → 逐条结构校验（基字数、
 * 字位越界、注音空、注音超长）→ 条目总数上限校验 → 两两重叠排查 → 稳定升序输出覆盖字数与
 * 条目数。只校验上层给定注音串的合法性与字位落位，不裁决该读哪个音、不做注音字号 / 换行 /
 * 后缀排版、不改写原文。
 *
 * 〔校验顺序（固定，结论确定可回放）〕① 请求表空 → [RubyTextState.NoAnnotation]；
 * ② 逐条按「基字数为 0 → 起始越界 → 注音空 → 注音超长」顺序校验，首条违例即拒绝；
 * ③ 条目总数超上限拒绝；④ 两两区间相交排查，全部重叠对列出后拒绝；⑤ 通过后稳定升序输出。
 * 字位按码点计：代理对字符占 1 字位，区间越界判定以文本码点总长为界。
 *
 * 〔与相邻件分工〕`core/lang/PolyphoneResolver.kt` 在上下文里裁决同一个多音字读哪个音；
 * 本件只校验上层（词典 / 多音字裁决）给出的注音串能否合法挂到给定字位，不做选音。
 * `core/compute/AnnotationRubyLayout.kt` 消费本件条目做字号 / 抬升 / 换行 / 后缀几何决策；
 * 本件不出任何排版参数。`core/lang/TextNormalizer.kt` 做正文归一清洗、`PunctWidthNormalizer.kt`
 * 做标点宽归一、`ScriptRunSplitter.kt` 做脚本切段；三者改写 / 切分文本，本件在其输出文本上
 * 按既定字位挂注音，不反查归一规则与脚本段。
 *
 * 〔规格锚点〕注音串长度上限与条目总数上限在 `docs/落文-规格切片/切片-09-阅读页竖排.md:7`
 * （仅定注音小字 10sp）、`docs/落文-设计规格.md:247`（仅定注音 10sp 石青）与
 * `docs/落文-规格切片/切片-02-气泡协议.md:4`（`phonetic: String?` 字段，无长度 / 条数条文）
 * 均无字数 / 条目数条目命中（已实读 grep），属本件兜底口径：注音串取 16 个码点（常规拼音字母
 * 加声调多在 6–8 码点，反切两字加拼约 6 码点，16 留余量；超长显式拒绝、不截断当合法结果）；
 * 条目数取 256 条（单段注音密度上限，与同包 [ScriptRunSplitter] 的 4000 码点扫描窗口同量级，
 * 防畸形输入拖垮两两比对）。阈值集中在本件常量表，别处不另造魔法数。
 */
object RubyTextPlanner {

    /** 注音串长度上限（码点）；超出显式拒绝，不截断、不继续排重。 */
    const val MAX_RUBY_LENGTH: Int = 16

    /** 单段注音条目数上限；超出显式拒绝。 */
    const val MAX_ENTRY_COUNT: Int = 256

    /**
     * 规划主入口：纯函数，返回三态封闭结论。
     *
     * @param text 待注音原文；条目字位按该文本的码点区间校验，空串只接受空请求表。
     * @param requests 注音条目请求表；空表落 [RubyTextState.NoAnnotation]，任一违例落
     *   [RubyTextState.Rejected]。
     */
    fun plan(text: String, requests: List<RubyTextEntry>): RubyTextState {
        val events = mutableListOf<RubyEvent>()
        val totalCodePoints = text.codePointCount(0, text.length)

        if (requests.isEmpty()) {
            events.add(RubyEvent.PlannedEmpty(totalCodePoints))
            return RubyTextState.NoAnnotation(text, events.toList())
        }

        // ② 逐条结构校验：首条违例即拒绝，校验顺序固定，结论可回放。
        for (entry in requests) {
            val violation = validateEntry(entry, totalCodePoints)
            if (violation != null) {
                val (reason, detail) = violation
                events.add(RubyEvent.Rejected(reason, detail))
                return RubyTextState.Rejected(
                    text = text,
                    reason = reason,
                    detail = detail,
                    overlaps = emptyList(),
                    events = events.toList(),
                )
            }
        }

        // ③ 条目总数上限校验。
        if (requests.size > MAX_ENTRY_COUNT) {
            val detail = "注音条目数 ${requests.size} 超过上限 $MAX_ENTRY_COUNT"
            events.add(RubyEvent.Rejected(RubyRejectReason.ENTRY_LIMIT_EXCEEDED, detail))
            return RubyTextState.Rejected(
                text = text,
                reason = RubyRejectReason.ENTRY_LIMIT_EXCEEDED,
                detail = detail,
                overlaps = emptyList(),
                events = events.toList(),
            )
        }

        // ④ 两两重叠排查：重叠对全部列出，不静默合并、不静默丢弃。
        val overlaps = findOverlaps(requests)
        if (overlaps.isNotEmpty()) {
            val detail = "存在 ${overlaps.size} 对条目字位重叠，须上层裁决后再挂注音"
            events.add(RubyEvent.Rejected(RubyRejectReason.ENTRY_OVERLAP, detail))
            return RubyTextState.Rejected(
                text = text,
                reason = RubyRejectReason.ENTRY_OVERLAP,
                detail = detail,
                overlaps = overlaps,
                events = events.toList(),
            )
        }

        // ⑤ 稳定升序：同起点保持输入先后；TimSort 稳定，不依赖哈希序。
        val ordered = requests.sortedBy { it.startCodePoint }
        for (entry in ordered) {
            events.add(RubyEvent.EntryAccepted(entry))
        }
        val covered = ordered.sumOf { it.baseCount }
        return RubyTextState.Annotated(
            entries = ordered,
            entryCount = ordered.size,
            coveredCodePoints = covered,
            events = events.toList(),
        )
    }

    /**
     * 单条目结构校验（内部口径，供同包单测直达）：违例返回「原因枚举 + 人话细节」，全部通过
     * 返回 `null`。校验顺序固定：基字数 → 字位越界 → 注音空 → 注音超长。
     */
    internal fun validateEntry(
        entry: RubyTextEntry,
        totalCodePoints: Int,
    ): Pair<RubyRejectReason, String>? {
        if (entry.baseCount <= 0) {
            return RubyRejectReason.BASE_COUNT_ZERO to
                "条目起始 ${entry.startCodePoint} 基字数 ${entry.baseCount} 为 0 或负数，未覆盖任何基字"
        }
        val end = entry.endExclusiveCodePoint
        if (entry.startCodePoint < 0 || end > totalCodePoints) {
            return RubyRejectReason.START_OUT_OF_RANGE to
                "条目字位 [${entry.startCodePoint}, $end) 落在文本码点区间 [0, $totalCodePoints) 外"
        }
        val ruby = entry.ruby
        if (ruby.isBlank()) {
            return RubyRejectReason.RUBY_EMPTY to
                "注音串为空或全空白（条目起始 ${entry.startCodePoint}）"
        }
        val rubyCodePoints = ruby.codePointCount(0, ruby.length)
        if (rubyCodePoints > MAX_RUBY_LENGTH) {
            return RubyRejectReason.RUBY_OVERLONG to
                "注音串长度 $rubyCodePoints 码点超过上限 $MAX_RUBY_LENGTH（条目起始 ${entry.startCodePoint}）"
        }
        return null
    }

    /**
     * 两两重叠排查（内部口径，供同包单测直达）：区间相交条件为 `a.start < b.end && b.start < a.end`；
     * 相邻衔接（`a.end == b.start`）不算重叠。返回全部相交对，按输入先后顺序成对记录。
     */
    internal fun findOverlaps(entries: List<RubyTextEntry>): List<RubyOverlapPair> {
        val pairs = mutableListOf<RubyOverlapPair>()
        for (i in entries.indices) {
            val first = entries[i]
            for (j in i + 1 until entries.size) {
                val second = entries[j]
                val overlap = first.startCodePoint < second.endExclusiveCodePoint &&
                    second.startCodePoint < first.endExclusiveCodePoint
                if (overlap) {
                    pairs.add(RubyOverlapPair(first, second))
                }
            }
        }
        return pairs
    }
}
