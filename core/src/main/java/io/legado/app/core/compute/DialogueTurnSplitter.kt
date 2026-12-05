package io.legado.app.core.compute

/**
 * 多人对话的说话人归属与交替切分纯 JVM 内核（A 段写码期新增；对话归属片）。
 *
 * 〔分工划界〕本件只判「这一轮是谁说的、是道白 / 叙述 / 心声 / 回忆、嵌套到第几层」，
 * 句读与称谓一律不在本件：
 * - 与 [ProsodySentenceSplitter]（W62 断句）：W62 只判断在哪一字、句读哪一级（句 ＞ 读 ＞ 顿）；
 *   本件不补句读、不定停顿层级、不产韵律断点，需要句读的章节回交 W62。
 * - 与 `KinshipAddressing`（W90 称谓推算，app/help/artifact 只读参考）：W90 只把已登记
 *   亲属路径翻译成「A 唤 B 作什么」；本件不推辈分、不算亲属、不生成称谓，只做轮次归属。
 *
 * 〔归属优先级〕显式提示语指名 ＞ 邻近前文最近出现的角色名 ＞ 二人场景交替推断 ＞
 * 三人及以上无提示语标待定。同一角色连说多段道白合并为一轮；道白与叙述分离，每段各标归属；
 * 旁白 / 心声 / 回忆嵌套标层级。无状态、无 IO、不联网、不引外部人物表，角色名表由上层注入。
 *
 * 〔边界口径〕段为空 / 纯空白、角色表为空、引号不闭合落 [DialogueResult.InsufficientData]；
 * 提示语与角色名冲突落 [DialogueResult.Ambiguous] 并列留痕；嵌套深度超上限落
 * [DialogueResult.PartialParsed]（已产出轮次保留，超限层封顶）。禁 `null` 兜底、
 * 禁静默降级、禁空白态。
 */
object DialogueTurnSplitter {

    /**
     * 嵌套深度上限：引号 / 套话嵌套超过此层即转 PartialParsed，防止深套在归属期误判层级。
     * 取 3 的依据：白话章回常见「外层引语 + 内层回想 + 再内层转述」三层，四层以上属罕见套写，
     * 超出部分封顶到此值并登记原因，不无限递归计数。
     */
    const val MAX_NESTING_DEPTH: Int = 3

    /**
     * 引号开 → 闭配对：中文直角引号、白角引号、弯双引号；直双引号自配对另见 [STRAIGHT_QUOTE]。
     * 为什么集中常量表：开闭配对改口径只动此表，扫描分支不散落魔法字符。
     */
    private val QUOTE_OPEN_TO_CLOSE: Map<Char, Char> = mapOf(
        '「' to '」',
        '『' to '』',
        '“' to '”',
    )

    /** 直双引号：自配对（开 / 闭同一字符），扫描时按开关态切换。 */
    private const val STRAIGHT_QUOTE: Char = '"'

    /**
     * 提示语动词集：其后 / 其前引出道白。收白话与古文通行口吻动词；未收入的动词不构成
     * 显式提示语，按就近 / 交替 / 待定规则走，不在归属期猜句式。
     */
    private val CUE_VERBS: Set<Char> = setOf(
        '道', '曰', '云', '言', '说', '问', '答', '呼', '笑', '喝',
        '嚷', '劝', '喊', '叹', '应', '叫', '讲', '诉', '辩', '骂',
    )

    /** 心声标记：出现在道白前文窗口时，该段判为 [SegmentKind.THOUGHT]。 */
    private val THOUGHT_MARKERS: List<String> = listOf("心想", "暗道", "寻思", "暗想", "忖道", "心说")

    /** 回忆标记：出现在道白前文窗口时，该段判为 [SegmentKind.FLASHBACK]。 */
    private val FLASHBACK_MARKERS: List<String> = listOf("回忆", "想起", "记得", "当年")

    /**
     * 提示语邻近窗口：提示语动词左右各取此数字符，窗口内出现的角色名才算「紧邻指名」；
     * 超出窗口的同段名字只算同场人物，不构成显式归属，避免把隔句人名错派给本轮。
     */
    private const val CUE_WINDOW: Int = 4

    /** 破折号：行首 / 句首起头的破折号道白，无引号也按道白收。 */
    private const val DASH: Char = '—'

    /**
     * 切分入口：对一段小说正文出对话轮归属结论。
     *
     * 校验顺序：空段落闸 → 纯空白闸 → 角色表空闸 → 引号闭合闸 → 分块扫描 → 归属判定 →
     * 连说合并 → 四态收口。任一非法维度落封闭 sealed 分支，禁 `null` 兜底、禁默认值降级。
     *
     * @param paragraph 待切分小说段落；空串 / 纯空白返回 [DialogueResult.InsufficientData]。
     * @param speakers 上层注入的已登记角色名表；去空白后为空返回 [DialogueResult.InsufficientData]。
     * @return 四态互斥结果：[DialogueResult.Parsed] / [DialogueResult.PartialParsed] /
     *   [DialogueResult.Ambiguous] / [DialogueResult.InsufficientData]。
     */
    fun split(paragraph: String, speakers: List<String>): DialogueResult {
        // ① 空段落闸：连字符都没有，信号整体缺失，不补默认归属。
        if (paragraph.isEmpty()) {
            return DialogueResult.InsufficientData(
                "段落为空：缺少可识别的对话正文，须上层回传段落原文",
            )
        }
        // ② 纯空白闸：仅有空白符与空段落同属数据缺失，归属判定需要可见字符。
        if (paragraph.all { it.isWhitespace() }) {
            return DialogueResult.InsufficientData(
                "段落为纯空白：无可归属的道白与叙述，须上层回传段落原文",
            )
        }
        // ③ 角色表空闸：没有已登记角色名，显式指名与就近归属都无可匹配对象。
        val names = speakers.map { it.trim() }.filter { it.isNotEmpty() }
        if (names.isEmpty()) {
            return DialogueResult.InsufficientData(
                "角色表为空：归属缺少可匹配的已登记角色名，须上层先注入人物表",
            )
        }
        // ④ 引号闭合闸：开引号无闭引号时道白边界不可靠，整条拒收，不凭残段猜归属。
        if (!quotesBalanced(paragraph)) {
            return DialogueResult.InsufficientData(
                "引号不闭合：道白起止边界缺失，须上层回传闭合完整的段落原文",
            )
        }

        val items = scanItems(paragraph)
        val conflicts = mutableListOf<SpeakerConflict>()
        val turns = mutableListOf<DialogueTurn>()
        val pending = mutableListOf<String>()
        var lastSpeaker: String? = null
        var depthOverflow = false

        items.forEachIndexed { index, item ->
            val before = narrationBefore(items, index)
            val after = narrationAfter(items, index)
            val prevIsSpeech = index > 0 && items[index - 1].kind == BlockKind.SPEECH

            // 叙述段：道白与叙述分离，叙述不挂说话人，单独成轮。
            // 提示语前缀（「宝玉道：」）紧邻道白前时只作归属上下文，不单独成叙述轮；
            // 位于道白之后的倒装提示语仍按叙述块保留。
            if (item.kind == BlockKind.NARRATION) {
                val nextIsSpeech = items.getOrNull(index + 1)?.kind == BlockKind.SPEECH
                if (item.cuePrefix && nextIsSpeech) return@forEachIndexed
                val seg = DialogueSegment(item.text, SegmentKind.NARRATION, depth = 0, speaker = null)
                turns += DialogueTurn(speaker = null, source = SpeakerSource.NARRATION, segments = listOf(seg))
                return@forEachIndexed
            }

            if (item.depth > MAX_NESTING_DEPTH) depthOverflow = true
            val cappedDepth = minOf(item.depth, MAX_NESTING_DEPTH)
            val kind = classifyKind(before)
            val attribution = attribute(before, after, names, lastSpeaker, prevIsSpeech, conflicts)
            val seg = DialogueSegment(item.text, kind, cappedDepth, attribution.speaker)

            // 同一角色连说多段合并为一轮：前一轮同为该角色、同一种道白体裁才并入；
            // 叙述轮与待定轮不并，避免把旁白混进道白轮。
            val prev = turns.lastOrNull()
            val merged = prev != null &&
                attribution.speaker != null &&
                prev.source != SpeakerSource.NARRATION &&
                prev.speaker == attribution.speaker &&
                prev.segments.lastOrNull()?.kind == kind
            if (merged) {
                val mergedSegments = prev!!.segments.toMutableList()
                mergedSegments += seg
                turns[turns.lastIndex] = prev.copy(segments = mergedSegments)
            } else {
                turns += DialogueTurn(
                    speaker = attribution.speaker,
                    source = attribution.source,
                    segments = listOf(seg),
                )
            }

            if (attribution.speaker != null) {
                lastSpeaker = attribution.speaker
            } else {
                pending += item.text.trim()
            }
        }

        return when {
            // 提示语与角色名冲突：并列留痕，不静默择一，交上层人工 / 多源消歧。
            conflicts.isNotEmpty() -> DialogueResult.Ambiguous(
                turns = turns,
                conflicts = conflicts,
                reason = "提示语旁出现多个或不可匹配的角色名：${
                    conflicts.joinToString("；") { it.detail }
                }",
            )
            // 嵌套超限：已产出轮次保留，超限层封顶；原因写明超出上限的层数。
            depthOverflow -> DialogueResult.PartialParsed(
                turns = turns,
                reason = "对话嵌套深度超出上限 $MAX_NESTING_DEPTH：超限层已封顶，深套结构待上层复核",
            )
            // 主路径：轮次已出，待定说话人单列留痕，不强行指派。
            else -> DialogueResult.Parsed(turns = turns, pendingSpeakers = pending.distinct())
        }
    }

    // ---- 内部实现 ----

    /** 分块体裁：道白（引号 / 破折号起头）或叙述。 */
    private enum class BlockKind { SPEECH, NARRATION }

    /** 扫描出的原始块（不可变；归属与体裁细分在装配环节落公开类型）。 */
    private data class RawItem(
        val text: String,
        val kind: BlockKind,
        val depth: Int,
        /** 提示语前缀（如「宝玉道：」）：紧邻道白前的指名语境，不单独成叙述轮，只作归属上下文。 */
        val cuePrefix: Boolean = false,
    )

    /** 引号闭合预检：开 / 闭栈配平；直双引号按开关态计数。栈有残留即不闭合。 */
    private fun quotesBalanced(text: String): Boolean {
        val stack = mutableListOf<Char>()
        var straightOpen = false
        text.forEach { ch ->
            when {
                ch in QUOTE_OPEN_TO_CLOSE -> stack += ch
                stack.isNotEmpty() && QUOTE_OPEN_TO_CLOSE[stack.last()] == ch -> stack.removeLast()
                ch == STRAIGHT_QUOTE -> straightOpen = !straightOpen
            }
        }
        return stack.isEmpty() && !straightOpen
    }

    /**
     * 字符级扫描：引号块收为道白，引号外收为叙述；破折号句首块按道白收。
     * 深度随开引号压栈计数；套话内层各自成块，深度 = 开栈时栈深。
     */
    private fun scanItems(text: String): List<RawItem> {
        val items = mutableListOf<RawItem>()
        val narration = StringBuilder()
        val speech = StringBuilder()
        val stack = ArrayDeque<Char>()
        var inSpeech = false
        var depth = 0

        text.forEach { ch ->
            when {
                ch in QUOTE_OPEN_TO_CLOSE -> {
                    if (!inSpeech) {
                        flushNarration(narration, items)
                        inSpeech = true
                    }
                    stack.addLast(ch)
                    depth = stack.size
                }
                stack.isNotEmpty() && QUOTE_OPEN_TO_CLOSE[stack.last()] == ch -> {
                    stack.removeLast()
                    if (stack.isEmpty()) {
                        items += RawItem(speech.toString(), BlockKind.SPEECH, depth)
                        speech.clear()
                        inSpeech = false
                        depth = 0
                    }
                }
                ch == STRAIGHT_QUOTE -> {
                    if (!inSpeech) {
                        flushNarration(narration, items)
                        inSpeech = true
                        depth = 1
                    } else {
                        items += RawItem(speech.toString(), BlockKind.SPEECH, depth)
                        speech.clear()
                        inSpeech = false
                        depth = 0
                    }
                }
                inSpeech -> speech.append(ch)
                else -> narration.append(ch)
            }
        }
        // 闭合闸已在入口预检，能走到这里的残留缓冲区均为正常叙述；道白残段不静默保留。
        flushNarration(narration, items)
        return items
    }

    /** 叙述缓冲落块；剥除首尾空白后为空则丢弃，不产空叙述轮。破折号句首按道白收。 */
    private fun flushNarration(buf: StringBuilder, items: MutableList<RawItem>) {
        val raw = buf.toString()
        buf.clear()
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return
        if (trimmed.first() == DASH) {
            items += RawItem(raw, BlockKind.SPEECH, depth = 1)
            return
        }
        val cue = isCuePrefix(trimmed)
        items += RawItem(raw, BlockKind.NARRATION, depth = 0, cuePrefix = cue)
    }

    /**
     * 是否提示语前缀：句尾为「动词 + 冒号」，动词命中 [CUE_VERBS]。此类文本是紧邻道白的指名
     * 语境，不单独成叙述轮；未命中动词 / 冒号的旁白仍按叙述块收。
     */
    private fun isCuePrefix(text: String): Boolean {
        val colon = text.lastIndexOfAny(charArrayOf('：', ':'))
        if (colon <= 0 || colon != text.trimEnd().length - 1) return false
        val verb = text[colon - 1]
        return verb in CUE_VERBS
    }

    /** 取当前块之前最近一段叙述文本（向前回溯到上一道白块为止）。 */
    private fun narrationBefore(items: List<RawItem>, index: Int): String {
        var cursor = index - 1
        while (cursor >= 0 && items[cursor].kind == BlockKind.SPEECH) cursor--
        return if (cursor >= 0) items[cursor].text else ""
    }

    /** 取当前块之后最近一段叙述文本（向后回溯到下一道白块为止）。 */
    private fun narrationAfter(items: List<RawItem>, index: Int): String {
        var cursor = index + 1
        while (cursor < items.size && items[cursor].kind == BlockKind.SPEECH) cursor++
        return if (cursor < items.size) items[cursor].text else ""
    }

    /** 体裁细分：前文窗口命中心声标记判心声，命中回忆标记判回忆，其余按道白。 */
    private fun classifyKind(before: String): SegmentKind = when {
        THOUGHT_MARKERS.any { before.contains(it) } -> SegmentKind.THOUGHT
        FLASHBACK_MARKERS.any { before.contains(it) } -> SegmentKind.FLASHBACK
        else -> SegmentKind.SPEECH
    }

    /** 归属内部结论：说话人（待定为 null）+ 来源档位。 */
    private data class Attribution(val speaker: String?, val source: SpeakerSource)

    /**
     * 归属判定，优先级即分支顺序：显式提示语指名 → 就近前文角色 → 二人交替 → 待定。
     * 提示语旁出现多名已登记角色、或动词指向的人名不在表内而表内人名出现在窗口时，
     * 登记冲突到 [conflicts]，本轮说话人置待定，不静默择一。
     *
     * [prevIsSpeech]：上一块是否同为道白。相邻道白之间无叙述隔层，按同一角色续说
     * （就近前一轮说话人）；中间夹叙述时，二人才走交替推断，避免把续说误判成换边。
     */
    private fun attribute(
        before: String,
        after: String,
        names: List<String>,
        lastSpeaker: String?,
        prevIsSpeech: Boolean,
        conflicts: MutableList<SpeakerConflict>,
    ): Attribution {
        val cueVerb = firstCueVerb(before, after)
        if (cueVerb != null) {
            val adjacent = names.filter { adjacentToVerb(it, cueVerb, before, after) }
            val listedInWindow = names.filter { it in before || it in after }
            when {
                adjacent.size == 1 -> return Attribution(adjacent.first(), SpeakerSource.EXPLICIT_CUE)
                adjacent.size >= 2 -> {
                    conflicts += SpeakerConflict(
                        cueVerb = cueVerb.toString(),
                        adjacentNames = adjacent,
                        listedNames = listedInWindow,
                        detail = "提示语「$cueVerb」旁并列角色：${adjacent.joinToString("、")}，无法判定本轮归属",
                    )
                    return Attribution(null, SpeakerSource.PENDING)
                }
                listedInWindow.isNotEmpty() -> {
                    conflicts += SpeakerConflict(
                        cueVerb = cueVerb.toString(),
                        adjacentNames = emptyList(),
                        listedNames = listedInWindow,
                        detail = "提示语「$cueVerb」的紧邻人名不在角色表内，窗口内登记角色：${
                            listedInWindow.joinToString("、")
                        }",
                    )
                    return Attribution(null, SpeakerSource.PENDING)
                }
            }
        }

        // 就近前文：前文窗口里最后出现的已登记角色名，构成最近一次在场人物。
        val nearest = nearestNameBefore(before, names)
        if (nearest != null) return Attribution(nearest, SpeakerSource.NEARBY_NAME)

        if (lastSpeaker != null) {
            // 二人场景交替：中间夹了叙述隔层、且仅有两名已登记角色，交替给另一方；
            // 相邻道白无隔层按续说归原说话人（供连说多段合并），不另换边。
            if (names.size == 2 && !prevIsSpeech) {
                val other = names.firstOrNull { it != lastSpeaker }
                if (other != null) return Attribution(other, SpeakerSource.ALTERNATION)
            }
            return Attribution(lastSpeaker, SpeakerSource.NEARBY_NAME)
        }

        // 三人及以上无提示语、或二人场景首段尚无归属：身份不可判定，标待定交上层补线索。
        return Attribution(null, SpeakerSource.PENDING)
    }

    /** 在前 / 后窗口内找第一个提示语动词；优先前文（「X 道：」句式多于「道：X」倒装）。 */
    private fun firstCueVerb(before: String, after: String): Char? =
        before.firstOrNull { it in CUE_VERBS } ?: after.firstOrNull { it in CUE_VERBS }

    /**
     * 人名是否紧邻提示语动词：人名与动词在同一窗口内，间隔不超过 [CUE_WINDOW] 字符。
     * 为什么限窗：隔句出现的同场人名不构成指名，避免把上段人物错派给本轮。
     */
    private fun adjacentToVerb(name: String, verb: Char, before: String, after: String): Boolean {
        for (window in listOf(before, after)) {
            val nameAt = window.indexOf(name)
            if (nameAt < 0) continue
            val verbAt = window.indexOf(verb)
            if (verbAt < 0) continue
            if (kotlin.math.abs(nameAt - verbAt) <= CUE_WINDOW) return true
        }
        return false
    }

    /** 前文窗口内最后出现的已登记角色名；未出现返回 null。 */
    private fun nearestNameBefore(before: String, names: List<String>): String? {
        var latest: String? = null
        var latestIndex = -1
        for (name in names) {
            val at = before.lastIndexOf(name)
            if (at > latestIndex) {
                latestIndex = at
                latest = name
            }
        }
        return latest
    }
}

/**
 * 道白体裁：[SPEECH] 直接道白；[NARRATION] 旁叙述；[THOUGHT] 心声 / 暗想；
 * [FLASHBACK] 回忆 / 追述。体裁分层供渲染层分别取墨色与缩进，本件不出视觉样式。
 */
enum class SegmentKind { SPEECH, NARRATION, THOUGHT, FLASHBACK }

/**
 * 说话人来源档位：显式提示语指名 / 就近前文角色 / 二人交替推断 / 待定 / 叙述无归属。
 * 来源分层便于接线层区分「原文已指名」与「内核推断归属」，置信权重可分别取值。
 */
enum class SpeakerSource { EXPLICIT_CUE, NEARBY_NAME, ALTERNATION, PENDING, NARRATION }

/**
 * 单段归属切片（不可变；下标对齐原文由上层回链，本件只给文本与标签）。
 * @param text 段原文（已剥外层引号，保留段内标点）。
 * @param kind 体裁：道白 / 叙述 / 心声 / 回忆。
 * @param depth 嵌套层级；叙述为 0，道白自 1 起，超限层封顶到 [DialogueTurnSplitter.MAX_NESTING_DEPTH]。
 * @param speaker 说话人；待定与叙述为 null，不补默认名。
 */
data class DialogueSegment(
    val text: String,
    val kind: SegmentKind,
    val depth: Int,
    val speaker: String?,
)

/**
 * 一轮对话：同一角色连说多段并入同一轮；叙述轮单独成轮。
 * @param speaker 说话人；待定 / 叙述为 null。
 * @param source 归属来源档位，见 [SpeakerSource]。
 * @param segments 本轮切片序列（道白轮可多段，叙述轮单段）。
 */
data class DialogueTurn(
    val speaker: String?,
    val source: SpeakerSource,
    val segments: List<DialogueSegment>,
)

/**
 * 提示语与角色名冲突记录（不可变；并列留痕，不静默择一）。
 * @param cueVerb 触发冲突的提示语动词。
 * @param adjacentNames 紧邻动词的已登记角色（多名并列时全部保留）。
 * @param listedNames 窗口内出现的其余已登记角色。
 * @param detail 冲突依据与处置方向（中文短句，可直接核对）。
 */
data class SpeakerConflict(
    val cueVerb: String,
    val adjacentNames: List<String>,
    val listedNames: List<String>,
    val detail: String,
)

/**
 * 对话归属封闭结果：全解析 / 部分解析 / 歧义并列 / 数据不足 四态互斥，禁 `null`。
 *
 * 视觉样式不在本件：道白墨色、缩进、待定徽标由后置皮肤 / 接线层按结果类型取值。
 */
sealed class DialogueResult {

    /**
     * 规则完成：轮次已交出；[pendingSpeakers] 为待定道白原文（去重保序），不强行指派说话人。
     * @param turns 对话轮序列（原文顺序；连说多段已合并）。
     * @param pendingSpeakers 待定道白原文序列；无待定为空表，不记未完成。
     */
    data class Parsed(
        val turns: List<DialogueTurn>,
        val pendingSpeakers: List<String>,
    ) : DialogueResult()

    /**
     * 部分完成：轮次已交出，但嵌套深度超上限，超限层封顶；[reason] 记未完成依据。
     */
    data class PartialParsed(
        val turns: List<DialogueTurn>,
        val reason: String,
    ) : DialogueResult()

    /**
     * 歧义：提示语旁角色并列 / 指向人名不在表内；[conflicts] 逐条留痕，交上层多源消歧。
     */
    data class Ambiguous(
        val turns: List<DialogueTurn>,
        val conflicts: List<SpeakerConflict>,
        val reason: String,
    ) : DialogueResult()

    /**
     * 数据不足 / 拒收：段落空、纯空白、角色表空、引号不闭合；[reason] 记拒入依据。
     */
    data class InsufficientData(val reason: String) : DialogueResult()
}
